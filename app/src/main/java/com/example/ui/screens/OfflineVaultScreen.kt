package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.theme.LocalAppStrings
import com.example.ui.viewmodel.KuroStreamViewModel

@Composable
fun OfflineVaultScreen(
    viewModel: KuroStreamViewModel,
    onPlayOfflineEpisode: (animeId: String, title: String, source: String, episodeNum: Int, coverUrl: String) -> Unit,
    onReadOfflineChapter: (
        manhwaId: String,
        manhwaTitle: String,
        chapterId: String,
        chapterNumber: String,
        chapterTitle: String,
        coverUrl: String,
    ) -> Unit,
) {
    val strings = LocalAppStrings.current
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val netStatus by viewModel.networkStatus.collectAsStateWithLifecycle()
    val episodes by viewModel.downloadedEpisodes.collectAsStateWithLifecycle()
    val chapters by viewModel.downloadedChapters.collectAsStateWithLifecycle()

    val totalMb = remember(episodes, chapters) {
        val bytes = episodes.sumOf { it.fileSizeBytes } + chapters.sumOf { it.totalSizeBytes }
        bytes / (1024.0 * 1024.0)
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (prefs.offlineModeEnabled) Icons.Filled.CloudOff else Icons.Filled.Wifi,
                            contentDescription = null,
                            tint = if (prefs.offlineModeEnabled) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary,
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.offlineViewingMode, style = MaterialTheme.typography.titleMedium)
                            Text(
                                strings.offlineViewingDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = prefs.offlineModeEnabled,
                            onCheckedChange = { viewModel.toggleOfflineMode(it) },
                            modifier = Modifier.testTag("offline_mode_switch"),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Storage, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Vault: %.1f MB · ${episodes.size} Ep, ${chapters.size} Ch".format(totalMb),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                        Text(
                            text = netStatus.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (netStatus.isConnected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }

        if (episodes.isEmpty() && chapters.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_empty_downloads),
                            contentDescription = "Empty offline vault",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .clip(RoundedCornerShape(14.dp)),
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(strings.noOfflineMediaTitle, style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            strings.noOfflineMediaBody,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        if (episodes.isNotEmpty()) {
            item { Text(strings.downloadedEpisodes, style = MaterialTheme.typography.titleLarge) }
            items(episodes, key = { it.id }) { ep ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = ep.status == "COMPLETED") {
                            onPlayOfflineEpisode(ep.animeId, ep.animeTitle, ep.source, ep.episodeNumber, ep.coverUrl)
                        }
                        .testTag("offline_episode_${ep.id}"),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(
                            model = ep.coverUrl,
                            contentDescription = ep.animeTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(58.dp)
                                .height(80.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surface),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ep.animeTitle, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "Episode ${ep.episodeNumber} · Sub: ${ep.subtitleLang} · %.1f MB".format(ep.fileSizeBytes / (1024.0 * 1024.0)),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                            if (ep.status == "DOWNLOADING") {
                                Spacer(Modifier.height(6.dp))
                                LinearProgressIndicator(progress = { ep.progressPercent / 100f }, modifier = Modifier.fillMaxWidth())
                            }
                        }
                        if (ep.status == "COMPLETED") {
                            Icon(Icons.Filled.PlayCircle, contentDescription = "Play offline", tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = { viewModel.deleteDownloadedEpisode(ep) }) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete downloaded episode")
                        }
                    }
                }
            }
        }

        if (chapters.isNotEmpty()) {
            item { Text(strings.downloadedChapters, style = MaterialTheme.typography.titleLarge) }
            items(chapters, key = { it.id }) { ch ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = ch.status == "COMPLETED") {
                            onReadOfflineChapter(ch.manhwaId, ch.manhwaTitle, ch.id, ch.chapterNumber, ch.chapterTitle, ch.coverUrl)
                        }
                        .testTag("offline_chapter_${ch.id}"),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(
                            model = ch.coverUrl,
                            contentDescription = ch.manhwaTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(58.dp)
                                .height(80.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surface),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ch.manhwaTitle, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "Ch. ${ch.chapterNumber} · ${ch.pageCount} pages · %.1f MB".format(ch.totalSizeBytes / (1024.0 * 1024.0)),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                            if (ch.status == "DOWNLOADING") {
                                Spacer(Modifier.height(6.dp))
                                LinearProgressIndicator(progress = { ch.progressPercent / 100f }, modifier = Modifier.fillMaxWidth())
                            }
                        }
                        if (ch.status == "COMPLETED") {
                            Icon(Icons.Filled.AutoStories, contentDescription = "Read offline", tint = MaterialTheme.colorScheme.secondary)
                        }
                        IconButton(onClick = { viewModel.deleteDownloadedChapter(ch) }) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete downloaded chapter")
                        }
                    }
                }
            }
        }
    }
}
