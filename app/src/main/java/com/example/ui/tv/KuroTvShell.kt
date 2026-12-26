package com.example.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Security
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.tv.material3.DrawerValue
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.NavigationDrawer
import androidx.tv.material3.NavigationDrawerItem
import androidx.tv.material3.Text
import androidx.tv.material3.rememberDrawerState
import com.example.navigation.AnimeDetailRoute
import com.example.navigation.AnimeFeedRoute
import com.example.navigation.AnimePlayerRoute
import com.example.navigation.ManhwaDetailRoute
import com.example.navigation.ManhwaFeedRoute
import com.example.navigation.ManhwaReaderRoute
import com.example.navigation.OfflineRoute
import com.example.navigation.SecurityRoute
import com.example.navigation.WatchlistRoute
import com.example.model.AnimeSource
import com.example.ui.screens.BiometricLockScreen
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricCrimson
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.InkWhite
import com.example.ui.theme.KuroStreamTheme
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.ObsidianBg
import com.example.ui.viewmodel.KuroStreamViewModel
import kotlinx.coroutines.delay

private data class TvNavItem(
    val label: String,
    val route: Any,
    val icon: ImageVector,
    val tag: String,
)

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun KuroTvShell(
    viewModel: KuroStreamViewModel,
    onSignOut: () -> Unit,
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val biometricUnlocked by viewModel.biometricUnlocked.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val snackbarMsg by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    if (prefs.biometricLockEnabled && !biometricUnlocked) {
        KuroStreamTheme {
            BiometricLockScreen(
                onUnlocked = { viewModel.markBiometricUnlocked() },
                onSignOut = onSignOut,
            )
        }
        return
    }

    val strings = LocalAppStrings.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val unreadAlerts = notifications.count { !it.read }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    val navItems = listOf(
        TvNavItem(strings.tabAnime, AnimeFeedRoute, Icons.Filled.PlayCircle, "tv_nav_anime"),
        TvNavItem(strings.tabManhwa, ManhwaFeedRoute, Icons.Filled.AutoStories, "tv_nav_manhwa"),
        TvNavItem(strings.tabWatchlist, WatchlistRoute, Icons.Filled.Bookmarks, "tv_nav_watchlist"),
        TvNavItem(strings.tabOffline, OfflineRoute, Icons.Filled.CloudOff, "tv_nav_offline"),
        TvNavItem(strings.tabSecurity, SecurityRoute, Icons.Filled.Security, "tv_nav_settings"),
    )

    val showDrawer = currentDestination?.let { dest ->
        dest.hasRoute<AnimeFeedRoute>() ||
            dest.hasRoute<ManhwaFeedRoute>() ||
            dest.hasRoute<WatchlistRoute>() ||
            dest.hasRoute<OfflineRoute>() ||
            dest.hasRoute<SecurityRoute>()
    } ?: true

    fun navigateTop(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(snackbarMsg) {
        if (snackbarMsg != null) {
            delay(3500L)
            viewModel.clearSnackbar()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
    ) {
        val navHostContent: @Composable () -> Unit = {
            NavHost(
                navController = navController,
                startDestination = AnimeFeedRoute,
                modifier = Modifier.fillMaxSize(),
            ) {
                composable<AnimeFeedRoute> {
                    TvAnimeCatalogScreen(
                        viewModel = viewModel,
                        onOpenAnime = { src, slug -> navController.navigate(AnimeDetailRoute(src, slug)) },
                    )
                }
                composable<ManhwaFeedRoute> {
                    TvManhwaCatalogScreen(
                        viewModel = viewModel,
                        onOpenManhwa = { id -> navController.navigate(ManhwaDetailRoute(id)) },
                    )
                }
                composable<WatchlistRoute> {
                    TvWatchlistScreen(
                        viewModel = viewModel,
                        onOpenAnime = { src, slug -> navController.navigate(AnimeDetailRoute(src, slug)) },
                        onOpenManhwa = { id -> navController.navigate(ManhwaDetailRoute(id)) },
                    )
                }
                composable<OfflineRoute> {
                    TvOfflineVaultScreen(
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
                    TvSettingsScreen(viewModel = viewModel, onSignedOut = onSignOut)
                }
                composable<AnimeDetailRoute> { entry ->
                    val route = entry.toRoute<AnimeDetailRoute>()
                    TvAnimeDetailScreen(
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
                    TvManhwaDetailScreen(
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
                    TvAnimePlayerScreen(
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
                    TvManhwaReaderScreen(
                        manhwaTitle = route.manhwaTitle,
                        chapterId = route.chapterId,
                        chapterNumber = route.chapterNumber,
                        viewModel = viewModel,
                        onBack = { navController.popBackStack() },
                    )
                }
            }
        }

        if (showDrawer) {
            NavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .background(MidnightSurface)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                        ) {
                            Icon(
                                Icons.Filled.PlayCircle,
                                contentDescription = null,
                                tint = ElectricCrimson,
                                modifier = Modifier.size(26.dp),
                            )
                            if (drawerState.currentValue == DrawerValue.Open) {
                                Spacer(Modifier.width(10.dp))
                                Text("KuroStream TV", style = MaterialTheme.typography.titleMedium, color = InkWhite)
                            }
                        }

                        navItems.forEach { item ->
                            val selected = currentDestination?.hasRoute(item.route::class) == true
                            NavigationDrawerItem(
                                selected = selected,
                                onClick = { navigateTop(item.route) },
                                leadingContent = {
                                    Icon(item.icon, contentDescription = item.label)
                                },
                                trailingContent = {
                                    if (item.route == WatchlistRoute && unreadAlerts > 0) {
                                        Text("$unreadAlerts", color = CyberCyan)
                                    }
                                },
                                modifier = Modifier.testTag(item.tag),
                            ) {
                                Text(item.label)
                            }
                        }
                    }
                },
                content = navHostContent,
            )
        } else {
            navHostContent()
        }

        snackbarMsg?.let { msg ->
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(28.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ElevatedSlate)
                    .padding(horizontal = 18.dp, vertical = 12.dp),
            ) {
                Text(msg, style = MaterialTheme.typography.bodyMedium, color = InkWhite)
            }
        }
    }
}
