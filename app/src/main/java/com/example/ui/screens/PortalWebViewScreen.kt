package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import com.example.data.DownloadedDocument
import com.example.data.PortalConstants
import com.example.data.PortalSystemHelper
import com.example.ui.PortalLoadCommand
import com.example.ui.PortalWebState
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StatusOnline
import com.example.ui.theme.StatusWarning
import org.json.JSONObject

private class BlobDownloadBridge(
    private val onBlobReady: (base64Data: String, fileName: String, mimeType: String) -> Unit
) {
    @JavascriptInterface
    fun onBlobData(base64Data: String, fileName: String, mimeType: String) {
        onBlobReady(base64Data, fileName, mimeType)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PortalWebViewScreen(
    isVisible: Boolean,
    webState: PortalWebState,
    loadCommand: PortalLoadCommand,
    openExternalInBrowser: Boolean,
    clearSessionNonce: Long,
    reloadNonce: Long,
    backWebNonce: Long,
    forwardWebNonce: Long,
    onProgressChanged: (isLoading: Boolean, progress: Int, url: String?, title: String?) -> Unit,
    onNavigationStateChanged: (canGoBack: Boolean, canGoForward: Boolean, url: String?) -> Unit,
    onWebError: (String?) -> Unit,
    onSslBlockedHost: (String?) -> Unit,
    onToggleDesktopMode: () -> Unit,
    onReload: () -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onGoLoginHome: () -> Unit,
    onSaveBookmark: (title: String, url: String) -> Unit,
    onRecordDownload: (DownloadedDocument) -> Unit,
    onClearSession: () -> Unit,
    onNotify: (String) -> Unit,
    onExitPortalToHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    var defaultUserAgent by remember { mutableStateOf<String?>(null) }
    var lastHandledLoadNonce by remember { mutableStateOf(-1L) }
    var lastHandledClearNonce by remember { mutableStateOf(clearSessionNonce) }
    var lastHandledReloadNonce by remember { mutableStateOf(reloadNonce) }
    var lastHandledBackNonce by remember { mutableStateOf(backWebNonce) }
    var lastHandledForwardNonce by remember { mutableStateOf(forwardWebNonce) }

    var showOverflowMenu by remember { mutableStateOf(false) }
    var showBookmarkDialog by remember { mutableStateOf(false) }
    var bookmarkTitleInput by remember { mutableStateOf("") }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val parsed = WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
        val fallbackUri = result.data?.data?.let { arrayOf(it) }
        pendingFileCallback?.onReceiveValue(parsed ?: fallbackUri)
        pendingFileCallback = null
    }

    // Intercept hardware back only when Portal tab is visible
    BackHandler(enabled = isVisible) {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onExitPortalToHome()
        }
    }

    // Handle explicit load commands (e.g., clicking "Masuk ke Portal TTE" or a bookmark)
    LaunchedEffect(loadCommand.nonce, webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (loadCommand.nonce != lastHandledLoadNonce) {
            lastHandledLoadNonce = loadCommand.nonce
            applyDesktopUserAgent(wv, webState.isDesktopMode, defaultUserAgent)
            wv.loadUrl(loadCommand.url)
        }
    }

    LaunchedEffect(reloadNonce) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (reloadNonce != lastHandledReloadNonce) {
            lastHandledReloadNonce = reloadNonce
            applyDesktopUserAgent(wv, webState.isDesktopMode, defaultUserAgent)
            wv.reload()
        }
    }

    LaunchedEffect(backWebNonce) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (backWebNonce != lastHandledBackNonce) {
            lastHandledBackNonce = backWebNonce
            if (wv.canGoBack()) wv.goBack()
        }
    }

    LaunchedEffect(forwardWebNonce) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (forwardWebNonce != lastHandledForwardNonce) {
            lastHandledForwardNonce = forwardWebNonce
            if (wv.canGoForward()) wv.goForward()
        }
    }

    LaunchedEffect(clearSessionNonce) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (clearSessionNonce != lastHandledClearNonce) {
            lastHandledClearNonce = clearSessionNonce
            wv.clearCache(true)
            wv.clearHistory()
            wv.clearFormData()
            wv.loadUrl(PortalConstants.LOGIN_URL)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            pendingFileCallback?.onReceiveValue(null)
            pendingFileCallback = null
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    if (showBookmarkDialog) {
        AlertDialog(
            onDismissRequest = { showBookmarkDialog = false },
            title = { Text("Simpan Pintasan Halaman") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = webState.currentUrl,
                        fontFamily = JetBrainsMonoFamily,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    OutlinedTextField(
                        value = bookmarkTitleInput,
                        onValueChange = { bookmarkTitleInput = it },
                        label = { Text("Nama Pintasan") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bookmark_title_input")
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showBookmarkDialog = false
                        onSaveBookmark(bookmarkTitleInput, webState.currentUrl)
                    },
                    modifier = Modifier.testTag("confirm_save_bookmark_button")
                ) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBookmarkDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }

    if (webState.sslBlockedHost != null) {
        AlertDialog(
            onDismissRequest = { onSslBlockedHost(null) },
            icon = {
                Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Koneksi Tidak Aman Diblokir") },
            text = {
                Text(
                    "Sertifikat keamanan SSL/TLS untuk ${webState.sslBlockedHost} tidak valid atau tidak tepercaya. Demi keamanan akun dan passphrase TTE Anda, koneksi dihentikan."
                )
            },
            confirmButton = {
                TextButton(onClick = { onSslBlockedHost(null) }) {
                    Text("Mengerti")
                }
            }
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        if (isVisible) {
            PortalTopToolbar(
                webState = webState,
                showOverflowMenu = showOverflowMenu,
                onToggleOverflow = { showOverflowMenu = it },
                onBack = onBack,
                onForward = onForward,
                onToggleDesktopMode = onToggleDesktopMode,
                onReload = onReload,
                onOpenBookmarkDialog = {
                    bookmarkTitleInput = webState.pageTitle.ifBlank { "Halaman TTE Polri" }
                    showBookmarkDialog = true
                },
                onGoLoginHome = onGoLoginHome,
                onCopyUrl = {
                    PortalSystemHelper.copyToClipboard(context, "URL Portal TTE", webState.currentUrl)
                    onNotify("Tautan disalin ke papan klip")
                },
                onOpenExternal = {
                    PortalSystemHelper.openInExternalBrowser(context, webState.currentUrl)
                },
                onClearSession = onClearSession
            )

            if (webState.isLoading) {
                LinearProgressIndicator(
                    progress = { (webState.progress.coerceIn(5, 100)) / 100f },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        defaultUserAgent = settings.userAgentString
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            databaseEnabled = true
                            allowFileAccess = false
                            allowContentAccess = true
                            setSupportZoom(true)
                            builtInZoomControls = true
                            displayZoomControls = false
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            javaScriptCanOpenWindowsAutomatically = false
                        }

                        addJavascriptInterface(
                            BlobDownloadBridge { base64, fileName, mimeType ->
                                post {
                                    val saved = PortalSystemHelper.saveBase64OrDataDownload(
                                        context = ctx,
                                        dataUriOrBase64 = base64,
                                        suggestedFileName = fileName,
                                        mimeType = mimeType
                                    )
                                    if (saved != null) {
                                        onRecordDownload(saved)
                                    } else {
                                        onNotify("Gagal menyimpan dokumen dari portal")
                                    }
                                }
                            },
                            "AndroidBlobBridge"
                        )

                        setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                            when {
                                url.startsWith("blob:", ignoreCase = true) -> {
                                    val guessedName = URLUtil.guessFileName(
                                        url,
                                        contentDisposition,
                                        mimeType ?: "application/pdf"
                                    )
                                    val jsSafeUrl = JSONObject.quote(url)
                                    val jsSafeName = JSONObject.quote(guessedName)
                                    val jsSafeMime = JSONObject.quote(mimeType ?: "application/pdf")
                                    evaluateJavascript(
                                        """
                                        (function() {
                                          fetch($jsSafeUrl)
                                            .then(function(r) { return r.blob(); })
                                            .then(function(blob) {
                                              var reader = new FileReader();
                                              reader.onloadend = function() {
                                                if (window.AndroidBlobBridge) {
                                                  window.AndroidBlobBridge.onBlobData(reader.result, $jsSafeName, $jsSafeMime);
                                                }
                                              };
                                              reader.readAsDataURL(blob);
                                            });
                                        })();
                                        """.trimIndent(),
                                        null
                                    )
                                }

                                url.startsWith("data:", ignoreCase = true) -> {
                                    val guessedName = URLUtil.guessFileName(
                                        url,
                                        contentDisposition,
                                        mimeType ?: "application/pdf"
                                    )
                                    val doc = PortalSystemHelper.saveBase64OrDataDownload(
                                        context = ctx,
                                        dataUriOrBase64 = url,
                                        suggestedFileName = guessedName,
                                        mimeType = mimeType
                                    )
                                    if (doc != null) {
                                        onRecordDownload(doc)
                                    } else {
                                        onNotify("Gagal menyimpan dokumen data URI")
                                    }
                                }

                                else -> {
                                    val doc = PortalSystemHelper.enqueueHttpDownload(
                                        context = ctx,
                                        url = url,
                                        userAgent = userAgent,
                                        contentDisposition = contentDisposition,
                                        mimeType = mimeType
                                    )
                                    if (doc != null) {
                                        onRecordDownload(doc)
                                    } else {
                                        onNotify("Tidak dapat memulai unduhan. Coba buka di browser.")
                                    }
                                }
                            }
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                onProgressChanged(
                                    newProgress < 100,
                                    newProgress,
                                    view?.url,
                                    view?.title
                                )
                            }

                            override fun onReceivedTitle(view: WebView?, title: String?) {
                                onProgressChanged(false, 100, view?.url, title)
                            }

                            override fun onShowFileChooser(
                                webView: WebView?,
                                filePathCallback: ValueCallback<Array<Uri>>?,
                                fileChooserParams: FileChooserParams?
                            ): Boolean {
                                pendingFileCallback?.onReceiveValue(null)
                                pendingFileCallback = filePathCallback

                                val chooserIntent = runCatching {
                                    fileChooserParams?.createIntent()
                                }.getOrNull() ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                                    addCategory(Intent.CATEGORY_OPENABLE)
                                    type = "*/*"
                                }

                                return runCatching {
                                    filePickerLauncher.launch(chooserIntent)
                                    true
                                }.getOrElse {
                                    pendingFileCallback?.onReceiveValue(null)
                                    pendingFileCallback = null
                                    onNotify("Tidak dapat membuka pemilih berkas perangkat")
                                    false
                                }
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                onWebError(null)
                                onProgressChanged(true, 15, url, view?.title)
                                onNavigationStateChanged(
                                    view?.canGoBack() ?: false,
                                    view?.canGoForward() ?: false,
                                    url
                                )
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                CookieManager.getInstance().flush()
                                onProgressChanged(false, 100, url, view?.title)
                                onNavigationStateChanged(
                                    view?.canGoBack() ?: false,
                                    view?.canGoForward() ?: false,
                                    url
                                )
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?
                            ) {
                                if (request?.isForMainFrame == true) {
                                    val desc = error?.description?.toString()
                                        ?: "Tidak dapat memuat halaman portal."
                                    onWebError(desc)
                                }
                            }

                            override fun onReceivedSslError(
                                view: WebView?,
                                handler: SslErrorHandler?,
                                error: SslError?
                            ) {
                                // Never bypass SSL errors
                                handler?.cancel()
                                val host = error?.url?.let { runCatching { it.toUri().host }.getOrNull() }
                                    ?: "tte.polri.go.id"
                                onSslBlockedHost(host)
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val targetUri = request?.url ?: return false
                                val scheme = targetUri.scheme?.lowercase() ?: return false

                                if (scheme == "tel" || scheme == "mailto" || scheme == "intent") {
                                    runCatching {
                                        ctx.startActivity(Intent(Intent.ACTION_VIEW, targetUri))
                                    }
                                    return true
                                }

                                val host = targetUri.host?.lowercase().orEmpty()
                                val isGovernmentDomain = host.endsWith("polri.go.id") || host.endsWith(".go.id")
                                if (openExternalInBrowser && host.isNotBlank() && !isGovernmentDomain) {
                                    PortalSystemHelper.openInExternalBrowser(ctx, targetUri.toString())
                                    return true
                                }
                                return false
                            }
                        }

                        applyDesktopUserAgent(this, webState.isDesktopMode, defaultUserAgent)
                        lastHandledLoadNonce = loadCommand.nonce
                        loadUrl(loadCommand.url)
                        webViewRef = this
                    }
                },
                update = { view ->
                    view.visibility = if (isVisible) View.VISIBLE else View.GONE
                }
            )

            if (isVisible && webState.errorMessage != null) {
                PortalErrorOverlay(
                    message = webState.errorMessage,
                    currentUrl = webState.currentUrl,
                    onRetry = onReload,
                    onOpenExternal = {
                        PortalSystemHelper.openInExternalBrowser(context, webState.currentUrl)
                    }
                )
            }
        }
    }
}

private fun applyDesktopUserAgent(
    webView: WebView,
    desktopMode: Boolean,
    defaultUserAgent: String?
) {
    val targetUa = if (desktopMode) PortalConstants.DESKTOP_USER_AGENT else defaultUserAgent
    if (!targetUa.isNullOrBlank() && webView.settings.userAgentString != targetUa) {
        webView.settings.userAgentString = targetUa
    }
}

@Composable
private fun PortalTopToolbar(
    webState: PortalWebState,
    showOverflowMenu: Boolean,
    onToggleOverflow: (Boolean) -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onReload: () -> Unit,
    onOpenBookmarkDialog: () -> Unit,
    onGoLoginHome: () -> Unit,
    onCopyUrl: () -> Unit,
    onOpenExternal: () -> Unit,
    onClearSession: () -> Unit
) {
    val parsedUri = remember(webState.currentUrl) { runCatching { webState.currentUrl.toUri() }.getOrNull() }
    val isHttpsPolri = parsedUri?.scheme == "https" &&
        (parsedUri.host?.endsWith("polri.go.id") == true || parsedUri.host?.endsWith("go.id") == true)
    val displayUrl = remember(parsedUri, webState.currentUrl) {
        val host = parsedUri?.host
        val path = parsedUri?.path?.takeIf { it.isNotBlank() && it != "/" }.orEmpty()
        if (!host.isNullOrBlank()) "$host$path" else webState.currentUrl
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                enabled = webState.canGoBack,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("portal_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Halaman sebelumnya"
                )
            }

            IconButton(
                onClick = onForward,
                enabled = webState.canGoForward,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("portal_forward_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Halaman berikutnya"
                )
            }

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 38.dp),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (isHttpsPolri) Icons.Filled.Lock else Icons.Filled.Warning,
                        contentDescription = if (isHttpsPolri) "Koneksi HTTPS aman" else "Periksa alamat URL",
                        tint = if (isHttpsPolri) StatusOnline else StatusWarning,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = displayUrl,
                        fontFamily = JetBrainsMonoFamily,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(
                onClick = onToggleDesktopMode,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("portal_desktop_toggle_button")
            ) {
                Icon(
                    imageVector = if (webState.isDesktopMode) Icons.Filled.DesktopWindows else Icons.Filled.PhoneAndroid,
                    contentDescription = if (webState.isDesktopMode) "Mode Desktop aktif, ketuk untuk Mode Seluler" else "Mode Seluler aktif, ketuk untuk Mode Desktop",
                    tint = if (webState.isDesktopMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box {
                IconButton(
                    onClick = { onToggleOverflow(true) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("portal_overflow_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = "Menu portal lainnya"
                    )
                }

                DropdownMenu(
                    expanded = showOverflowMenu,
                    onDismissRequest = { onToggleOverflow(false) }
                ) {
                    DropdownMenuItem(
                        text = { Text("Muat Ulang Halaman") },
                        leadingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null) },
                        onClick = {
                            onToggleOverflow(false)
                            onReload()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Ke Halaman Masuk TTE") },
                        leadingIcon = { Icon(Icons.Filled.Home, contentDescription = null) },
                        onClick = {
                            onToggleOverflow(false)
                            onGoLoginHome()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Simpan Pintasan") },
                        leadingIcon = { Icon(Icons.Filled.BookmarkAdd, contentDescription = null) },
                        onClick = {
                            onToggleOverflow(false)
                            onOpenBookmarkDialog()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Salin Tautan") },
                        leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                        onClick = {
                            onToggleOverflow(false)
                            onCopyUrl()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Buka di Browser Sistem") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null) },
                        onClick = {
                            onToggleOverflow(false)
                            onOpenExternal()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Bersihkan Sesi & Cache") },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.CleaningServices,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        onClick = {
                            onToggleOverflow(false)
                            onClearSession()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PortalErrorOverlay(
    message: String,
    currentUrl: String,
    onRetry: () -> Unit,
    onOpenExternal: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.CloudOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(48.dp)
            )
            Text(
                text = "Halaman Portal Tidak Dapat Dimuat",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = currentUrl,
                fontFamily = JetBrainsMonoFamily,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onRetry,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("portal_retry_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Muat Ulang")
                }
                OutlinedButton(
                    onClick = onOpenExternal,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("portal_error_open_browser_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Browser")
                }
            }
        }
    }
}
