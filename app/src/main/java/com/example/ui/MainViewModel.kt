package com.example.ui

import android.app.Application
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DownloadedDocument
import com.example.data.PortalBookmark
import com.example.data.PortalConnectivityChecker
import com.example.data.PortalConnectivityState
import com.example.data.PortalConstants
import com.example.data.PortalPreferences
import com.example.data.PortalPreferencesRepository
import com.example.data.PortalSystemHelper
import com.example.data.ResolvedDownloadItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppDestination(val label: String) {
    HOME("Beranda"),
    PORTAL("Portal TTE"),
    GUIDE("Panduan"),
    DOWNLOADS("Unduhan")
}

data class PortalLoadCommand(
    val url: String = PortalConstants.LOGIN_URL,
    val nonce: Long = 0L
)

data class PortalWebState(
    val currentUrl: String = PortalConstants.LOGIN_URL,
    val pageTitle: String = "Masuk Portal TTE Polri",
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isDesktopMode: Boolean = false,
    val errorMessage: String? = null,
    val sslBlockedHost: String? = null
)

data class MainUiState(
    val selectedTab: AppDestination = AppDestination.HOME,
    val connectivityState: PortalConnectivityState = PortalConnectivityState.Checking,
    val preferences: PortalPreferences = PortalPreferences(),
    val webState: PortalWebState = PortalWebState(),
    val loadCommand: PortalLoadCommand = PortalLoadCommand(),
    val resolvedDownloads: List<ResolvedDownloadItem> = emptyList(),
    val clearSessionNonce: Long = 0L,
    val reloadNonce: Long = 0L,
    val backWebNonce: Long = 0L,
    val forwardWebNonce: Long = 0L
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = PortalPreferencesRepository(application)
    private val connectivityChecker = PortalConnectivityChecker(application)

    private val _selectedTab = MutableStateFlow(AppDestination.HOME)
    private val _connectivity = MutableStateFlow<PortalConnectivityState>(PortalConnectivityState.Checking)
    private val _webState = MutableStateFlow(PortalWebState())
    private val _loadCommand = MutableStateFlow(PortalLoadCommand())
    private val _downloadRefreshTrigger = MutableStateFlow(0L)
    private val _clearSessionNonce = MutableStateFlow(0L)
    private val _reloadNonce = MutableStateFlow(0L)
    private val _backWebNonce = MutableStateFlow(0L)
    private val _forwardWebNonce = MutableStateFlow(0L)

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private var desktopModeInitialized = false

    private val webControlFlow = combine(
        _webState,
        _loadCommand,
        _clearSessionNonce,
        _reloadNonce,
        _backWebNonce
    ) { web, loadCmd, clearNonce, reloadNonce, backNonce ->
        WebControlsBundle(web, loadCmd, clearNonce, reloadNonce, backNonce)
    }

    val uiState: StateFlow<MainUiState> = combine(
        _selectedTab,
        _connectivity,
        repository.preferencesFlow,
        webControlFlow,
        combine(_downloadRefreshTrigger, _forwardWebNonce) { refresh, forward -> refresh to forward }
    ) { tab, connectivity, prefs, webControls, (_, forwardNonce) ->
        val resolved = PortalSystemHelper.resolveDownloadItems(
            getApplication(),
            prefs.downloads
        )

        MainUiState(
            selectedTab = tab,
            connectivityState = connectivity,
            preferences = prefs,
            webState = webControls.webState,
            loadCommand = webControls.loadCommand,
            resolvedDownloads = resolved,
            clearSessionNonce = webControls.clearSessionNonce,
            reloadNonce = webControls.reloadNonce,
            backWebNonce = webControls.backWebNonce,
            forwardWebNonce = forwardNonce
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MainUiState()
    )

    private data class WebControlsBundle(
        val webState: PortalWebState,
        val loadCommand: PortalLoadCommand,
        val clearSessionNonce: Long,
        val reloadNonce: Long,
        val backWebNonce: Long
    )

    init {
        refreshConnectivity()
        viewModelScope.launch {
            repository.preferencesFlow.collect { prefs ->
                if (!desktopModeInitialized) {
                    desktopModeInitialized = true
                    _webState.update { it.copy(isDesktopMode = prefs.desktopModeDefault) }
                }
            }
        }
    }

    fun selectTab(tab: AppDestination) {
        _selectedTab.value = tab
        if (tab == AppDestination.DOWNLOADS) {
            refreshDownloadStatuses()
        }
    }

    fun openPortalUrl(url: String = PortalConstants.LOGIN_URL, forceDesktopMode: Boolean? = null) {
        if (forceDesktopMode != null) {
            _webState.update { it.copy(isDesktopMode = forceDesktopMode, errorMessage = null) }
        } else {
            _webState.update { it.copy(errorMessage = null) }
        }
        _loadCommand.value = PortalLoadCommand(
            url = url,
            nonce = System.currentTimeMillis()
        )
        _selectedTab.value = AppDestination.PORTAL
    }

    fun refreshConnectivity() {
        viewModelScope.launch {
            _connectivity.value = PortalConnectivityState.Checking
            _connectivity.value = connectivityChecker.checkPortalReachability()
        }
    }

    fun updateWebProgress(isLoading: Boolean, progress: Int, currentUrl: String?, title: String?) {
        _webState.update { state ->
            state.copy(
                isLoading = isLoading,
                progress = progress,
                currentUrl = currentUrl?.takeIf { it.isNotBlank() } ?: state.currentUrl,
                pageTitle = title?.takeIf { it.isNotBlank() } ?: state.pageTitle
            )
        }
    }

    fun updateWebNavigationState(canGoBack: Boolean, canGoForward: Boolean, url: String?) {
        _webState.update { state ->
            state.copy(
                canGoBack = canGoBack,
                canGoForward = canGoForward,
                currentUrl = url?.takeIf { it.isNotBlank() } ?: state.currentUrl
            )
        }
    }

    fun setWebError(message: String?) {
        _webState.update { it.copy(errorMessage = message, isLoading = false) }
    }

    fun setSslBlockedHost(host: String?) {
        _webState.update { it.copy(sslBlockedHost = host, isLoading = false) }
    }

    fun toggleDesktopMode() {
        _webState.update { it.copy(isDesktopMode = !it.isDesktopMode) }
        _reloadNonce.update { it + 1 }
    }

    fun requestWebReload() {
        _webState.update { it.copy(errorMessage = null) }
        _reloadNonce.update { it + 1 }
    }

    fun requestWebBack() {
        _backWebNonce.update { it + 1 }
    }

    fun requestWebForward() {
        _forwardWebNonce.update { it + 1 }
    }

    fun saveBookmark(title: String, url: String) {
        viewModelScope.launch {
            val cleanTitle = title.trim().ifBlank { "Halaman TTE Polri" }
            val cleanUrl = url.trim().ifBlank { PortalConstants.LOGIN_URL }
            repository.addBookmark(
                PortalBookmark(
                    id = "${System.currentTimeMillis()}",
                    title = cleanTitle,
                    url = cleanUrl,
                    createdAtMillis = System.currentTimeMillis()
                )
            )
            _events.tryEmit("Pintasan \"$cleanTitle\" tersimpan")
        }
    }

    fun removeBookmark(bookmarkId: String) {
        viewModelScope.launch {
            repository.removeBookmark(bookmarkId)
            _events.tryEmit("Pintasan dihapus")
        }
    }

    fun recordDownload(document: DownloadedDocument) {
        viewModelScope.launch {
            repository.addDownload(document)
            _downloadRefreshTrigger.value = System.currentTimeMillis()
            _events.tryEmit("Mengunduh ${document.fileName}")
        }
    }

    fun refreshDownloadStatuses() {
        _downloadRefreshTrigger.value = System.currentTimeMillis()
    }

    fun clearDownloadHistory() {
        viewModelScope.launch {
            repository.clearDownloads()
            _events.tryEmit("Daftar riwayat unduhan dibersihkan")
        }
    }

    fun setDesktopModeDefault(enabled: Boolean) {
        viewModelScope.launch {
            repository.setDesktopModeDefault(enabled)
        }
    }

    fun setOpenExternalInBrowser(enabled: Boolean) {
        viewModelScope.launch {
            repository.setOpenExternalInBrowser(enabled)
        }
    }

    fun setDynamicColorEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setDynamicColorEnabled(enabled)
        }
    }

    fun clearPortalSessionAndCache() {
        viewModelScope.launch(Dispatchers.Main) {
            runCatching {
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().flush()
                WebStorage.getInstance().deleteAllData()
            }
            _clearSessionNonce.update { it + 1 }
            _events.tryEmit("Sesi login, cookie, dan cache portal telah dibersihkan")
        }
    }

    fun emitMessage(message: String) {
        _events.tryEmit(message)
    }
}
