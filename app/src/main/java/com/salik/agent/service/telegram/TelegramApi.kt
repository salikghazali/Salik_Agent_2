package com.salik.agent.service.telegram

import com.salik.agent.core.crypto.KeyMasker
import com.salik.agent.core.text.MessageFormatter
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

data class TelegramBotInfo(
    val id: Long,
    val username: String,
    val firstName: String
)

data class TelegramUpdatesResult(
    val httpCode: Int,
    val updates: JSONArray?
)

data class TelegramSentMessage(
    val messageId: Long,
    val ok: Boolean
)

/**
 * Pure OkHttp Telegram Bot API client supporting 25s long polling (40s read timeout),
 * safe HTML formatting with plain-text fallback, chunking, reactions, media download
 * (voice/photo/document up to 10 MB), and multipart sendPhoto/sendDocument.
 */
class TelegramApi(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
) {
    fun getMe(token: String): Result<TelegramBotInfo> = runCatching {
        val req = Request.Builder()
            .url("https://api.telegram.org/bot$token/getMe")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Bot token rejected (HTTP ${resp.code})")
            val root = JSONObject(resp.body?.string().orEmpty())
            if (!root.optBoolean("ok", false)) error("Invalid Telegram bot response")
            val r = root.getJSONObject("result")
            TelegramBotInfo(
                id = r.getLong("id"),
                username = r.optString("username", "SalikBot"),
                firstName = r.optString("first_name", "Salik")
            )
        }
    }

    fun getUpdates(token: String, offset: Long, timeoutSec: Int = 25): TelegramUpdatesResult {
        val url = "https://api.telegram.org/bot$token/getUpdates?timeout=$timeoutSec&offset=$offset"
        val req = Request.Builder().url(url).get().build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@use TelegramUpdatesResult(resp.code, null)
                }
                val root = JSONObject(resp.body?.string().orEmpty())
                val arr = if (root.optBoolean("ok", false)) root.optJSONArray("result") else null
                TelegramUpdatesResult(resp.code, arr)
            }
        }.getOrElse {
            TelegramUpdatesResult(httpCode = -1, updates = null)
        }
    }

    fun sendMessage(
        token: String,
        chatId: String,
        text: String,
        replyMarkup: JSONObject? = null,
        useHtml: Boolean = true
    ): TelegramSentMessage {
        val safeText = MessageFormatter.cleanPlainText(KeyMasker.redactOtpCodes(text)).take(MAX_CHUNK_LEN)
        val firstTry = sendMessageInternal(
            token = token,
            chatId = chatId,
            text = if (useHtml) MessageFormatter.toTelegramHtml(safeText) else safeText,
            replyMarkup = replyMarkup,
            parseMode = if (useHtml) "HTML" else null
        )
        if (firstTry.ok || !useHtml) return firstTry
        // Automatic plain-text fallback if HTML parsing fails
        return sendMessageInternal(token, chatId, safeText, replyMarkup, parseMode = null)
    }

    fun sendLongMessage(token: String, chatId: String, text: String, replyMarkup: JSONObject? = null) {
        val chunks = splitLongMessage(KeyMasker.redactOtpCodes(text))
        chunks.forEachIndexed { idx, chunk ->
            val markup = if (idx == chunks.lastIndex) replyMarkup else null
            sendMessage(token, chatId, chunk, markup, useHtml = true)
        }
    }

    fun editMessageText(
        token: String,
        chatId: String,
        messageId: Long,
        text: String,
        replyMarkup: JSONObject? = null
    ): Boolean {
        val payload = JSONObject()
            .put("chat_id", chatId)
            .put("message_id", messageId)
            .put("text", KeyMasker.redactOtpCodes(text).take(MAX_CHUNK_LEN))
            .apply {
                if (replyMarkup != null) put("reply_markup", replyMarkup)
            }
        val req = Request.Builder()
            .url("https://api.telegram.org/bot$token/editMessageText")
            .post(payload.toString().toRequestBody(JSON_TYPE))
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    fun sendChatAction(token: String, chatId: String, action: String = "typing") {
        val payload = JSONObject()
            .put("chat_id", chatId)
            .put("action", action)
        val req = Request.Builder()
            .url("https://api.telegram.org/bot$token/sendChatAction")
            .post(payload.toString().toRequestBody(JSON_TYPE))
            .build()
        runCatching { httpClient.newCall(req).execute().close() }
    }

    fun react(token: String, chatId: String, messageId: Long, emoji: String = "👍") {
        val reaction = JSONArray().put(
            JSONObject().put("type", "emoji").put("emoji", emoji)
        )
        val payload = JSONObject()
            .put("chat_id", chatId)
            .put("message_id", messageId)
            .put("reaction", reaction)
        val req = Request.Builder()
            .url("https://api.telegram.org/bot$token/setMessageReaction")
            .post(payload.toString().toRequestBody(JSON_TYPE))
            .build()
        runCatching { httpClient.newCall(req).execute().close() }
    }

    fun answerCallbackQuery(token: String, callbackId: String, text: String) {
        val payload = JSONObject()
            .put("callback_query_id", callbackId)
            .put("text", text)
        val req = Request.Builder()
            .url("https://api.telegram.org/bot$token/answerCallbackQuery")
            .post(payload.toString().toRequestBody(JSON_TYPE))
            .build()
        runCatching { httpClient.newCall(req).execute().close() }
    }

    fun getFile(token: String, fileId: String): Result<String> = runCatching {
        val req = Request.Builder()
            .url("https://api.telegram.org/bot$token/getFile?file_id=$fileId")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("getFile failed (HTTP ${resp.code})")
            val root = JSONObject(resp.body?.string().orEmpty())
            val path = root.optJSONObject("result")?.optString("file_path").orEmpty()
            if (path.isBlank()) error("Telegram returned empty file_path")
            path
        }
    }

    fun downloadFile(token: String, filePath: String, maxBytes: Long = MAX_DOWNLOAD_BYTES): Result<ByteArray> = runCatching {
        val req = Request.Builder()
            .url("https://api.telegram.org/file/bot$token/$filePath")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("File download failed (HTTP ${resp.code})")
            val body = resp.body ?: error("Empty file response")
            val contentLen = body.contentLength()
            if (contentLen > maxBytes) error("File exceeds 10 MB safety limit.")
            val out = ByteArrayOutputStream()
            body.byteStream().use { input ->
                val buf = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val read = input.read(buf)
                    if (read == -1) break
                    total += read
                    if (total > maxBytes) error("File exceeds 10 MB safety limit.")
                    out.write(buf, 0, read)
                }
            }
            out.toByteArray()
        }
    }

    fun sendPhoto(token: String, chatId: String, bytes: ByteArray, caption: String): Boolean {
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("chat_id", chatId)
            .addFormDataPart("caption", KeyMasker.redactOtpCodes(caption).take(900))
            .addFormDataPart(
                "photo",
                "screenshot.png",
                bytes.toRequestBody("image/png".toMediaType())
            )
            .build()
        val req = Request.Builder()
            .url("https://api.telegram.org/bot$token/sendPhoto")
            .post(body)
            .build()
        return runCatching { httpClient.newCall(req).execute().use { it.isSuccessful } }.getOrDefault(false)
    }

    fun sendDocument(token: String, chatId: String, filename: String, bytes: ByteArray, caption: String): Boolean {
        val mime = when {
            filename.endsWith(".pdf", ignoreCase = true) -> "application/pdf"
            filename.endsWith(".html", ignoreCase = true) -> "text/html"
            filename.endsWith(".txt", ignoreCase = true) -> "text/plain"
            else -> "application/octet-stream"
        }
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("chat_id", chatId)
            .addFormDataPart("caption", MessageFormatter.cleanPlainText(KeyMasker.redactOtpCodes(caption)).take(900))
            .addFormDataPart(
                "document",
                filename,
                bytes.toRequestBody(mime.toMediaType())
            )
            .build()
        val req = Request.Builder()
            .url("https://api.telegram.org/bot$token/sendDocument")
            .post(body)
            .build()
        return runCatching { httpClient.newCall(req).execute().use { it.isSuccessful } }.getOrDefault(false)
    }

    /**
     * Sends synthesized voice/audio back to the Telegram owner.
     * Uses `sendVoice` for OGG/Opus and `sendAudio` for WAV/MP3 so playback always works cleanly.
     */
    fun sendVoiceOrAudio(
        token: String,
        chatId: String,
        filename: String,
        bytes: ByteArray,
        mimeType: String = "audio/wav",
        caption: String = ""
    ): Boolean {
        val isOgg = mimeType.contains("ogg", ignoreCase = true) || filename.endsWith(".ogg", ignoreCase = true)
        val endpoint = if (isOgg) "sendVoice" else "sendAudio"
        val fieldName = if (isOgg) "voice" else "audio"
        val builder = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("chat_id", chatId)
        if (caption.isNotBlank()) {
            builder.addFormDataPart("caption", MessageFormatter.cleanPlainText(KeyMasker.redactOtpCodes(caption)).take(900))
        }
        builder.addFormDataPart(fieldName, filename, bytes.toRequestBody(mimeType.toMediaType()))
        val req = Request.Builder()
            .url("https://api.telegram.org/bot$token/$endpoint")
            .post(builder.build())
            .build()
        return runCatching { httpClient.newCall(req).execute().use { it.isSuccessful } }.getOrDefault(false)
    }

    private fun sendMessageInternal(
        token: String,
        chatId: String,
        text: String,
        replyMarkup: JSONObject?,
        parseMode: String?
    ): TelegramSentMessage {
        val payload = JSONObject()
            .put("chat_id", chatId)
            .put("text", text)
            .apply {
                if (parseMode != null) put("parse_mode", parseMode)
                if (replyMarkup != null) put("reply_markup", replyMarkup)
            }
        val req = Request.Builder()
            .url("https://api.telegram.org/bot$token/sendMessage")
            .post(payload.toString().toRequestBody(JSON_TYPE))
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use TelegramSentMessage(0L, false)
                val root = JSONObject(resp.body?.string().orEmpty())
                val msgId = root.optJSONObject("result")?.optLong("message_id", 0L) ?: 0L
                TelegramSentMessage(msgId, root.optBoolean("ok", false))
            }
        }.getOrDefault(TelegramSentMessage(0L, false))
    }

    companion object {
        const val MAX_CHUNK_LEN = 3900
        const val MAX_DOWNLOAD_BYTES = 10L * 1024L * 1024L
        private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()

        fun escapeHtml(raw: String): String = raw
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")

        fun splitLongMessage(text: String, maxLen: Int = MAX_CHUNK_LEN): List<String> {
            val clean = text.trim()
            if (clean.length <= maxLen) return listOf(clean)
            val chunks = mutableListOf<String>()
            var start = 0
            while (start < clean.length) {
                val end = (start + maxLen).coerceAtMost(clean.length)
                val cut = if (end < clean.length) {
                    val lastNewline = clean.lastIndexOf('\n', end - 1)
                    if (lastNewline > start + 200) lastNewline + 1 else end
                } else {
                    end
                }
                chunks.add(clean.substring(start, cut).trimEnd())
                start = cut
            }
            return chunks.filter { it.isNotEmpty() }
        }
    }
}
