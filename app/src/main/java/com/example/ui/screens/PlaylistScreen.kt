package com.example.ui.screens

import android.net.Uri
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.VideoEntity
import com.example.ui.theme.KickGreen
import com.example.ui.theme.KickSurface
import com.example.ui.theme.KickSurfaceVariant
import com.example.ui.theme.LiveRed
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.util.FormatUtils

import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Audiotrack

@Composable
fun PlaylistScreen(
    videos: List<VideoEntity>,
    onAddVideoUri: (Uri) -> Unit,
    onAddAudioUri: (Uri) -> Unit = {},
    onAddStarterSamples: () -> Unit,
    onToggleVideoEnabled: (VideoEntity) -> Unit,
    onDeleteVideo: (Long) -> Unit,
    onMoveUp: (VideoEntity) -> Unit,
    onMoveDown: (VideoEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let { onAddVideoUri(it) }
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let { onAddAudioUri(it) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Broadcast Media Playlist",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                val enabledCount = videos.count { it.isEnabled }
                Text(
                    text = "$enabledCount of ${videos.size} tracks active in 24/7 loop",
                    fontSize = 13.sp,
                    color = TextSecondary
                )
            }

            Surface(
                color = KickSurfaceVariant,
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayCircle,
                        contentDescription = "Looping",
                        tint = KickGreen,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("24/7 Loop", fontSize = 12.sp, color = TextPrimary, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Action Buttons Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { videoPickerLauncher.launch("video/*") },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("add_video_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = KickGreen,
                    contentColor = Color.White
                )
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Import Video",
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Video", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            Button(
                onClick = { audioPickerLauncher.launch("audio/*") },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("add_audio_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = NeonPurple,
                    contentColor = Color.White
                )
            ) {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = "Import Audio",
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Audio", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
                onClick = onAddStarterSamples,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("add_starter_samples_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = "Starter Loops",
                    modifier = Modifier.size(16.dp),
                    tint = NeonCyan
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Samples", fontSize = 12.sp, color = NeonCyan)
            }
        }

        // Video Playlist Cards
        if (videos.isEmpty()) {
            EmptyPlaylistView(
                onImportVideo = { videoPickerLauncher.launch("video/*") },
                onAddSamples = onAddStarterSamples
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(
                    items = videos,
                    key = { _, video -> video.id }
                ) { index, video ->
                    VideoItemCard(
                        index = index,
                        totalCount = videos.size,
                        video = video,
                        onToggleEnabled = { onToggleVideoEnabled(video) },
                        onDelete = { onDeleteVideo(video.id) },
                        onMoveUp = { onMoveUp(video) },
                        onMoveDown = { onMoveDown(video) }
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoItemCard(
    index: Int,
    totalCount: Int,
    video: VideoEntity,
    onToggleEnabled: () -> Unit,
    onDelete: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("video_item_card_${video.id}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (video.isEnabled) KickSurface else KickSurfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Index Badge & Icon
            Surface(
                color = if (video.isEnabled) {
                    if (video.mediaType == "AUDIO") NeonPurple.copy(alpha = 0.15f) else KickGreen.copy(alpha = 0.15f)
                } else KickSurfaceVariant,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (video.mediaType == "AUDIO") Icons.Default.MusicNote else Icons.Default.Movie,
                        contentDescription = video.mediaType,
                        tint = if (video.isEnabled) {
                            if (video.mediaType == "AUDIO") NeonPurple else KickGreen
                        } else TextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Video / Audio Details
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "${index + 1}. ${video.title}",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (video.isEnabled) TextPrimary else TextMuted,
                        maxLines = 1
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = FormatUtils.formatDurationMs(video.durationMs),
                        fontSize = 12.sp,
                        color = TextSecondary
                    )

                    Surface(
                        color = if (video.mediaType == "AUDIO") NeonPurple.copy(alpha = 0.2f) else KickSurfaceVariant,
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = if (video.mediaType == "AUDIO") "AUDIO" else video.resolution,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (video.mediaType == "AUDIO") NeonPurple else NeonCyan,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }

                    if (video.isDemoSample) {
                        Surface(
                            color = NeonCyan.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = "STARTER",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = NeonCyan,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            // Controls Column
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                // Re-order Buttons
                Column {
                    IconButton(
                        onClick = onMoveUp,
                        enabled = index > 0,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowUpward,
                            contentDescription = "Move Up",
                            tint = if (index > 0) TextPrimary else TextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(
                        onClick = onMoveDown,
                        enabled = index < totalCount - 1,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowDownward,
                            contentDescription = "Move Down",
                            tint = if (index < totalCount - 1) TextPrimary else TextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                // Enable/Disable Toggle
                Switch(
                    checked = video.isEnabled,
                    onCheckedChange = { onToggleEnabled() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = KickGreen,
                        uncheckedThumbColor = TextMuted,
                        uncheckedTrackColor = KickSurfaceVariant
                    )
                )

                // Delete Button
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete Video",
                        tint = LiveRed.copy(alpha = 0.8f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyPlaylistView(
    onImportVideo: () -> Unit,
    onAddSamples: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = KickSurface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.VideoLibrary,
                contentDescription = "Empty Playlist",
                tint = TextMuted,
                modifier = Modifier.size(56.dp)
            )

            Text(
                text = "Playlist is Empty",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )

            Text(
                text = "Add MP4 videos from your phone storage or tap below to insert starter sample loops for 24/7 stream testing.",
                fontSize = 13.sp,
                color = TextSecondary,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = onAddSamples,
                colors = ButtonDefaults.buttonColors(
                    containerColor = KickGreen,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = "Add Samples"
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Add Starter Sample Loops", fontWeight = FontWeight.Bold)
            }
        }
    }
}
