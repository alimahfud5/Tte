package com.example.data

import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.URLUtil
import androidx.core.net.toUri
import java.io.File
import java.io.FileOutputStream

object PortalSystemHelper {

    fun openInExternalBrowser(context: Context, url: String): Boolean {
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, url.toUri()).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun enqueueHttpDownload(
        context: Context,
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?
    ): DownloadedDocument? {
        val resolvedMime = mimeType?.takeIf { it.isNotBlank() } ?: "application/pdf"
        val fileName = URLUtil.guessFileName(url, contentDisposition, resolvedMime)
            .ifBlank { "dokumen_tte_${System.currentTimeMillis()}.pdf" }

        return runCatching {
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val request = DownloadManager.Request(url.toUri()).apply {
                setTitle(fileName)
                setDescription("Dokumen dari Portal TTE Polri")
                setMimeType(resolvedMime)
                setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                )
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                val cookies = CookieManager.getInstance().getCookie(url)
                if (!cookies.isNullOrBlank()) {
                    addRequestHeader("Cookie", cookies)
                }
                if (!userAgent.isNullOrBlank()) {
                    addRequestHeader("User-Agent", userAgent)
                }
            }
            val downloadId = dm.enqueue(request)
            DownloadedDocument(
                downloadId = downloadId,
                fileName = fileName,
                mimeType = resolvedMime,
                sourceUrl = url,
                timestampMillis = System.currentTimeMillis()
            )
        }.getOrNull()
    }

    fun saveBase64OrDataDownload(
        context: Context,
        dataUriOrBase64: String,
        suggestedFileName: String?,
        mimeType: String?
    ): DownloadedDocument? {
        val parsedMime = mimeType?.takeIf { it.isNotBlank() }
            ?: extractMimeFromDataUri(dataUriOrBase64)
            ?: "application/pdf"
        val cleanName = (suggestedFileName?.takeIf { it.isNotBlank() }
            ?: "dokumen_tte_${System.currentTimeMillis()}.pdf")
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")

        val base64Payload = dataUriOrBase64.substringAfter("base64,", dataUriOrBase64)
        val bytes = runCatching { Base64.decode(base64Payload, Base64.DEFAULT) }.getOrNull()
            ?: return null

        val savedUriString = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, cleanName)
                put(MediaStore.Downloads.MIME_TYPE, parsedMime)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return null
            val wrote = runCatching {
                resolver.openOutputStream(uri)?.use { out ->
                    out.write(bytes)
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                true
            }.getOrDefault(false)
            if (!wrote) return null
            uri.toString()
        } else {
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
            val outFile = File(dir, cleanName)
            val wrote = runCatching {
                FileOutputStream(outFile).use { it.write(bytes) }
                true
            }.getOrDefault(false)
            if (!wrote) return null
            Uri.fromFile(outFile).toString()
        }

        return DownloadedDocument(
            downloadId = -System.currentTimeMillis(),
            fileName = cleanName,
            mimeType = parsedMime,
            sourceUrl = PortalConstants.LOGIN_URL,
            timestampMillis = System.currentTimeMillis(),
            localUriString = savedUriString
        )
    }

    private fun extractMimeFromDataUri(dataUri: String): String? {
        if (!dataUri.startsWith("data:")) return null
        return dataUri.substringAfter("data:").substringBefore(";").takeIf { it.contains("/") }
    }

    fun resolveDownloadItems(
        context: Context,
        records: List<DownloadedDocument>
    ): List<ResolvedDownloadItem> {
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
        return records.map { record ->
            if (record.downloadId < 0L || record.localUriString != null) {
                ResolvedDownloadItem(
                    record = record,
                    status = DownloadItemStatus.LOCAL_SAVED,
                    contentUriString = record.localUriString
                )
            } else if (dm == null) {
                ResolvedDownloadItem(record, DownloadItemStatus.UNKNOWN, null)
            } else {
                val query = DownloadManager.Query().setFilterById(record.downloadId)
                var cursor: Cursor? = null
                try {
                    cursor = dm.query(query)
                    if (cursor != null && cursor.moveToFirst()) {
                        val statusIdx = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                        val dmStatus = if (statusIdx >= 0) cursor.getInt(statusIdx) else -1
                        val mapped = when (dmStatus) {
                            DownloadManager.STATUS_PENDING -> DownloadItemStatus.PENDING
                            DownloadManager.STATUS_RUNNING -> DownloadItemStatus.RUNNING
                            DownloadManager.STATUS_SUCCESSFUL -> DownloadItemStatus.SUCCESSFUL
                            DownloadManager.STATUS_FAILED -> DownloadItemStatus.FAILED
                            else -> DownloadItemStatus.UNKNOWN
                        }
                        val uri = if (mapped == DownloadItemStatus.SUCCESSFUL) {
                            runCatching { dm.getUriForDownloadedFile(record.downloadId)?.toString() }
                                .getOrNull()
                        } else null
                        ResolvedDownloadItem(record, mapped, uri)
                    } else {
                        ResolvedDownloadItem(record, DownloadItemStatus.UNKNOWN, null)
                    }
                } finally {
                    cursor?.close()
                }
            }
        }
    }

    fun openDocumentUri(context: Context, uriString: String, mimeType: String): Boolean {
        return runCatching {
            val uri = Uri.parse(uriString)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun shareDocumentUri(context: Context, uriString: String, mimeType: String, title: String): Boolean {
        return runCatching {
            val uri = Uri.parse(uriString)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Bagikan Dokumen TTE").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }
}
