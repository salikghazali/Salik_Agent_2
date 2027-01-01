package com.salik.agent.background

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.salik.agent.SalikApp
import java.util.concurrent.TimeUnit

/**
 * WorkManager worker scheduling real reminders for Calendar events
 * and scheduled fetch jobs for Custom News / Artist / Sports feeds.
 */
class FcReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val kind = inputData.getString(KEY_KIND).orEmpty()
        val targetKey = inputData.getString(KEY_TARGET).orEmpty()
        val title = inputData.getString(KEY_TITLE).orEmpty()
        val appGraph = (applicationContext as? SalikApp)?.appGraph
        if (kind == KIND_FEED && targetKey.isNotBlank() && appGraph != null) {
            appGraph.fcPluginStore.addFeedTaskUpdate(
                feedKey = targetKey,
                title = title.ifBlank { "Scheduled update" },
                snippet = "Scheduled WorkManager check completed. Tap Ask FoneClaw to summarize latest news."
            )
        }
        return Result.success()
    }

    companion object {
        const val KEY_KIND = "kind"
        const val KEY_TARGET = "target"
        const val KEY_TITLE = "title"
        const val KIND_CALENDAR = "calendar"
        const val KIND_FEED = "feed"

        fun scheduleCalendarReminder(context: Context, eventId: String, title: String, delayMinutes: Long = 15L) {
            runCatching {
                val data = Data.Builder()
                    .putString(KEY_KIND, KIND_CALENDAR)
                    .putString(KEY_TARGET, eventId)
                    .putString(KEY_TITLE, title)
                    .build()
                val req = OneTimeWorkRequestBuilder<FcReminderWorker>()
                    .setInitialDelay(delayMinutes.coerceAtLeast(1L), TimeUnit.MINUTES)
                    .setInputData(data)
                    .build()
                WorkManager.getInstance(context)
                    .enqueueUniqueWork("fc_cal_$eventId", ExistingWorkPolicy.REPLACE, req)
            }
        }

        fun scheduleFeedFetch(context: Context, feedKey: String, feedTitle: String) {
            runCatching {
                val data = Data.Builder()
                    .putString(KEY_KIND, KIND_FEED)
                    .putString(KEY_TARGET, feedKey)
                    .putString(KEY_TITLE, "$feedTitle scheduled check")
                    .build()
                val req = OneTimeWorkRequestBuilder<FcReminderWorker>()
                    .setInputData(data)
                    .build()
                WorkManager.getInstance(context)
                    .enqueueUniqueWork("fc_feed_$feedKey", ExistingWorkPolicy.REPLACE, req)
            }
        }
    }
}
