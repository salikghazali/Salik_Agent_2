package com.salik.agent.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salik.agent.SalikApp
import com.salik.agent.data.localai.DownloadStatus
import com.salik.agent.data.localai.LocalModelCatalog
import com.salik.agent.data.localai.LocalModelDownloadState
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.model.UserPreferences
import com.salik.agent.ui.components.GlassCard
import com.salik.agent.ui.theme.AuroraLavender
import com.salik.agent.ui.theme.FreeGreen
import com.salik.agent.ui.theme.LocalGlassTokens
import com.salik.agent.ui.theme.PastelLavenderBg
import com.salik.agent.ui.theme.PastelMintBg
import com.salik.agent.ui.theme.PastelSkyBg
import com.salik.agent.ui.theme.PastelSkyInk
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FreeOfflineModelsSection(
    preferences: UserPreferences
) {
    val context = LocalContext.current
    val appGraph = (context.applicationContext as SalikApp).appGraph
    val glass = LocalGlassTokens.current
    val scope = rememberCoroutineScope()

    val downloadStates by appGraph.localModelDownloader.states.collectAsStateWithLifecycle()
    val importedFiles by appGraph.localModelDownloader.importedFiles.collectAsStateWithLifecycle()
    val ramGb = remember(context) { LocalModelCatalog.totalRamGb(context) }
    val freeMb = remember(context) { LocalModelCatalog.availableStorageMb(context) }
    var importFeedback by remember { mutableStateOf("") }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                appGraph.localModelDownloader.importLocalModelFile(uri)
                    .onSuccess { file ->
                        importFeedback = "Imported ${file.name} (${file.length() / (1024 * 1024)} MB)"
                    }
                    .onFailure { err ->
                        importFeedback = err.message ?: "Import failed"
                    }
            }
        }
    }

    GlassCard(contentPadding = PaddingValues(18.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Memory,
                        contentDescription = null,
                        tint = AuroraLavender,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = when (preferences.language) {
                            AppLanguage.URDU -> "فری آف لائن ماڈلز (بغیر API Key)"
                            AppLanguage.HINDI -> "फ़्री ऑफ़लाइन मॉडल (बिना API Key)"
                            AppLanguage.ENGLISH -> "Free Offline Models (No API Key)"
                        },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (glass.isDark) PastelMintBg.copy(alpha = 0.2f) else PastelMintBg
                ) {
                    Text(
                        text = "Free",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = FreeGreen,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = "RAM: ${ramGb} GB · Free storage: ${freeMb} MB · Models download on-demand to private app storage (zero APK bloat).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            LocalModelCatalog.models.forEach { spec ->
                val state = downloadStates[spec.id] ?: LocalModelDownloadState(
                    modelId = spec.id,
                    totalBytes = spec.approxSizeMb * 1024L * 1024L
                )
                val isActive = preferences.textModel == spec.modelKey
                val badge = LocalModelCatalog.recommendedBadge(spec, ramGb)

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("offline_model_${spec.id}"),
                    shape = RoundedCornerShape(18.dp),
                    color = if (isActive) {
                        if (glass.isDark) AuroraLavender.copy(alpha = 0.16f) else PastelLavenderBg
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                    },
                    border = BorderStroke(
                        width = if (isActive) 1.5.dp else 1.dp,
                        color = if (isActive) AuroraLavender else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = spec.displayName,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${spec.family} · ~${spec.approxSizeMb} MB",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (ramGb >= spec.minRamGb) PastelSkyBg else MaterialTheme.colorScheme.errorContainer
                            ) {
                                Text(
                                    text = if (spec.isDefaultRecommended && ramGb >= spec.minRamGb) "Recommended" else "${spec.minRamGb}GB+ RAM",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (ramGb >= spec.minRamGb) PastelSkyInk else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Text(
                            text = "${spec.summary} ($badge)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (state.status == DownloadStatus.DOWNLOADING || state.status == DownloadStatus.PAUSED) {
                            LinearProgressIndicator(
                                progress = { state.progressFraction },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = "${state.downloadedMb} MB / ${state.totalMb} MB (${state.progressPercent}%)" +
                                    if (state.status == DownloadStatus.PAUSED) " · Paused" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        state.errorMessage?.let { err ->
                            Text(
                                text = err,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            when (state.status) {
                                DownloadStatus.READY -> {
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                appGraph.settingsRepository.setTextModel(spec.modelKey)
                                            }
                                        },
                                        shape = RoundedCornerShape(999.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isActive) FreeGreen else glass.ctaFill,
                                            contentColor = glass.ctaContent
                                        ),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text(if (isActive) "Active Offline" else "Use Offline")
                                    }
                                    IconButton(onClick = { appGraph.localModelDownloader.delete(spec.id) }) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = "Delete model",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                                DownloadStatus.DOWNLOADING -> {
                                    OutlinedButton(
                                        onClick = { appGraph.localModelDownloader.pause(spec.id) },
                                        shape = RoundedCornerShape(999.dp),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Outlined.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Text("Pause", modifier = Modifier.padding(start = 6.dp))
                                    }
                                }
                                DownloadStatus.PAUSED, DownloadStatus.ERROR, DownloadStatus.IDLE -> {
                                    Button(
                                        onClick = { appGraph.localModelDownloader.startOrResume(spec) },
                                        shape = RoundedCornerShape(999.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = glass.ctaFill,
                                            contentColor = glass.ctaContent
                                        ),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (state.status == DownloadStatus.PAUSED) Icons.Outlined.PlayArrow else Icons.Outlined.CloudDownload,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = if (state.status == DownloadStatus.PAUSED) "Resume" else "Download",
                                            modifier = Modifier.padding(start = 6.dp)
                                        )
                                    }
                                    if (state.status == DownloadStatus.PAUSED) {
                                        IconButton(onClick = { appGraph.localModelDownloader.delete(spec.id) }) {
                                            Icon(
                                                imageVector = Icons.Outlined.DeleteOutline,
                                                contentDescription = "Cancel & delete",
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (importedFiles.isNotEmpty()) {
                Text(
                    text = "Imported Local Files",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                importedFiles.forEach { file ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${file.name} (${file.length() / (1024 * 1024)} MB)",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { appGraph.localModelDownloader.delete(file.name) }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete imported file", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = { importLauncher.launch(arrayOf("*/*")) },
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("import_local_model_button")
            ) {
                Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("Import .task / .litertlm / .gguf File", modifier = Modifier.padding(start = 8.dp))
            }

            if (importFeedback.isNotBlank()) {
                Text(
                    text = importFeedback,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // Free Cloud Provider Quick Presets
            Text(
                text = "Free Cloud Providers (Optional Key)",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 8.dp)
            )
            LocalModelCatalog.cloudFreePresets.forEach { preset ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = preset.name,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${preset.providerLabel} · ${preset.modelId}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(preset.keyUrl))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                contentDescription = "Get free API key",
                                tint = AuroraLavender
                            )
                        }
                    }
                }
            }
        }
    }
}
