package com.salik.agent.feature.dashboard

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salik.agent.AppGraph
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.model.UserPreferences
import com.salik.agent.domain.engine.TaskProgress

/**
 * Connects the 12-section [DashboardScreen] to live [AppGraph] state:
 * reactive permission flow, real verified step progress, and cancel/pause hooks.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlueprintDashboardHost(
    appGraph: AppGraph,
    initialSection: DashboardSection = DashboardSection.OVERVIEW,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val prefs by appGraph.settingsRepository.preferencesFlow.collectAsStateWithLifecycle(UserPreferences())
    val permissions by appGraph.blueprintContainer.permissionMonitor.state.collectAsStateWithLifecycle()
    val tasks by appGraph.agentRepository.tasksFlow.collectAsStateWithLifecycle(emptyList())
    val allSteps by appGraph.agentRepository.allStepsFlow.collectAsStateWithLifecycle(emptyList())

    var activeSection by remember(initialSection) { mutableStateOf(initialSection) }

    LaunchedEffect(context) {
        appGraph.blueprintContainer.permissionMonitor.refreshFromContext(context)
    }

    BackHandler(onBack = onBack)

    val latestTaskId = remember(tasks) { tasks.maxByOrNull { it.updatedAtMs }?.id }
    val activeSteps = remember(allSteps, latestTaskId) {
        val scoped = if (latestTaskId != null) {
            allSteps.filter { it.taskId == latestTaskId }
        } else {
            allSteps
        }
        scoped.sortedBy { it.stepIndex }
    }
    val verifiedCount = remember(activeSteps) {
        activeSteps.count { it.status == "VERIFIED" || it.status == "COMPLETED" }
    }
    val realProgress = remember(verifiedCount, activeSteps.size, latestTaskId) {
        TaskProgress(
            taskId = latestTaskId ?: "",
            status = com.salik.agent.domain.engine.TaskStatus.RUNNING,
            completedSteps = verifiedCount,
            totalSteps = activeSteps.size
        ).percent
    }
    val liveStepUiList = remember(activeSteps) {
        activeSteps.map { step ->
            LiveStepUi(
                index = step.stepIndex,
                title = step.toolName.ifBlank { step.phase },
                status = step.status
            )
        }
    }

    val topTitle = when (prefs.language) {
        AppLanguage.URDU -> "سسٹم ڈیش بورڈ"
        AppLanguage.HINDI -> "सिस्टम डैशबोर्ड"
        AppLanguage.ENGLISH -> "System Dashboard"
    }

    val runningTaskUis = remember(tasks) {
        tasks.map { t ->
            DashboardTaskUi(
                id = t.id,
                title = t.goal.ifBlank { t.id },
                status = t.status,
                stepsSummary = "${t.stepsUsed}/${t.maxSteps} steps"
            )
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(topTitle) },
            navigationIcon = {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(48.dp).testTag("blueprint_dashboard_back")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = topTitle
                    )
                }
            }
        )
        DashboardScreen(
            activeSection = activeSection,
            progressPercent = realProgress,
            steps = liveStepUiList,
            permissions = permissions,
            language = prefs.language,
            runningTasks = runningTaskUis,
            onSelectSection = { activeSection = it },
            onPause = {
                appGraph.autonomousRunner.cancel()
            },
            onStop = {
                appGraph.agentRuntime.cancelAllJobs()
                appGraph.autonomousRunner.cancel()
            }
        )
    }
}
