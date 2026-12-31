package com.salik.agent.service.alwayson

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.salik.agent.SalikApp
import com.salik.agent.data.local.db.ScheduledJobEntity
import java.util.concurrent.TimeUnit

class ScheduleWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val jobId = inputData.getString(KEY_JOB_ID) ?: return Result.failure()
        val graph = (applicationContext as SalikApp).appGraph
        val job = graph.workspaceRepository.getSchedule(jobId) ?: return Result.success()
        if (!job.enabled) return Result.success()

        return try {
            val taskId = graph.agentRuntime.startTask(
                goal = job.goal,
                source = "schedule:${job.title}"
            )
            val summary = "Launched scheduled task '${job.title}' ($taskId)"
            graph.workspaceRepository.recordScheduleRun(
                jobId = job.id,
                taskId = taskId,
                status = "STARTED",
                summary = summary
            )
            graph.healthStore.recordJob(summary)
            Result.success()
        } catch (err: Throwable) {
            val msg = err.message ?: "Schedule execution failed"
            graph.workspaceRepository.recordScheduleRun(
                jobId = job.id,
                taskId = null,
                status = "FAILED",
                summary = msg
            )
            graph.healthStore.recordError(msg)
            Result.retry()
        }
    }

    companion object {
        const val KEY_JOB_ID = "job_id"

        fun uniqueName(jobId: String) = "salik_schedule_$jobId"

        fun enqueue(context: Context, job: ScheduledJobEntity) {
            val wm = WorkManager.getInstance(context)
            if (!job.enabled) {
                wm.cancelUniqueWork(uniqueName(job.id))
                return
            }
            val request = PeriodicWorkRequestBuilder<ScheduleWorker>(
                job.intervalMinutes.coerceAtLeast(15L),
                TimeUnit.MINUTES
            )
                .setInputData(workDataOf(KEY_JOB_ID to job.id))
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()
            wm.enqueueUniquePeriodicWork(
                uniqueName(job.id),
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun cancel(context: Context, jobId: String) {
            WorkManager.getInstance(context).cancelUniqueWork(uniqueName(jobId))
        }
    }
}
