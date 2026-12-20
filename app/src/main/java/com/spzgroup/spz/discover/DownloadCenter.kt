package com.spzgroup.spz.discover

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import java.io.File

// A small wrapper around Android's DownloadManager. The system does the downloading,
// so it goes on when the user leaves the app, shows its progress in the notification bar
// and continues by itself after a lost connection.
class DownloadCenter(private val context: Context) {

    private val manager = context.getSystemService(DownloadManager::class.java)

    data class Status(
        val running: Boolean,
        val succeeded: Boolean,
        val failed: Boolean,
        val downloadedBytes: Long,
        val totalBytes: Long, // -1 while unknown
        val localPath: String?
    )

    // The app's own folder on the phone's storage. Files there need no permission
    // and are removed when the app is uninstalled.
    fun folder(name: String): File = File(context.getExternalFilesDir(null) ?: context.filesDir, name)

    // Starts a download and returns its id
    fun enqueue(url: String, target: File, title: String, notifyWhenDone: Boolean): Long {
        target.parentFile?.mkdirs()
        target.delete() // otherwise Android saves it under a new name

        val visibility = if (notifyWhenDone) {
            DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
        } else {
            DownloadManager.Request.VISIBILITY_VISIBLE // chapters: no "done" notification for each one
        }

        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle(title)
            .setDescription("SPZ")
            .setNotificationVisibility(visibility)
            .setDestinationUri(Uri.fromFile(target))
            .addRequestHeader("User-Agent", CatalogApi.USER_AGENT)
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(true)
        return manager.enqueue(request)
    }

    // The state of several downloads. A download that Android no longer knows is missing from the map.
    fun query(ids: List<Long>): Map<Long, Status> {
        if (ids.isEmpty()) return emptyMap()
        val result = mutableMapOf<Long, Status>()
        val query = DownloadManager.Query().setFilterById(*ids.toLongArray())

        manager.query(query)?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_ID)
            val statusColumn = cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)
            val doneColumn = cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
            val totalColumn = cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
            val uriColumn = cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI)

            while (cursor.moveToNext()) {
                val status = cursor.getInt(statusColumn)
                val uri = cursor.getString(uriColumn)
                result[cursor.getLong(idColumn)] = Status(
                    running = status == DownloadManager.STATUS_RUNNING ||
                        status == DownloadManager.STATUS_PENDING ||
                        status == DownloadManager.STATUS_PAUSED,
                    succeeded = status == DownloadManager.STATUS_SUCCESSFUL,
                    failed = status == DownloadManager.STATUS_FAILED,
                    downloadedBytes = cursor.getLong(doneColumn),
                    totalBytes = cursor.getLong(totalColumn),
                    localPath = uri?.let { Uri.parse(it).path }
                )
            }
        }
        return result
    }

    // Stops downloads that are still running. Never call it for finished ones:
    // Android would delete the downloaded file too.
    fun cancel(ids: List<Long>) {
        if (ids.isNotEmpty()) manager.remove(*ids.toLongArray())
    }
}
