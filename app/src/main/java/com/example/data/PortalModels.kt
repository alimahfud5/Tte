package com.example.data

object PortalConstants {
    const val LOGIN_URL = "https://tte.polri.go.id/masuk"
    const val ROOT_URL = "https://tte.polri.go.id"
    const val ALLOWED_HOST_SUFFIX = "polri.go.id"
    const val DESKTOP_USER_AGENT =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
}

data class PortalBookmark(
    val id: String,
    val title: String,
    val url: String,
    val createdAtMillis: Long
)

data class DownloadedDocument(
    val downloadId: Long,
    val fileName: String,
    val mimeType: String,
    val sourceUrl: String,
    val timestampMillis: Long,
    val localUriString: String? = null
)

data class PortalPreferences(
    val desktopModeDefault: Boolean = false,
    val openExternalInBrowser: Boolean = true,
    val dynamicColorEnabled: Boolean = false,
    val bookmarks: List<PortalBookmark> = emptyList(),
    val downloads: List<DownloadedDocument> = emptyList()
)

sealed interface PortalConnectivityState {
    data object Checking : PortalConnectivityState
    data class Online(
        val httpCode: Int,
        val latencyMs: Long,
        val checkedAtMillis: Long
    ) : PortalConnectivityState
    data class Unreachable(
        val reason: String,
        val checkedAtMillis: Long
    ) : PortalConnectivityState
}

enum class DownloadItemStatus {
    PENDING,
    RUNNING,
    SUCCESSFUL,
    FAILED,
    LOCAL_SAVED,
    UNKNOWN
}

data class ResolvedDownloadItem(
    val record: DownloadedDocument,
    val status: DownloadItemStatus,
    val contentUriString: String?
)
