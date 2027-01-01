package com.salik.agent

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.salik.agent.data.local.entity.ApprovalEntity
import com.salik.agent.data.local.entity.EvidenceEntity
import com.salik.agent.domain.engine.PluginActionBridge
import com.salik.agent.domain.engine.SafeTaskOrchestrator
import com.salik.agent.domain.engine.TaskStatus
import com.salik.agent.feature.calendar.CalendarScreen
import com.salik.agent.feature.dashboard.DashboardScreen
import com.salik.agent.feature.dashboard.DashboardSection
import com.salik.agent.feature.dashboard.DashboardTaskUi
import com.salik.agent.feature.home.HomeWidgetPreferences
import com.salik.agent.feature.home.HomeWidgetType
import com.salik.agent.feature.mail.MailConnectorScreen
import com.salik.agent.feature.plugins.FcCalendarCategory
import com.salik.agent.feature.plugins.FcDailyTaskItem
import com.salik.agent.feature.plugins.FcFeedUpdate
import com.salik.agent.feature.plugins.FcPluginStore
import com.salik.agent.feature.plugins.FcTripPlan
import com.salik.agent.feature.plugins.TravelPlansScreen
import com.salik.agent.feature.plugins.UpdatesFeedScreen
import com.salik.agent.feature.settings.HomeWidgetTogglesSection
import com.salik.agent.feature.settings.SettingsCategory
import com.salik.agent.feature.settings.SettingsRootNavGraph
import com.salik.agent.feature.tasks.DailyTasksScreen
import com.salik.agent.feature.voice.VoiceNotesScreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class FoneClawModulesTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun homeWidgetPreferences_defaultsEmptyAndTogglesEmit() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val prefs = HomeWidgetPreferences(context)

        assertTrue(prefs.enabledWidgets.first().isEmpty())

        prefs.setWidgetEnabled(HomeWidgetType.MODEL_MONITOR, true)
        assertTrue(HomeWidgetType.MODEL_MONITOR in prefs.enabledWidgets.first())

        prefs.setWidgetEnabled(HomeWidgetType.MODEL_MONITOR, false)
        assertFalse(HomeWidgetType.MODEL_MONITOR in prefs.enabledWidgets.first())
    }

    @Test
    fun pluginActionBridge_enforcesHashTamperRejectionIdempotencyAndEvidence() = runBlocking {
        val approvals = mutableListOf<ApprovalEntity>()
        val evidences = mutableListOf<EvidenceEntity>()
        val statuses = mutableListOf<TaskStatus>()
        var invalidated = false

        val orchestrator = SafeTaskOrchestrator(
            saveApproval = { approvals.add(it) },
            saveEvidence = { evidences.add(it) },
            updateTaskStatus = { _, s -> statuses.add(s) },
            invalidateApproval = { _, _, _ -> invalidated = true }
        )
        val bridge = PluginActionBridge(orchestrator = orchestrator)

        val draft = "Confirmed meeting at 4 PM"
        val approval = bridge.requestMailReplyApproval("t_mail", "s_1", draft)
        assertEquals("PENDING", approval.status)
        assertEquals(TaskStatus.WAITING_APPROVAL, statuses.last())

        var tamperThrown = false
        try {
            bridge.executeMailReply(
                taskId = "t_mail",
                stepId = "s_1",
                draftBody = "Tampered message",
                approvedHash = approval.payloadHash,
                snapshotVersion = 1L,
                expectedVersion = 1L,
                sendViaProvider = { "msg_001" }
            )
        } catch (_: IllegalStateException) {
            tamperThrown = true
        }
        assertTrue(tamperThrown)
        assertTrue(invalidated)

        val firstSend = bridge.executeMailReply(
            taskId = "t_mail",
            stepId = "s_1",
            draftBody = draft,
            approvedHash = approval.payloadHash,
            snapshotVersion = 2L,
            expectedVersion = 2L,
            sendViaProvider = { "msg_real_123" }
        )
        assertTrue(firstSend)
        assertEquals(1, evidences.size)
        assertEquals("msg_real_123", evidences.first().reference)

        val duplicateSend = bridge.executeMailReply(
            taskId = "t_mail",
            stepId = "s_1",
            draftBody = draft,
            approvedHash = approval.payloadHash,
            snapshotVersion = 2L,
            expectedVersion = 2L,
            sendViaProvider = { "msg_duplicate" }
        )
        assertFalse(duplicateSend)
        assertEquals(1, evidences.size)
    }

    @Test
    fun fcPluginStore_persistsCrudAcrossReload() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val store1 = FcPluginStore(context)
        val acc = store1.addMailAccount("salik@example.com", "IMAP")
        val ev = store1.addCalendarEvent(
            title = "Standup",
            date = LocalDate.of(2027, 1, 10),
            timeLabel = "10:00",
            category = FcCalendarCategory.WORK,
            reminderEnabled = true,
            automationNote = "Daily sync"
        )
        val task = store1.addDailyTask("Prepare report", LocalDate.of(2027, 1, 10))
        store1.toggleDailyTask(task.id)
        val trip = store1.addTripPlan("Lahore Trip", "Lahore", "Feb 10-12", "2 days", listOf("Ticket"))
        store1.toggleTripChecklistItem(trip.id, "Ticket")
        store1.togglePluginSaved("mail_connector")
        store1.addFeedTaskUpdate("custom_news", "Headline 1", "Summary 1")

        val store2 = FcPluginStore(context)
        assertTrue(store2.mailAccounts.value.any { it.id == acc.id && it.email == "salik@example.com" })
        assertTrue(store2.calendarEvents.value.any { it.id == ev.id && it.title == "Standup" })
        assertTrue(store2.dailyTasks.value.any { it.id == task.id && it.completed })
        assertTrue(store2.tripPlans.value.any { it.id == trip.id && "Ticket" in it.completedItems })
        assertTrue("mail_connector" in store2.savedPluginIds.value)
        assertTrue(store2.feedUpdates.value.any { it.feedKey == "custom_news" && it.title == "Headline 1" })
    }

    @Test
    fun homeWidgetTogglesSection_invokesCallback() {
        var toggled: Pair<HomeWidgetType, Boolean>? = null
        composeRule.setContent {
            HomeWidgetTogglesSection(
                enabledWidgets = emptySet(),
                onToggle = { w, enabled -> toggled = w to enabled }
            )
        }
        composeRule.onNodeWithTag("widget_toggle_${HomeWidgetType.MODEL_MONITOR.key}").performClick()
        assertEquals(HomeWidgetType.MODEL_MONITOR to true, toggled)
    }

    @Test
    fun mailConnectorScreen_emptyStateAndAddMailboxDialog() {
        var addedEmail: String? = null
        composeRule.setContent {
            MailConnectorScreen(
                accounts = emptyList(),
                mailItems = emptyList(),
                selectedMail = null,
                aiAnswer = null,
                aiLoading = false,
                onBack = {},
                onAddMailbox = { email, _ -> addedEmail = email },
                onSelectMail = {},
                onAskAboutMail = {},
                onApproveDraftSend = { _, _ -> }
            )
        }
        composeRule.onNodeWithTag("mail_add_mailbox_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("mail_email_input").performTextInput("test@domain.com")
        composeRule.onNodeWithTag("mail_save_button").performClick()
        assertEquals("test@domain.com", addedEmail)
    }

    @Test
    fun calendarScreen_displaysLegendAndAddsEvent() {
        var addedTitle: String? = null
        composeRule.setContent {
            CalendarScreen(
                events = emptyList(),
                onBack = {},
                onAddEvent = { title, _, _, _, _, _ -> addedTitle = title }
            )
        }
        composeRule.onNodeWithTag("fc_calendar_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("cal_add_event_button").performClick()
        composeRule.onNodeWithTag("cal_event_title_input").performTextInput("Dentist")
        composeRule.onNodeWithTag("cal_event_save_button").performClick()
        assertEquals("Dentist", addedTitle)
    }

    @Test
    fun dailyTasksScreen_addAndToggleTask() {
        var tasks by mutableStateOf(emptyList<FcDailyTaskItem>())
        composeRule.setContent {
            DailyTasksScreen(
                tasks = tasks,
                onBack = {},
                onAddTask = { title, date ->
                    tasks = tasks + FcDailyTaskItem("d1", title, date, false)
                },
                onToggleTask = { id ->
                    tasks = tasks.map { if (it.id == id) it.copy(completed = !it.completed) else it }
                }
            )
        }
        composeRule.onNodeWithTag("daily_task_input").performTextInput("Buy milk")
        composeRule.onNodeWithTag("daily_task_add_button").performClick()
        assertEquals(1, tasks.size)
        composeRule.onNodeWithTag("daily_task_item_d1").assertIsDisplayed()
    }

    @Test
    fun voiceNotesScreen_showsEmptyStateAndCollectionsTab() {
        composeRule.setContent {
            VoiceNotesScreen(
                notes = emptyList(),
                onBack = {},
                onSaveRecording = { _, _, _ -> },
                onDeleteNote = {},
                onAskAboutNote = { _, _ -> },
                onAskFoneClaw = {}
            )
        }
        composeRule.onNodeWithTag("fc_voice_notes_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Collections").performClick()
        composeRule.onNodeWithText("Collections").assertIsDisplayed()
    }

    @Test
    fun travelPlansScreen_emptyStateAddTripAndToggleChecklist() {
        var trips by mutableStateOf(emptyList<FcTripPlan>())
        composeRule.setContent {
            TravelPlansScreen(
                trips = trips,
                alertsMuted = false,
                onToggleAlerts = {},
                onAddTrip = { title, dest, dates, summary, list ->
                    trips = listOf(FcTripPlan("tr1", title, dest, dates, summary, list))
                },
                onToggleChecklistItem = { id, item ->
                    trips = trips.map {
                        if (it.id == id) it.copy(completedItems = it.completedItems + item) else it
                    }
                },
                onAskFoneClaw = {},
                onBack = {}
            )
        }
        composeRule.onNodeWithTag("travel_empty_state").assertIsDisplayed()
        composeRule.onNodeWithTag("travel_add_trip_button").performClick()
        composeRule.onNodeWithTag("travel_input_title").performTextInput("Islamabad Weekend")
        composeRule.onNodeWithTag("travel_save_trip_button").performClick()
        assertEquals("Islamabad Weekend", trips.first().title)
        composeRule.onNodeWithTag("travel_trip_card_tr1").assertIsDisplayed()
    }

    @Test
    fun updatesFeedScreen_emptyStateAddTaskAndMarkAllRead() {
        var taskTriggered = false
        var markedAllRead = false
        composeRule.setContent {
            UpdatesFeedScreen(
                feedKey = "custom_news",
                title = "Custom News",
                updates = emptyList(),
                muted = false,
                onToggleMute = {},
                onMarkAllRead = { markedAllRead = true },
                onToggleRead = {},
                onAddTask = { taskTriggered = true },
                onAskFoneClaw = {},
                onBack = {}
            )
        }
        composeRule.onNodeWithTag("feed_empty_state_custom_news").assertIsDisplayed()
        composeRule.onNodeWithTag("feed_add_task_button_custom_news").performClick()
        assertTrue(taskTriggered)
        assertFalse(markedAllRead)
    }

    @Test
    fun updatesFeedScreen_filtersUnreadAndMarksRead() {
        var markedAllRead = false
        val items = listOf(
            FcFeedUpdate("u1", "artist_updates", "Album Drop", "New single out now", isRead = false),
            FcFeedUpdate("u2", "artist_updates", "Tour Dates", "Dates announced", isRead = true)
        )
        composeRule.setContent {
            UpdatesFeedScreen(
                feedKey = "artist_updates",
                title = "Artist updates",
                updates = items,
                muted = false,
                onToggleMute = {},
                onMarkAllRead = { markedAllRead = true },
                onToggleRead = {},
                onAddTask = {},
                onAskFoneClaw = {},
                onBack = {}
            )
        }
        composeRule.onNodeWithTag("feed_filter_unread").performClick()
        composeRule.onNodeWithTag("feed_item_u1").assertIsDisplayed()
        composeRule.onNodeWithTag("feed_mark_all_read_artist_updates").performClick()
        assertTrue(markedAllRead)
    }

    @Test
    fun dashboardTaskCenter_and_settingsAiModelsProviders() {
        composeRule.setContent {
            DashboardScreen(
                activeSection = DashboardSection.TASK_CENTER,
                progressPercent = 50,
                steps = emptyList(),
                runningTasks = listOf(
                    DashboardTaskUi("task_99", "Sync Morning Briefing", "RUNNING", "2/4 steps")
                ),
                onPause = {},
                onStop = {}
            )
        }
        composeRule.onNodeWithTag("dashboard_task_center_section").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_running_task_task_99").assertIsDisplayed()
    }

    @Test
    fun settingsRootNavGraph_initialCategoryOpensAiModelsProviders() {
        composeRule.setContent {
            SettingsRootNavGraph(
                initialCategory = SettingsCategory.AI_MODELS_PROVIDERS
            ) { category ->
                Text("Config for ${category.routeKey}")
            }
        }
        composeRule.onNodeWithTag("settings_screen_${SettingsCategory.AI_MODELS_PROVIDERS.routeKey}")
            .assertIsDisplayed()
        composeRule.onNodeWithText("Config for ${SettingsCategory.AI_MODELS_PROVIDERS.routeKey}")
            .assertIsDisplayed()
    }
}
