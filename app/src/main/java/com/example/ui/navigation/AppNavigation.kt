package com.example.ui.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.LogsScreen
import com.example.ui.screens.PlaylistScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.KickGreen
import com.example.ui.theme.KickSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.viewmodel.StreamViewModel

sealed class Screen(val route: String, val title: String, val icon: ImageVector) {
    object Studio : Screen("studio", "Studio", Icons.Default.CellTower)
    object Playlist : Screen("playlist", "Playlist", Icons.Default.VideoLibrary)
    object Settings : Screen("settings", "Settings", Icons.Default.Settings)
    object Logs : Screen("logs", "Logs", Icons.Default.Terminal)
}

@Composable
fun AppNavigation(
    viewModel: StreamViewModel,
    onToggleThemeMode: (String) -> Unit = {},
    navController: NavHostController = rememberNavController()
) {
    val items = listOf(
        Screen.Studio,
        Screen.Playlist,
        Screen.Settings,
        Screen.Logs
    )

    val liveStats by viewModel.liveStats.collectAsStateWithLifecycle()
    val videos by viewModel.videos.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val logs by viewModel.logs.collectAsStateWithLifecycle()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            NavigationBar(
                containerColor = KickSurface,
                modifier = Modifier.testTag("app_bottom_navigation")
            ) {
                val navBackStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = navBackStackEntry?.destination?.route

                items.forEach { screen ->
                    val isSelected = currentRoute == screen.route
                    NavigationBarItem(
                        icon = {
                            Icon(
                                imageVector = screen.icon,
                                contentDescription = screen.title
                            )
                        },
                        label = { Text(screen.title, fontSize = 11.sp) },
                        selected = isSelected,
                        onClick = {
                            if (currentRoute != screen.route) {
                                navController.navigate(screen.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = KickGreen,
                            selectedTextColor = KickGreen,
                            indicatorColor = KickGreen.copy(alpha = 0.15f),
                            unselectedIconColor = TextMuted,
                            unselectedTextColor = TextMuted
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Studio.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Screen.Studio.route) {
                DashboardScreen(
                    liveStats = liveStats,
                    currentSettings = settings,
                    playlist = videos,
                    onStartStream = { viewModel.startStream() },
                    onStopStream = { viewModel.stopStream() },
                    onSkipVideo = { viewModel.skipVideo() },
                    onJumpToTrack = { index -> viewModel.jumpToTrackIndex(index) },
                    onNavigateToPlaylist = { navController.navigate(Screen.Playlist.route) },
                    onNavigateToSettings = { navController.navigate(Screen.Settings.route) },
                    onToggleThemeMode = onToggleThemeMode
                )
            }

            composable(Screen.Playlist.route) {
                PlaylistScreen(
                    videos = videos,
                    onAddVideoUri = { uri -> viewModel.addVideoFromUri(uri) },
                    onAddAudioUri = { uri -> viewModel.addAudioFromUri(uri) },
                    onAddStarterSamples = { viewModel.addStarterSampleLoops() },
                    onToggleVideoEnabled = { video -> viewModel.toggleVideoEnabled(video) },
                    onDeleteVideo = { videoId -> viewModel.deleteVideo(videoId) },
                    onMoveUp = { video -> viewModel.moveVideoUp(video) },
                    onMoveDown = { video -> viewModel.moveVideoDown(video) }
                )
            }

            composable(Screen.Settings.route) {
                SettingsScreen(
                    currentSettings = settings,
                    onSaveSettings = { newSettings -> viewModel.saveSettings(newSettings) },
                    onThemeModeChanged = onToggleThemeMode
                )
            }

            composable(Screen.Logs.route) {
                LogsScreen(
                    logs = logs,
                    onClearLogs = { viewModel.clearLogs() }
                )
            }
        }
    }
}
