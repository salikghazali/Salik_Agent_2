package com.salik.agent.service.alwayson

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.salik.agent.SalikApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Re-registers all enabled WorkManager scheduled jobs after device reboot or app update.
 */
class SalikBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pending = goAsync()
        val app = context.applicationContext as? SalikApp ?: run {
            pending.finish()
            return
        }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.appGraph.workspaceRepository.getEnabledSchedulesOnce().forEach { job ->
                    ScheduleWorker.enqueue(context.applicationContext, job)
                }
                app.appGraph.healthStore.recordJob("Restored schedules after $action")
            } catch (err: Throwable) {
                app.appGraph.healthStore.recordError("Boot restore failed: ${err.message}")
            } finally {
                pending.finish()
            }
        }
    }
}
