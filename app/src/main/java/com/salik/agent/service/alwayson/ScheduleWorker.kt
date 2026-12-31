package com.salik.agent.service.alwayson

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.salik.agent.SalikApp
import com.salik.agent.data.local.db.ScheduledJobEntity
import com.salik.agent.service.telegram.TelegramApi
import java.util.concurrent.TimeUnit

class ScheduleWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val jobId = inputData.getString(KEY_JOB_ID) ?: return Result.failure()
        val isOneTime = inputData.getBoolean(KEY_ONE_TIME, false)
        val forwardTelegram = inputData.getBoolean(KEY_FORWARD_TELEGRAM, true)
        val graph = (applicationContext as SalikApp).appGraph
        val job = graph.workspaceRepository.getSchedule(jobId) ?: return Result.success()
        if (!job.enabled) return Result.success()

        return try {
            val taskId = graph.agentRuntime.startTask(
                goal = job.goal,
                source = "schedule:${job.title}"
            )
            val summary = "Ran routine '${job.title}' (task $taskId)"
            graph.workspaceRepository.recordScheduleRun(
                jobId = job.id,
                taskId = taskId,
                status = "COMPLETED",
                summary = summary
            )
            if (isOneTime) {
                graph.workspaceRepository.toggleSchedule(job.id, false)
            }
            graph.healthStore.recordJob(summary)
            postRoutineNotification(applicationContext, job.title, "Goal: ${job.goal.take(140)}\n$summary")
            if (forwardTelegram) {
                forwardToTelegramIfConfigured(graph, job.title, job.goal, summary)
            }
            Result.success()
        } catch (err: Throwable) {
            val msg = err.message ?: "Routine execution failed"
            graph.workspaceRepository.recordScheduleRun(
                jobId = job.id,
                taskId = null,
                status = "FAILED",
                summary = msg
            )
            graph.healthStore.recordError(msg)
            postRoutineNotification(applicationContext, "${job.title} (Retry)", msg)
            Result.retry()
        }
    }

    private suspend fun forwardToTelegramIfConfigured(
        graph: com.salik.agent.AppGraph,
        title: String,
        goal: String,
        summary: String
    ) {
        runCatching {
            val ownerChatId = graph.telegramBridge.state.value.ownerChatId.trim()
            if (ownerChatId.isEmpty()) return
            val token = graph.keyVaultRepository.getDecryptedTelegramToken().getOrNull().orEmpty().trim()
            if (token.isEmpty()) return
            TelegramApi().sendMessage(
                token = token,
                chatId = ownerChatId,
                text = "Scheduled Routine: $title\n$summary\nGoal: ${goal.take(240)}"
            )
        }
    }

    companion object {
        const val KEY_JOB_ID = "job_id"
        const val KEY_ONE_TIME = "one_time"
        const val KEY_FORWARD_TELEGRAM = "forward_telegram"
        const val NOTIFICATION_CHANNEL_ID = "salik_routines"

        fun uniqueName(jobId: String) = "salik_schedule_$jobId"
        fun uniqueOneTimeName(jobId: String) = "salik_schedule_once_$jobId"

        fun ensureChannel(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(NOTIFICATION_CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        NOTIFICATION_CHANNEL_ID,
                        "Salik Routines",
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply {
                        description = "Results from scheduled Salik Agent routines"
                    }
                )
            }
        }

        fun postRoutineNotification(context: Context, title: String, body: String) {
            runCatching {
                ensureChannel(context)
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                val notif = NotificationCompat.Builder(context, NOTIFICATION_CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.ic_menu_today)
                    .setContentTitle(title)
                    .setContentText(body.take(120))
                    .setStyle(NotificationCompat.BigTextStyle().bigText(body.take(500)))
                    .setAutoCancel(true)
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .build()
                nm.notify((title.hashCode() and 0x7FFF) + 4000, notif)
            }
        }

        fun enqueue(context: Context, job: ScheduledJobEntity, forwardTelegram: Boolean = true) {
            val wm = WorkManager.getInstance(context)
            if (!job.enabled) {
                wm.cancelUniqueWork(uniqueName(job.id))
                wm.cancelUniqueWork(uniqueOneTimeName(job.id))
                return
            }
            val request = PeriodicWorkRequestBuilder<ScheduleWorker>(
                job.intervalMinutes.coerceAtLeast(15L),
                TimeUnit.MINUTES
            )
                .setInputData(
                    workDataOf(
                        KEY_JOB_ID to job.id,
                        KEY_ONE_TIME to false,
                        KEY_FORWARD_TELEGRAM to forwardTelegram
                    )
                )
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

        fun enqueueOneTime(
            context: Context,
            job: ScheduledJobEntity,
            delayMinutes: Long = 0L,
            forwardTelegram: Boolean = true
        ) {
            val wm = WorkManager.getInstance(context)
            val request = OneTimeWorkRequestBuilder<ScheduleWorker>()
                .setInitialDelay(delayMinutes.coerceAtLeast(0L), TimeUnit.MINUTES)
                .setInputData(
                    workDataOf(
                        KEY_JOB_ID to job.id,
                        KEY_ONE_TIME to true,
                        KEY_FORWARD_TELEGRAM to forwardTelegram
                    )
                )
                .build()
            wm.enqueueUniqueWork(
                uniqueOneTimeName(job.id),
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        fun cancel(context: Context, jobId: String) {
            val wm = WorkManager.getInstance(context)
            wm.cancelUniqueWork(uniqueName(jobId))
            wm.cancelUniqueWork(uniqueOneTimeName(jobId))
        }
    }
}
