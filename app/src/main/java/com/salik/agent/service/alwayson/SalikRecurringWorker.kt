package com.salik.agent.service.alwayson

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.StatFs
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.salik.agent.SalikApp
import com.salik.agent.core.logging.EncryptedLogExporter
import java.util.concurrent.TimeUnit

/**
 * Background CoroutineWorker that performs lightweight periodic device health check-ins
 * (battery level, free storage, heartbeat timestamp) and logs sanitized telemetry.
 */
class SalikRecurringWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val appGraph = (applicationContext as? SalikApp)?.appGraph ?: return Result.success()
        val battery = readBatteryPct(applicationContext)
        val freeMb = readFreeStorageMb(applicationContext)
        val summary = "Check-in OK · Battery ${battery}% · Free ${freeMb}MB"

        appGraph.healthStore.recordJob(summary)
        EncryptedLogExporter.record("RecurringWorker", summary)
        return Result.success()
    }

    private fun readBatteryPct(context: Context): Int = runCatching {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return 100
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else 100
    }.getOrDefault(100)

    private fun readFreeStorageMb(context: Context): Long {
        return runCatching {
            val stat = StatFs(context.filesDir.absolutePath)
            stat.availableBytes / (1024L * 1024L)
        }.getOrDefault(0L)
    }
}

object SalikRecurringScheduler {
    private const val UNIQUE_WORK_NAME = "salik_recurring_health_checkin"

    fun schedule(context: Context, intervalMinutes: Long) {
        val safeMinutes = intervalMinutes.coerceAtLeast(15L)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
            .build()
        val request = PeriodicWorkRequestBuilder<SalikRecurringWorker>(
            safeMinutes,
            TimeUnit.MINUTES
        )
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
    }
}
