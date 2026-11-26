package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.data.PortalConstants
import com.example.data.PortalSystemHelper
import com.example.ui.screens.DownloadsAndSettingsScreen
import com.example.ui.screens.GuideScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PortalWebViewScreen
import com.example.ui.theme.AksesTteTheme

private data class NavTabMeta(
    val destination: AppDestination,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AksesTteApp(
    viewModel: MainViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    // Keep WebView mounted once user visits Portal tab so login session persists across tab switches
    var portalInitialized by remember { mutableStateOf(false) }
    LaunchedEffect(uiState.selectedTab) {
        if (uiState.selectedTab == AppDestination.PORTAL) {
            portalInitialized = true
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val navItems = remember {
        listOf(
            NavTabMeta(
                destination = AppDestination.HOME,
                selectedIcon = Icons.Filled.Home,
                unselectedIcon = Icons.Outlined.Home,
                testTag = "nav_tab_home"
            ),
            NavTabMeta(
                destination = AppDestination.PORTAL,
                selectedIcon = Icons.Filled.Public,
                unselectedIcon = Icons.Outlined.Public,
                testTag = "nav_tab_portal"
            ),
            NavTabMeta(
                destination = AppDestination.GUIDE,
                selectedIcon = Icons.Filled.MenuBook,
                unselectedIcon = Icons.Outlined.MenuBook,
                testTag = "nav_tab_guide"
            ),
            NavTabMeta(
                destination = AppDestination.DOWNLOADS,
                selectedIcon = Icons.Filled.Download,
                unselectedIcon = Icons.Outlined.Download,
                testTag = "nav_tab_downloads"
            )
        )
    }

    androidx.activity.compose.BackHandler(
        enabled = uiState.selectedTab == AppDestination.GUIDE ||
            uiState.selectedTab == AppDestination.DOWNLOADS
    ) {
        viewModel.selectTab(AppDestination.HOME)
    }

    AksesTteTheme(dynamicColor = uiState.preferences.dynamicColorEnabled) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWideScreen = maxWidth >= 600.dp

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    if (uiState.selectedTab != AppDestination.PORTAL) {
                        TopAppBar(
                            title = {
                                Text(
                                    text = when (uiState.selectedTab) {
                                        AppDestination.HOME -> stringResource(R.string.app_name)
                                        AppDestination.PORTAL -> stringResource(R.string.nav_portal)
                                        AppDestination.GUIDE -> "Panduan Layanan"
                                        AppDestination.DOWNLOADS -> "Unduhan & Setelan"
                                    },
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background
                            )
                        )
                    }
                },
                bottomBar = {
                    if (!isWideScreen) {
                        NavigationBar {
                            navItems.forEach { item ->
                                val selected = uiState.selectedTab == item.destination
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(item.destination) },
                                    modifier = Modifier.testTag(item.testTag),
                                    icon = {
                                        NavIconWithBadge(
                                            icon = if (selected) item.selectedIcon else item.unselectedIcon,
                                            label = item.destination.label,
                                            badgeCount = if (item.destination == AppDestination.DOWNLOADS) {
                                                uiState.resolvedDownloads.size
                                            } else 0
                                        )
                                    },
                                    label = { Text(item.destination.label) }
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (isWideScreen) {
                        NavigationRail(
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            navItems.forEach { item ->
                                val selected = uiState.selectedTab == item.destination
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(item.destination) },
                                    modifier = Modifier.testTag(item.testTag),
                                    icon = {
                                        NavIconWithBadge(
                                            icon = if (selected) item.selectedIcon else item.unselectedIcon,
                                            label = item.destination.label,
                                            badgeCount = if (item.destination == AppDestination.DOWNLOADS) {
                                                uiState.resolvedDownloads.size
                                            } else 0
                                        )
                                    },
                                    label = { Text(item.destination.label) }
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        if (portalInitialized) {
                            PortalWebViewScreen(
                                isVisible = uiState.selectedTab == AppDestination.PORTAL,
                                webState = uiState.webState,
                                loadCommand = uiState.loadCommand,
                                openExternalInBrowser = uiState.preferences.openExternalInBrowser,
                                clearSessionNonce = uiState.clearSessionNonce,
                                reloadNonce = uiState.reloadNonce,
                                backWebNonce = uiState.backWebNonce,
                                forwardWebNonce = uiState.forwardWebNonce,
                                onProgressChanged = viewModel::updateWebProgress,
                                onNavigationStateChanged = viewModel::updateWebNavigationState,
                                onWebError = viewModel::setWebError,
                                onSslBlockedHost = viewModel::setSslBlockedHost,
                                onToggleDesktopMode = viewModel::toggleDesktopMode,
                                onReload = viewModel::requestWebReload,
                                onBack = viewModel::requestWebBack,
                                onForward = viewModel::requestWebForward,
                                onGoLoginHome = { viewModel.openPortalUrl(PortalConstants.LOGIN_URL) },
                                onSaveBookmark = viewModel::saveBookmark,
                                onRecordDownload = viewModel::recordDownload,
                                onClearSession = viewModel::clearPortalSessionAndCache,
                                onNotify = viewModel::emitMessage,
                                onExitPortalToHome = { viewModel.selectTab(AppDestination.HOME) },
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        if (uiState.selectedTab != AppDestination.PORTAL) {
                            Surface(
                                modifier = Modifier.fillMaxSize(),
                                color = MaterialTheme.colorScheme.background
                            ) {
                                when (uiState.selectedTab) {
                                    AppDestination.HOME -> HomeScreen(
                                        connectivityState = uiState.connectivityState,
                                        bookmarks = uiState.preferences.bookmarks,
                                        isWideLayout = isWideScreen,
                                        onOpenLoginPortal = { forceDesktop ->
                                            viewModel.openPortalUrl(
                                                url = PortalConstants.LOGIN_URL,
                                                forceDesktopMode = forceDesktop
                                            )
                                        },
                                        onOpenUrlInPortal = { url ->
                                            viewModel.openPortalUrl(url = url)
                                        },
                                        onOpenInExternalBrowser = { url ->
                                            if (!PortalSystemHelper.openInExternalBrowser(context, url)) {
                                                viewModel.emitMessage("Browser eksternal tidak ditemukan")
                                            }
                                        },
                                        onRefreshConnectivity = viewModel::refreshConnectivity,
                                        onRemoveBookmark = viewModel::removeBookmark,
                                        onNavigateToGuide = { viewModel.selectTab(AppDestination.GUIDE) }
                                    )

                                    AppDestination.GUIDE -> GuideScreen(
                                        onOpenLoginPortal = {
                                            viewModel.openPortalUrl(PortalConstants.LOGIN_URL)
                                        }
                                    )

                                    AppDestination.DOWNLOADS -> DownloadsAndSettingsScreen(
                                        downloads = uiState.resolvedDownloads,
                                        preferences = uiState.preferences,
                                        onRefreshDownloads = viewModel::refreshDownloadStatuses,
                                        onOpenDocument = { uri, mime ->
                                            if (!PortalSystemHelper.openDocumentUri(context, uri, mime)) {
                                                viewModel.emitMessage("Tidak ada aplikasi penampil dokumen untuk membuka file ini")
                                            }
                                        },
                                        onShareDocument = { uri, mime, title ->
                                            if (!PortalSystemHelper.shareDocumentUri(context, uri, mime, title)) {
                                                viewModel.emitMessage("Tidak dapat membagikan dokumen")
                                            }
                                        },
                                        onClearDownloadHistory = viewModel::clearDownloadHistory,
                                        onToggleDesktopDefault = viewModel::setDesktopModeDefault,
                                        onToggleOpenExternalInBrowser = viewModel::setOpenExternalInBrowser,
                                        onToggleDynamicColor = viewModel::setDynamicColorEnabled,
                                        onClearPortalSession = viewModel::clearPortalSessionAndCache,
                                        onOpenExternalPortal = {
                                            PortalSystemHelper.openInExternalBrowser(context, PortalConstants.LOGIN_URL)
                                        }
                                    )

                                    AppDestination.PORTAL -> Unit
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavIconWithBadge(
    icon: ImageVector,
    label: String,
    badgeCount: Int
) {
    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge {
                    Text(if (badgeCount > 99) "99+" else badgeCount.toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = label)
    }
}
