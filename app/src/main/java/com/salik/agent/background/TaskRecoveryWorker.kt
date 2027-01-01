package com.salik.agent.background

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.salik.agent.data.local.dao.TaskDao
import com.salik.agent.data.local.db.SalikDatabase
import com.salik.agent.domain.engine.TaskStatus

class TaskRecoveryWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val taskDao = SalikDatabase.getInstance(applicationContext).bpTaskDao()
            recoverRunningTasks(taskDao)
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "salik_blueprint_task_recovery"

        suspend fun recoverRunningTasks(taskDao: TaskDao): Int {
            val running = taskDao.findTasksForRecovery()
            val now = System.currentTimeMillis()
            running.forEach { task ->
                taskDao.updateStatus(task.id, TaskStatus.QUEUED.name, now)
            }
            return running.size
        }

        fun enqueueOneTime(context: Context) {
            val request = OneTimeWorkRequestBuilder<TaskRecoveryWorker>().build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.KEEP, request)
        }
    }
}
