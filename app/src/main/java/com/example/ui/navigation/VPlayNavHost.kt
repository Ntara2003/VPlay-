package com.example.ui.navigation

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.VideoLibrary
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
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.R
import com.example.data.model.UiState
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.ProfileSettingsScreen
import com.example.ui.screens.UploadScreen
import com.example.ui.viewmodel.VPlayViewModel
import kotlinx.serialization.Serializable

@Serializable
data object DashboardRoute

@Serializable
data object LibraryRoute

@Serializable
data object HistoryRoute

@Serializable
data object UploadRoute

@Serializable
data object ProfileRoute

@Serializable
data class PlayerRoute(
    val videoId: String,
    val startFromBeginning: Boolean = false
)

private data class TopLevelDestination(
    val route: Any,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val TOP_DESTINATIONS = listOf(
    TopLevelDestination(
        route = DashboardRoute,
        label = "Dashboard",
        selectedIcon = Icons.Rounded.Dashboard,
        unselectedIcon = Icons.Outlined.Dashboard,
        testTag = "nav_dashboard"
    ),
    TopLevelDestination(
        route = LibraryRoute,
        label = "My Videos",
        selectedIcon = Icons.Rounded.VideoLibrary,
        unselectedIcon = Icons.Outlined.VideoLibrary,
        testTag = "nav_library"
    ),
    TopLevelDestination(
        route = HistoryRoute,
        label = "Watched",
        selectedIcon = Icons.Rounded.History,
        unselectedIcon = Icons.Outlined.History,
        testTag = "nav_history"
    ),
    TopLevelDestination(
        route = UploadRoute,
        label = "Upload",
        selectedIcon = Icons.Rounded.CloudUpload,
        unselectedIcon = Icons.Outlined.CloudUpload,
        testTag = "nav_upload"
    ),
    TopLevelDestination(
        route = ProfileRoute,
        label = "Profile",
        selectedIcon = Icons.Rounded.Person,
        unselectedIcon = Icons.Outlined.Person,
        testTag = "nav_profile"
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VPlayAppShell(
    viewModel: VPlayViewModel,
    userEmail: String,
    isInPipMode: Boolean,
    onSignOut: () -> Unit
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination

    val isPlayerRoute = currentDest?.hasRoute<PlayerRoute>() == true

    val profile by viewModel.profileState.collectAsStateWithLifecycle()
    val videosState by viewModel.videosState.collectAsStateWithLifecycle()
    val filteredVideosState by viewModel.filteredVideosState.collectAsStateWithLifecycle()
    val historyState by viewModel.historyState.collectAsStateWithLifecycle()
    val stats by viewModel.dashboardStats.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val sortOption by viewModel.sortOption.collectAsStateWithLifecycle()
    val formatFilter by viewModel.formatFilter.collectAsStateWithLifecycle()
    val isGridView by viewModel.isGridView.collectAsStateWithLifecycle()
    val uploadState by viewModel.uploadState.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.toastEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    fun navigateTopLevel(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val currentTopTitle = when {
        currentDest?.hasRoute<LibraryRoute>() == true -> "My Videos"
        currentDest?.hasRoute<HistoryRoute>() == true -> "Recently Watched"
        currentDest?.hasRoute<UploadRoute>() == true -> "Upload Video"
        currentDest?.hasRoute<ProfileRoute>() == true -> "Profile & Settings"
        else -> "VPlay"
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                if (!isPlayerRoute && !isInPipMode) {
                    TopAppBar(
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Image(
                                    painter = painterResource(id = R.drawable.vplay_icon_fg),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = currentTopTitle,
                                    style = MaterialTheme.typography.titleLarge
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background,
                            titleContentColor = MaterialTheme.colorScheme.onBackground
                        )
                    )
                }
            },
            bottomBar = {
                if (!isPlayerRoute && !isInPipMode && !useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        windowInsets = WindowInsets(0, 0, 0, 0)
                    ) {
                        TOP_DESTINATIONS.forEach { dest ->
                            val selected = currentDest?.hasRoute(dest.route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label, maxLines = 1) },
                                modifier = Modifier.testTag(dest.testTag)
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
                if (!isPlayerRoute && !isInPipMode && useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        TOP_DESTINATIONS.forEach { dest ->
                            val selected = currentDest?.hasRoute(dest.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = DashboardRoute,
                    modifier = Modifier.weight(1f)
                ) {
                    composable<DashboardRoute> {
                        DashboardScreen(
                            profile = profile,
                            stats = stats,
                            videosState = videosState,
                            historyState = historyState,
                            storageProvider = viewModel.storageProvider,
                            onNavigateUpload = { navigateTopLevel(UploadRoute) },
                            onNavigateLibrary = { navigateTopLevel(LibraryRoute) },
                            onNavigateHistory = { navigateTopLevel(HistoryRoute) },
                            onPlayVideo = { videoId ->
                                navController.navigate(PlayerRoute(videoId = videoId))
                            },
                            onEditVideo = viewModel::updateVideoMetadata,
                            onDeleteVideo = { video -> viewModel.deleteVideo(video) }
                        )
                    }

                    composable<LibraryRoute> {
                        LibraryScreen(
                            videosState = filteredVideosState,
                            historyState = historyState,
                            searchQuery = searchQuery,
                            sortOption = sortOption,
                            formatFilter = formatFilter,
                            isGridView = isGridView,
                            storageProvider = viewModel.storageProvider,
                            onSearchChange = viewModel::updateSearchQuery,
                            onSortChange = viewModel::updateSortOption,
                            onFormatFilterChange = viewModel::updateFormatFilter,
                            onToggleLayout = viewModel::toggleViewLayout,
                            onNavigateUpload = { navigateTopLevel(UploadRoute) },
                            onPlayVideo = { videoId ->
                                navController.navigate(PlayerRoute(videoId = videoId))
                            },
                            onEditVideo = viewModel::updateVideoMetadata,
                            onDeleteVideo = { video -> viewModel.deleteVideo(video) }
                        )
                    }

                    composable<HistoryRoute> {
                        HistoryScreen(
                            historyState = historyState,
                            videosState = videosState,
                            storageProvider = viewModel.storageProvider,
                            onPlayVideo = { videoId, fromStart ->
                                navController.navigate(
                                    PlayerRoute(videoId = videoId, startFromBeginning = fromStart)
                                )
                            },
                            onRemoveHistory = viewModel::removeWatchHistoryEntry,
                            onNavigateLibrary = { navigateTopLevel(LibraryRoute) }
                        )
                    }

                    composable<UploadRoute> {
                        UploadScreen(
                            uploadState = uploadState,
                            maxUploadBytes = viewModel.storageProvider.maxUploadBytes,
                            onPickUri = viewModel::inspectPickedVideo,
                            onClearSelection = viewModel::clearUploadSelection,
                            onUpload = { uri, title, desc ->
                                viewModel.uploadSelectedVideo(uri, title, desc) { uploadedId ->
                                    navController.navigate(PlayerRoute(videoId = uploadedId))
                                }
                            },
                            conversionInfoProvider = viewModel::conversionInfoFor
                        )
                    }

                    composable<ProfileRoute> {
                        ProfileSettingsScreen(
                            profile = profile,
                            userEmail = userEmail,
                            userUid = viewModel.currentUserId,
                            stats = stats,
                            preferences = preferences,
                            storageProvider = viewModel.storageProvider,
                            onUpdateDisplayName = viewModel::updateDisplayName,
                            onThemeChange = viewModel::setThemeMode,
                            onDefaultSpeedChange = viewModel::setDefaultPlaybackSpeed,
                            onAutoResumeChange = viewModel::setAutoResume,
                            onSignOut = onSignOut
                        )
                    }

                    composable<PlayerRoute> { entry ->
                        val route = entry.toRoute<PlayerRoute>()
                        val videos = (videosState as? UiState.Success)?.data ?: emptyList()
                        val video = videos.firstOrNull { it.id == route.videoId }
                        val history = (historyState as? UiState.Success)?.data
                            ?.firstOrNull { it.videoId == route.videoId }

                        PlayerScreen(
                            video = video,
                            historyEntry = history,
                            defaultPlaybackSpeed = preferences.defaultPlaybackSpeed,
                            autoResumeEnabled = preferences.autoResumeEnabled,
                            startFromBeginning = route.startFromBeginning,
                            isInPipMode = isInPipMode,
                            storageProvider = viewModel.storageProvider,
                            conversionInfoProvider = viewModel::conversionInfoFor,
                            onSaveProgress = viewModel::recordPlaybackProgress,
                            onEditVideo = viewModel::updateVideoMetadata,
                            onDeleteVideo = { target ->
                                viewModel.deleteVideo(target) {
                                    navController.popBackStack()
                                }
                            },
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
