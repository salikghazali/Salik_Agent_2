package com.salik.agent.feature.voice

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.salik.agent.feature.plugins.FcVoiceNoteItem
import com.salik.agent.ui.components.SalikMiniAvatar
import com.salik.agent.ui.theme.FcColors
import com.salik.agent.ui.theme.FoneClawTheme
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.foundation.shape.CircleShape
import java.io.File

@Composable
fun VoiceNotesScreen(
    notes: List<FcVoiceNoteItem>,
    onBack: () -> Unit,
    onSaveRecording: (title: String, filePath: String, durationSec: Int) -> Unit,
    onDeleteNote: (String) -> Unit,
    onAskAboutNote: (FcVoiceNoteItem, String) -> Unit,
    onAskFoneClaw: () -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableStateOf(0) } // 0 = Recordings, 1 = Collections
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var isRecording by remember { mutableStateOf(false) }
    var recordingFile by remember { mutableStateOf<File?>(null) }
    var recordingStartMs by remember { mutableLongStateOf(0L) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var playingId by remember { mutableStateOf<String?>(null) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var selectedNote by remember { mutableStateOf<FcVoiceNoteItem?>(null) }
    var pendingDelete by remember { mutableStateOf<FcVoiceNoteItem?>(null) }
    var askQuery by remember { mutableStateOf("") }

    fun startCapture() {
        val dir = File(context.filesDir, "voice_notes").apply { mkdirs() }
        val file = File(dir, "vn_${System.currentTimeMillis()}.m4a")
        val started = runCatching {
            val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            rec.setAudioSource(MediaRecorder.AudioSource.MIC)
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            rec.setOutputFile(file.absolutePath)
            rec.prepare()
            rec.start()
            recorder = rec
            recordingFile = file
            recordingStartMs = System.currentTimeMillis()
            isRecording = true
            statusMessage = "Recording in progress..."
        }
        started.onFailure {
            statusMessage = "Recording unavailable on this device: ${it.message ?: "error"}"
            runCatching { file.delete() }
        }
    }

    fun stopCapture() {
        val rec = recorder
        val file = recordingFile
        val elapsedSec = ((System.currentTimeMillis() - recordingStartMs) / 1000L).toInt().coerceAtLeast(1)
        runCatching { rec?.stop() }
        runCatching { rec?.release() }
        recorder = null
        isRecording = false
        if (file != null && file.exists() && file.length() > 0L) {
            onSaveRecording("Note ${notes.size + 1}", file.absolutePath, elapsedSec)
            statusMessage = "Saved recording (${elapsedSec}s)."
        } else {
            statusMessage = "Recording discarded (empty audio)."
        }
        recordingFile = null
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startCapture() else statusMessage = "Microphone permission is required to record voice notes."
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { recorder?.stop() }
            runCatching { recorder?.release() }
            runCatching { player?.release() }
        }
    }

    val visibleNotes = remember(notes, searchQuery) {
        if (searchQuery.isBlank()) notes
        else notes.filter {
            it.title.contains(searchQuery, ignoreCase = true) ||
                it.transcript.contains(searchQuery, ignoreCase = true)
        }
    }

    FoneClawTheme {
        Scaffold(
            containerColor = FcColors.Bg,
            topBar = {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(shape = CircleShape, color = FcColors.Surface, modifier = Modifier.size(48.dp)) {
                        IconButton(onClick = onBack, modifier = Modifier.size(48.dp).testTag("voice_notes_back")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = FcColors.TextPrimary)
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .background(FcColors.Surface, RoundedCornerShape(22.dp))
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Voice Notes", color = FcColors.TextPrimary, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
                    }
                    Spacer(Modifier.width(8.dp))
                    Surface(shape = RoundedCornerShape(24.dp), color = FcColors.Surface) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { showSearch = !showSearch }, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Outlined.Search, contentDescription = "Search", tint = FcColors.TextPrimary)
                            }
                            IconButton(
                                onClick = {
                                    val summary = notes.joinToString("\n") { "- ${it.title} (${it.durationSec}s)" }
                                        .ifBlank { "No voice notes yet." }
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, summary)
                                    }
                                    runCatching { context.startActivity(Intent.createChooser(intent, "Share voice notes")) }
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Share summary", tint = FcColors.TextPrimary)
                            }
                            IconButton(onClick = onAskFoneClaw, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.Outlined.Notifications, contentDescription = "Alerts", tint = FcColors.TextPrimary)
                            }
                        }
                    }
                }
            },
            bottomBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (isRecording) {
                                stopCapture()
                            } else {
                                val hasMic = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasMic) startCapture() else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, if (isRecording) FcColors.Red else FcColors.Border),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("voice_record_button")
                    ) {
                        Icon(
                            imageVector = if (isRecording) Icons.Outlined.Stop else Icons.Outlined.Mic,
                            contentDescription = null,
                            tint = if (isRecording) FcColors.Red else FcColors.TextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isRecording) "Stop Recording" else "New Recording",
                            color = if (isRecording) FcColors.Red else FcColors.TextPrimary,
                            maxLines = 1
                        )
                    }
                    Button(
                        onClick = onAskFoneClaw,
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FcColors.Accent,
                            contentColor = FcColors.OnAccent
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .testTag("voice_ask_foneclaw_button")
                    ) {
                        SalikMiniAvatar(size = 24.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("Ask FoneClaw", fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 14.dp)
                    .testTag("fc_voice_notes_screen"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Segmented pill tabs matching reference screenshot
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = FcColors.Surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.fillMaxWidth().padding(4.dp)) {
                        listOf("Recordings", "Collections").forEachIndexed { idx, label ->
                            val selected = selectedTab == idx
                            Surface(
                                onClick = { selectedTab = idx },
                                shape = RoundedCornerShape(999.dp),
                                color = if (selected) FcColors.SurfaceVariant else FcColors.Surface,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = label,
                                        color = if (selected) FcColors.TextPrimary else FcColors.TextSecondary,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }
                }

                if (showSearch) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search voice notes...", color = FcColors.TextSecondary) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                statusMessage?.let {
                    Text(it, color = FcColors.Accent, style = MaterialTheme.typography.bodySmall)
                }

                if (visibleNotes.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("No voice notes yet", color = FcColors.TextSecondary, style = MaterialTheme.typography.titleMedium)
                    }
                } else if (selectedTab == 1) {
                    val grouped = visibleNotes.groupBy { it.collection }
                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(grouped.entries.toList(), key = { it.key }) { (collection, list) ->
                            Card(colors = CardDefaults.cardColors(containerColor = FcColors.Surface), shape = RoundedCornerShape(16.dp)) {
                                Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                                    Text(collection, color = FcColors.Accent, fontWeight = FontWeight.Bold)
                                    Text("${list.size} recording(s)", color = FcColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(visibleNotes, key = { it.id }) { note ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = FcColors.Surface),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth().clickable { selectedNote = note }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    IconButton(
                                        onClick = {
                                            if (playingId == note.id) {
                                                runCatching { player?.stop(); player?.release() }
                                                player = null
                                                playingId = null
                                            } else {
                                                runCatching {
                                                    player?.release()
                                                    player = MediaPlayer().apply {
                                                        setDataSource(note.filePath)
                                                        prepare()
                                                        setOnCompletionListener { playingId = null }
                                                        start()
                                                    }
                                                    playingId = note.id
                                                }.onFailure {
                                                    statusMessage = "Unable to play recording."
                                                }
                                            }
                                        },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (playingId == note.id) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                                            contentDescription = "Play recording",
                                            tint = FcColors.Accent
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(note.title, color = FcColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                                        Text("${note.durationSec}s · ${note.collection}", color = FcColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                                    }
                                    IconButton(
                                        onClick = { pendingDelete = note },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete recording", tint = FcColors.Red)
                                    }
                                }
                            }
                        }
                    }
                }

                selectedNote?.let { note ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = askQuery,
                            onValueChange = { askQuery = it },
                            placeholder = { Text("Ask about ${note.title}...", color = FcColors.TextSecondary) },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                if (askQuery.isNotBlank()) {
                                    onAskAboutNote(note, askQuery)
                                    askQuery = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = FcColors.Accent, contentColor = FcColors.OnAccent),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("Ask") }
                    }
                }
            }
        }
    }

    pendingDelete?.let { note ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = FcColors.Surface,
            title = { Text("Delete voice note?", color = FcColors.TextPrimary) },
            text = { Text("Remove \"${note.title}\" permanently from device storage.", color = FcColors.TextSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteNote(note.id)
                        if (selectedNote?.id == note.id) selectedNote = null
                        pendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = FcColors.Red),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cancel", color = FcColors.TextSecondary)
                }
            }
        )
    }
}
