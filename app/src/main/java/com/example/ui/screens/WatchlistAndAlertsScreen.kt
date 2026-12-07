package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.model.AppNotification
import com.example.model.MediaType
import com.example.model.NotificationCategory
import com.example.model.WatchlistItem
import com.example.ui.theme.LocalAppStrings
import com.example.ui.viewmodel.KuroStreamViewModel
import com.example.ui.viewmodel.UiState

@Composable
fun WatchlistAndAlertsScreen(
    viewModel: KuroStreamViewModel,
    onOpenAnime: (source: String, slug: String) -> Unit,
    onOpenManhwa: (manhwaId: String) -> Unit,
) {
    val strings = LocalAppStrings.current
    var selectedTab by remember { mutableIntStateOf(0) }
    val watchlistState by viewModel.watchlistState.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val unreadCount = remember(notifications) { notifications.count { !it.read } }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text(strings.watchlistTab) },
                modifier = Modifier.testTag("tab_watchlist"),
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(strings.alertsTab)
                        if (unreadCount > 0) {
                            Spacer(Modifier.width(6.dp))
                            Badge(containerColor = MaterialTheme.colorScheme.primary) {
                                Text("$unreadCount")
                            }
                        }
                    }
                },
                modifier = Modifier.testTag("tab_alerts"),
            )
        }

        if (selectedTab == 0) {
            WatchlistTabContent(
                watchlistState = watchlistState,
                onCheckReleases = { viewModel.checkWatchlistReleasesNow() },
                onToggleAlert = { viewModel.toggleWatchlistReleaseAlert(it) },
                onRemove = { viewModel.removeFromWatchlist(it.id) },
                onOpenItem = { item ->
                    if (item.parsedMediaType == MediaType.ANIME) {
                        onOpenAnime(item.source, item.mediaId)
                    } else {
                        onOpenManhwa(item.mediaId)
                    }
                },
            )
        } else {
            NotificationsTabContent(
                notifications = notifications,
                onMarkRead = { viewModel.markNotificationRead(it) },
                onDelete = { viewModel.deleteNotification(it) },
            )
        }
    }
}

@Composable
private fun WatchlistTabContent(
    watchlistState: UiState<List<WatchlistItem>>,
    onCheckReleases: () -> Unit,
    onToggleAlert: (WatchlistItem) -> Unit,
    onRemove: (WatchlistItem) -> Unit,
    onOpenItem: (WatchlistItem) -> Unit,
) {
    val strings = LocalAppStrings.current
    var filter by remember { mutableStateOf("ALL") }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "ALL" to strings.filterAll,
                        "ANIME" to strings.filterAnime,
                        "MANHWA" to strings.filterManhwa,
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = filter == key,
                            onClick = { filter = key },
                            label = { Text(label) },
                        )
                    }
                }
                Button(
                    onClick = onCheckReleases,
                    modifier = Modifier.testTag("check_releases_button"),
                ) {
                    Icon(Icons.Filled.Refresh, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.checkReleases)
                }
            }
        }

        when (watchlistState) {
            is UiState.Loading -> item {
                Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            is UiState.Error -> item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Text(
                        watchlistState.message,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }

            is UiState.Success -> {
                val filtered = watchlistState.data.filter {
                    when (filter) {
                        "ANIME" -> it.parsedMediaType == MediaType.ANIME
                        "MANHWA" -> it.parsedMediaType == MediaType.MANHWA
                        else -> true
                    }
                }
                if (filtered.isEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(strings.emptyWatchlistTitle, style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    strings.emptyWatchlistBody,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                } else {
                    items(filtered, key = { it.id }) { item ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenItem(item) }
                                .testTag("watchlist_item_${item.id}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AsyncImage(
                                    model = item.coverUrl,
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .width(64.dp)
                                        .height(88.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surface),
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        item.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "${item.parsedSource.label} · ${item.parsedStatus.displayLabel}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.secondary,
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = if (item.parsedMediaType == MediaType.ANIME) {
                                            "Ep ${item.progress} / ${item.totalCount}"
                                        } else {
                                            "Ch ${item.progress} / ${item.totalCount}"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (item.hasNewRelease) {
                                        Spacer(Modifier.height(4.dp))
                                        Surface(
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            shape = RoundedCornerShape(4.dp),
                                        ) {
                                            Text(
                                                text = "NEW RELEASE (${item.latestKnownCount})",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }

                                IconButton(onClick = { onToggleAlert(item) }) {
                                    Icon(
                                        imageVector = if (item.notifyNewReleases) {
                                            Icons.Filled.NotificationsActive
                                        } else {
                                            Icons.Filled.NotificationsOff
                                        },
                                        contentDescription = "Toggle release alerts",
                                        tint = if (item.notifyNewReleases) {
                                            MaterialTheme.colorScheme.tertiary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                                IconButton(onClick = { onRemove(item) }) {
                                    Icon(
                                        Icons.Filled.DeleteOutline,
                                        contentDescription = "Remove from watchlist",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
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
private fun NotificationsTabContent(
    notifications: List<AppNotification>,
    onMarkRead: (String) -> Unit,
    onDelete: (String) -> Unit,
) {
    val strings = LocalAppStrings.current
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (notifications.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = strings.emptyAlertsBody,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(20.dp),
                    )
                }
            }
        } else {
            items(notifications, key = { it.id }) { notif ->
                val icon = when (notif.parsedType) {
                    NotificationCategory.NEW_EPISODE -> Icons.Filled.NewReleases
                    NotificationCategory.ACCOUNT_ACTIVITY -> Icons.Filled.Security
                    NotificationCategory.OFFLINE_STATUS -> Icons.Filled.CloudOff
                }
                val accent = when (notif.parsedType) {
                    NotificationCategory.NEW_EPISODE -> MaterialTheme.colorScheme.primary
                    NotificationCategory.ACCOUNT_ACTIVITY -> MaterialTheme.colorScheme.secondary
                    NotificationCategory.OFFLINE_STATUS -> MaterialTheme.colorScheme.tertiary
                }
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (notif.read) {
                            MaterialTheme.colorScheme.surface
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("notification_card_${notif.id}"),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    notif.parsedType.label.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    notif.deviceName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(notif.title, style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                notif.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (!notif.read) {
                            IconButton(onClick = { onMarkRead(notif.id) }) {
                                Icon(Icons.Filled.DoneAll, contentDescription = "Mark read", tint = MaterialTheme.colorScheme.secondary)
                            }
                        }
                        IconButton(onClick = { onDelete(notif.id) }) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete alert")
                        }
                    }
                }
            }
        }
    }
}
