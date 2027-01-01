package com.salik.agent.automation

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore

data class FileHit(val name: String, val uri: Uri, val mime: String, val size: Long)

/**
 * Queries app-accessible files via MediaStore (zero broad storage permissions required
 * for app-owned / shared collection entries; gracefully returns empty if restricted).
 */
class FileSearchEngine(private val context: Context) {

    fun search(query: String, limit: Int = 15): List<FileHit> {
        val clean = query.trim()
        if (clean.isEmpty()) return emptyList()
        val hits = mutableListOf<FileHit>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Files.getContentUri("external")
        }

        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.MIME_TYPE,
            MediaStore.Files.FileColumns.SIZE
        )
        val selection = "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?"
        val args = arrayOf("%$clean%")

        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                selection,
                args,
                "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MIME_TYPE)
                val sizeIdx = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.SIZE)
                while (cursor.moveToNext() && hits.size < limit) {
                    val id = cursor.getLong(idIdx)
                    val uri = Uri.withAppendedPath(collection, id.toString())
                    hits.add(
                        FileHit(
                            name = cursor.getString(nameIdx) ?: "file",
                            uri = uri,
                            mime = cursor.getString(mimeIdx) ?: "application/octet-stream",
                            size = cursor.getLong(sizeIdx)
                        )
                    )
                }
            }
        }
        return hits
    }

    fun open(hit: FileHit): Boolean = runCatching {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(hit.uri, hit.mime)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}
