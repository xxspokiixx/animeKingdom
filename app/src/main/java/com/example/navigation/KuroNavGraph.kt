package com.example.navigation

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.ui.player.AnimePlayerScreen
import com.example.ui.reader.ManhwaReaderScreen
import com.example.ui.screens.AnimeDetailScreen
import com.example.ui.screens.BiometricLockScreen
import com.example.ui.screens.DiscoverAnimeScreen
import com.example.ui.screens.DiscoverManhwaScreen
import com.example.ui.screens.ManhwaDetailScreen
import com.example.ui.screens.OfflineVaultScreen
import com.example.ui.screens.SecuritySettingsScreen
import com.example.ui.screens.WatchlistAndAlertsScreen
import com.example.model.AnimeSource
import com.example.ui.theme.LocalAppStrings
import com.example.ui.viewmodel.KuroStreamViewModel
import kotlinx.serialization.Serializable

@Serializable data object AnimeFeedRoute
@Serializable data object ManhwaFeedRoute
@Serializable data object WatchlistRoute
@Serializable data object OfflineRoute
@Serializable data object SecurityRoute

@Serializable data class AnimeDetailRoute(val source: String, val slug: String)
@Serializable data class ManhwaDetailRoute(val manhwaId: String)
@Serializable data class AnimePlayerRoute(
    val animeId: String,
    val title: String,
    val source: String,
    val episodeNumber: Int,
    val coverUrl: String,
)
@Serializable data class ManhwaReaderRoute(
    val manhwaId: String,
    val manhwaTitle: String,
    val chapterId: String,
    val chapterNumber: String,
    val chapterTitle: String,
    val coverUrl: String,
)

private data class TopTab(
    val label: String,
    val route: Any,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String,
)

@Composable
fun KuroMainShell(
    viewModel: KuroStreamViewModel,
    onSignOut: () -> Unit,
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val biometricUnlocked by viewModel.biometricUnlocked.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val snackbarMsg by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    if (prefs.biometricLockEnabled && !biometricUnlocked) {
        BiometricLockScreen(
            onUnlocked = { viewModel.markBiometricUnlocked() },
            onSignOut = onSignOut,
        )
        return
    }

    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val unreadAlerts = remember(notifications) { notifications.count { !it.read } }

    LaunchedEffect(snackbarMsg) {
        snackbarMsg?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearSnackbar()
        }
    }

    val strings = LocalAppStrings.current
    val tabs = remember(strings) {
        listOf(
            TopTab(strings.tabAnime, AnimeFeedRoute, Icons.Filled.PlayCircle, Icons.Outlined.PlayCircle, "nav_anime"),
            TopTab(strings.tabManhwa, ManhwaFeedRoute, Icons.Filled.AutoStories, Icons.Outlined.AutoStories, "nav_manhwa"),
            TopTab(strings.tabWatchlist, WatchlistRoute, Icons.Filled.Bookmarks, Icons.Outlined.Bookmarks, "nav_watchlist"),
            TopTab(strings.tabOffline, OfflineRoute, Icons.Filled.CloudOff, Icons.Outlined.CloudOff, "nav_offline"),
            TopTab(strings.tabSecurity, SecurityRoute, Icons.Filled.Security, Icons.Outlined.Security, "nav_security"),
        )
    }

    val showBottomOrRail = currentDestination?.let { dest ->
        dest.hasRoute<AnimeFeedRoute>() ||
            dest.hasRoute<ManhwaFeedRoute>() ||
            dest.hasRoute<WatchlistRoute>() ||
            dest.hasRoute<OfflineRoute>() ||
            dest.hasRoute<SecurityRoute>()
    } ?: true

    fun navigateTab(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showBottomOrRail && !useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentDestination?.hasRoute(tab.route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                icon = {
                                    if (tab.route == WatchlistRoute && unreadAlerts > 0) {
                                        BadgedBox(badge = { Badge { Text("$unreadAlerts") } }) {
                                            Icon(
                                                if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label,
                                            )
                                        }
                                    } else {
                                        Icon(
                                            if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label,
                                        )
                                    }
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag(tab.tag),
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (showBottomOrRail && useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentDestination?.hasRoute(tab.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                icon = {
                                    if (tab.route == WatchlistRoute && unreadAlerts > 0) {
                                        BadgedBox(badge = { Badge { Text("$unreadAlerts") } }) {
                                            Icon(
                                                if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label,
                                            )
                                        }
                                    } else {
                                        Icon(
                                            if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label,
                                        )
                                    }
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.tag),
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = AnimeFeedRoute,
                    modifier = Modifier.weight(1f),
                ) {
                    composable<AnimeFeedRoute> {
                        DiscoverAnimeScreen(
                            viewModel = viewModel,
                            onOpenAnime = { src, slug ->
                                navController.navigate(AnimeDetailRoute(src, slug))
                            },
                        )
                    }
                    composable<ManhwaFeedRoute> {
                        DiscoverManhwaScreen(
                            viewModel = viewModel,
                            onOpenManhwa = { id ->
                                navController.navigate(ManhwaDetailRoute(id))
                            },
                        )
                    }
                    composable<WatchlistRoute> {
                        WatchlistAndAlertsScreen(
                            viewModel = viewModel,
                            onOpenAnime = { src, slug ->
                                navController.navigate(AnimeDetailRoute(src, slug))
                            },
                            onOpenManhwa = { id ->
                                navController.navigate(ManhwaDetailRoute(id))
                            },
                        )
                    }
                    composable<OfflineRoute> {
                        OfflineVaultScreen(
                            viewModel = viewModel,
                            onPlayOfflineEpisode = { animeId, title, source, epNum, coverUrl ->
                                navController.navigate(AnimePlayerRoute(animeId, title, source, epNum, coverUrl))
                            },
                            onReadOfflineChapter = { mId, mTitle, cId, cNum, cTitle, coverUrl ->
                                navController.navigate(ManhwaReaderRoute(mId, mTitle, cId, cNum, cTitle, coverUrl))
                            },
                        )
                    }
                    composable<SecurityRoute> {
                        SecuritySettingsScreen(
                            viewModel = viewModel,
                            onSignedOut = onSignOut,
                        )
                    }
                    composable<AnimeDetailRoute> { entry ->
                        val route = entry.toRoute<AnimeDetailRoute>()
                        AnimeDetailScreen(
                            sourceName = route.source,
                            slug = route.slug,
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onPlayEpisode = { animeId, title, source, epNum, coverUrl ->
                                navController.navigate(AnimePlayerRoute(animeId, title, source, epNum, coverUrl))
                            },
                            onTagSelected = { tag ->
                                viewModel.filterAnimeByTag(AnimeSource.fromRaw(route.source), tag)
                                navController.popBackStack()
                            },
                        )
                    }
                    composable<ManhwaDetailRoute> { entry ->
                        val route = entry.toRoute<ManhwaDetailRoute>()
                        ManhwaDetailScreen(
                            manhwaId = route.manhwaId,
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onReadChapter = { mId, mTitle, cId, cNum, cTitle, coverUrl ->
                                navController.navigate(ManhwaReaderRoute(mId, mTitle, cId, cNum, cTitle, coverUrl))
                            },
                        )
                    }
                    composable<AnimePlayerRoute> { entry ->
                        val route = entry.toRoute<AnimePlayerRoute>()
                        AnimePlayerScreen(
                            animeId = route.animeId,
                            animeTitle = route.title,
                            sourceName = route.source,
                            episodeNumber = route.episodeNumber,
                            coverUrl = route.coverUrl,
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onPlayNextEpisode = { nextEpisode ->
                                navController.navigate(route.copy(episodeNumber = nextEpisode)) {
                                    popUpTo(route) { inclusive = true }
                                }
                            },
                        )
                    }
                    composable<ManhwaReaderRoute> { entry ->
                        val route = entry.toRoute<ManhwaReaderRoute>()
                        ManhwaReaderScreen(
                            manhwaId = route.manhwaId,
                            manhwaTitle = route.manhwaTitle,
                            chapterId = route.chapterId,
                            chapterNumber = route.chapterNumber,
                            chapterTitle = route.chapterTitle,
                            coverUrl = route.coverUrl,
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                        )
                    }
                }
            }
        }
    }
}
