package com.salik.agent.data.localai

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

enum class DownloadStatus {
    IDLE,
    DOWNLOADING,
    PAUSED,
    READY,
    ERROR
}

data class LocalModelDownloadState(
    val modelId: String,
    val status: DownloadStatus = DownloadStatus.IDLE,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val errorMessage: String? = null,
    val filePath: String? = null,
    val isImported: Boolean = false
) {
    val progressFraction: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f

    val progressPercent: Int
        get() = (progressFraction * 100f).toInt()

    val downloadedMb: Long get() = downloadedBytes / (1024L * 1024L)
    val totalMb: Long get() = totalBytes / (1024L * 1024L)
}

/**
 * Resumable HTTP downloader & SAF local file importer for on-device AI model weights.
 * Checks free storage via StatFs before starting and validates non-empty integrity on completion.
 */
class LocalModelDownloader(
    private val context: Context,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build(),
    private val authTokenProvider: (suspend (String) -> String?)? = null
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<String, Job>()

    private val _states = MutableStateFlow<Map<String, LocalModelDownloadState>>(emptyMap())
    val states: StateFlow<Map<String, LocalModelDownloadState>> = _states.asStateFlow()

    private val _importedFiles = MutableStateFlow<List<File>>(emptyList())
    val importedFiles: StateFlow<List<File>> = _importedFiles.asStateFlow()

    init {
        refreshFromDisk()
    }

    fun refreshFromDisk() {
        val dir = LocalModelCatalog.modelsDir(context)
        val map = linkedMapOf<String, LocalModelDownloadState>()
        LocalModelCatalog.models.forEach { spec ->
            val target = File(dir, spec.fileName)
            val part = File(dir, "${spec.fileName}.part")
            map[spec.id] = when {
                target.exists() && target.length() > 1024L -> LocalModelDownloadState(
                    modelId = spec.id,
                    status = DownloadStatus.READY,
                    downloadedBytes = target.length(),
                    totalBytes = target.length(),
                    filePath = target.absolutePath
                )
                part.exists() && part.length() > 0L -> LocalModelDownloadState(
                    modelId = spec.id,
                    status = DownloadStatus.PAUSED,
                    downloadedBytes = part.length(),
                    totalBytes = spec.approxSizeMb * 1024L * 1024L
                )
                else -> LocalModelDownloadState(
                    modelId = spec.id,
                    status = DownloadStatus.IDLE,
                    totalBytes = spec.approxSizeMb * 1024L * 1024L
                )
            }
        }
        val knownNames = LocalModelCatalog.models.map { it.fileName }.toSet()
        val extras = dir.listFiles().orEmpty().filter { f ->
            f.isFile && f.name !in knownNames && !f.name.endsWith(".part") &&
                (f.name.endsWith(".gguf", true) || f.name.endsWith(".task", true) || f.name.endsWith(".litertlm", true))
        }
        _states.value = map
        _importedFiles.value = extras
    }

    fun hasAnyReadyModel(): Boolean =
        _states.value.values.any { it.status == DownloadStatus.READY } || _importedFiles.value.isNotEmpty()

    fun getReadyModelName(preferredId: String? = null): String? {
        if (!preferredId.isNullOrBlank()) {
            val clean = preferredId.removePrefix(LocalModelCatalog.LOCAL_MODEL_PREFIX)
            val match = _states.value[clean]
            if (match?.status == DownloadStatus.READY) {
                return LocalModelCatalog.findById(clean)?.displayName ?: clean
            }
        }
        val firstReady = _states.value.values.firstOrNull { it.status == DownloadStatus.READY }
        if (firstReady != null) {
            return LocalModelCatalog.findById(firstReady.modelId)?.displayName ?: firstReady.modelId
        }
        return _importedFiles.value.firstOrNull()?.name
    }

    fun startOrResume(spec: LocalModelSpec) {
        if (jobs[spec.id]?.isActive == true) return
        val freeMb = LocalModelCatalog.availableStorageMb(context)
        val neededMb = spec.approxSizeMb + 120L
        val dir = LocalModelCatalog.modelsDir(context)
        val partFile = File(dir, "${spec.fileName}.part")
        val targetFile = File(dir, spec.fileName)
        val alreadyBytes = if (partFile.exists()) partFile.length() else 0L
        val remainingMb = (neededMb - (alreadyBytes / (1024L * 1024L))).coerceAtLeast(50L)

        if (freeMb in 1 until remainingMb) {
            updateState(
                spec.id,
                LocalModelDownloadState(
                    modelId = spec.id,
                    status = DownloadStatus.ERROR,
                    downloadedBytes = alreadyBytes,
                    totalBytes = spec.approxSizeMb * 1024L * 1024L,
                    errorMessage = "Need ~${remainingMb} MB free storage (available: ${freeMb} MB)."
                )
            )
            return
        }

        val job = scope.launch {
            try {
                updateState(
                    spec.id,
                    LocalModelDownloadState(
                        modelId = spec.id,
                        status = DownloadStatus.DOWNLOADING,
                        downloadedBytes = alreadyBytes,
                        totalBytes = spec.approxSizeMb * 1024L * 1024L
                    )
                )
                val reqBuilder = Request.Builder().url(spec.downloadUrl)
                val authToken = runCatching { authTokenProvider?.invoke(spec.downloadUrl) }.getOrNull()?.trim()
                if (!authToken.isNullOrBlank()) {
                    reqBuilder.addHeader("Authorization", "Bearer $authToken")
                }
                if (alreadyBytes > 0L) {
                    reqBuilder.addHeader("Range", "bytes=$alreadyBytes-")
                }
                httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    if (resp.code == 401 || resp.code == 403) {
                        error("This Google Gemma model needs a free Hugging Face Read token (HTTP ${resp.code}). Save your token in AI Services → Hugging Face after accepting the Gemma license, import a local .task file, or download Qwen 2.5 0.5B directly.")
                    }
                    if (!resp.isSuccessful && resp.code != 206) {
                        error("Download failed (HTTP ${resp.code}). Check internet and retry.")
                    }
                    val body = resp.body ?: error("Empty response body.")
                    val isResumed = resp.code == 206 && alreadyBytes > 0L
                    val contentLen = body.contentLength()
                    val totalBytes = when {
                        isResumed && contentLen > 0L -> alreadyBytes + contentLen
                        contentLen > 0L -> contentLen
                        else -> spec.approxSizeMb * 1024L * 1024L
                    }
                    var written = if (isResumed) alreadyBytes else 0L
                    var lastEmitMs = 0L

                    body.byteStream().use { input ->
                        FileOutputStream(partFile, isResumed).use { output ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val read = input.read(buf)
                                if (read == -1) break
                                output.write(buf, 0, read)
                                written += read
                                val now = System.currentTimeMillis()
                                if (now - lastEmitMs > 220L) {
                                    lastEmitMs = now
                                    updateState(
                                        spec.id,
                                        LocalModelDownloadState(
                                            modelId = spec.id,
                                            status = DownloadStatus.DOWNLOADING,
                                            downloadedBytes = written,
                                            totalBytes = totalBytes
                                        )
                                    )
                                }
                            }
                            output.flush()
                        }
                    }

                    if (partFile.length() < 1024L) {
                        error("Downloaded file looks incomplete (${partFile.length()} bytes).")
                    }
                    if (targetFile.exists()) targetFile.delete()
                    partFile.renameTo(targetFile)
                    updateState(
                        spec.id,
                        LocalModelDownloadState(
                            modelId = spec.id,
                            status = DownloadStatus.READY,
                            downloadedBytes = targetFile.length(),
                            totalBytes = targetFile.length(),
                            filePath = targetFile.absolutePath
                        )
                    )
                }
            } catch (_: CancellationException) {
                val partial = if (partFile.exists()) partFile.length() else 0L
                updateState(
                    spec.id,
                    LocalModelDownloadState(
                        modelId = spec.id,
                        status = if (partial > 0L) DownloadStatus.PAUSED else DownloadStatus.IDLE,
                        downloadedBytes = partial,
                        totalBytes = spec.approxSizeMb * 1024L * 1024L
                    )
                )
            } catch (err: Throwable) {
                val partial = if (partFile.exists()) partFile.length() else 0L
                updateState(
                    spec.id,
                    LocalModelDownloadState(
                        modelId = spec.id,
                        status = DownloadStatus.ERROR,
                        downloadedBytes = partial,
                        totalBytes = spec.approxSizeMb * 1024L * 1024L,
                        errorMessage = err.message ?: "Download error"
                    )
                )
            } finally {
                jobs.remove(spec.id)
            }
        }
        jobs[spec.id] = job
    }

    fun pause(modelId: String) {
        jobs.remove(modelId)?.cancel()
    }

    fun delete(modelId: String) {
        jobs.remove(modelId)?.cancel()
        val spec = LocalModelCatalog.findById(modelId)
        val dir = LocalModelCatalog.modelsDir(context)
        if (spec != null) {
            File(dir, spec.fileName).delete()
            File(dir, "${spec.fileName}.part").delete()
            updateState(
                modelId,
                LocalModelDownloadState(
                    modelId = modelId,
                    status = DownloadStatus.IDLE,
                    totalBytes = spec.approxSizeMb * 1024L * 1024L
                )
            )
        } else {
            File(dir, modelId).delete()
            refreshFromDisk()
        }
    }

    suspend fun importLocalModelFile(uri: Uri): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = resolveFileName(uri) ?: "custom_model_${System.currentTimeMillis()}.gguf"
            val extOk = displayName.endsWith(".gguf", true) ||
                displayName.endsWith(".task", true) ||
                displayName.endsWith(".litertlm", true)
            require(extOk) { "Select a .gguf, .task, or .litertlm model file." }
            val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val dest = File(LocalModelCatalog.modelsDir(context), safeName)
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            } ?: error("Unable to open selected file.")
            require(dest.length() > 1024L) { "Selected model file is empty." }
            refreshFromDisk()
            dest
        }
    }

    private fun resolveFileName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }

    private fun updateState(modelId: String, state: LocalModelDownloadState) {
        _states.update { current -> current + (modelId to state) }
    }
}
