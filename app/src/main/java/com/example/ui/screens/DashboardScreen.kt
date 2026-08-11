package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material3.IconButton
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.StreamSettingsEntity
import com.example.data.db.VideoEntity
import com.example.rtmp.StreamStats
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

@Composable
fun DashboardScreen(
    liveStats: StreamStats,
    currentSettings: StreamSettingsEntity? = null,
    playlist: List<VideoEntity> = emptyList(),
    onStartStream: () -> Unit,
    onStopStream: () -> Unit,
    onSkipVideo: () -> Unit,
    onJumpToTrack: (Int) -> Unit = {},
    onNavigateToPlaylist: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onToggleThemeMode: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val appThemeMode = currentSettings?.appThemeMode ?: "DARK"

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp)
            .verticalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // App Header Banner
        StudioHeaderBanner(
            isStreaming = liveStats.isStreaming,
            currentThemeMode = appThemeMode,
            onToggleThemeMode = onToggleThemeMode
        )

        // Live Video Player / Broadcast Monitor Box with iPhone Glass Blur Overlay
        LiveBroadcastPreviewBox(
            liveStats = liveStats,
            currentSettings = currentSettings
        )

        // Instant Track Switcher Jukebox Bar (Switch tracks instantly without complete fully)
        JukeboxTrackSwitcherCard(
            playlist = playlist,
            currentTitle = liveStats.currentVideoTitle,
            isStreaming = liveStats.isStreaming,
            onJumpToTrack = onJumpToTrack
        )

        // Primary Stream Action Controller
        StreamControlCard(
            isStreaming = liveStats.isStreaming,
            onStartStream = onStartStream,
            onStopStream = onStopStream,
            onSkipVideo = onSkipVideo,
            onNavigateToSettings = onNavigateToSettings
        )

        // Live Performance & Telemetry Cards Grid
        LiveTelemetryGrid(liveStats = liveStats)

        // Quick Navigation Shortcuts
        QuickShortcutsRow(
            onNavigateToPlaylist = onNavigateToPlaylist,
            onNavigateToSettings = onNavigateToSettings
        )
    }
}

@Composable
private fun StudioHeaderBanner(
    isStreaming: Boolean,
    currentThemeMode: String = "DARK",
    onToggleThemeMode: (String) -> Unit = {}
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = "Kick 24/7 Live Studio",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
            Text(
                text = "Continuous Mobile Video Loop Engine",
                fontSize = 13.sp,
                color = TextSecondary
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Theme Mode Toggle Button
            IconButton(
                onClick = {
                    val nextMode = if (currentThemeMode == "DARK") "LIGHT" else "DARK"
                    onToggleThemeMode(nextMode)
                },
                modifier = Modifier
                    .background(KickSurfaceVariant, shape = CircleShape)
                    .size(36.dp)
            ) {
                Icon(
                    imageVector = if (currentThemeMode == "LIGHT") Icons.Default.LightMode else Icons.Default.DarkMode,
                    contentDescription = "Toggle Global Theme",
                    tint = KickGreen,
                    modifier = Modifier.size(20.dp)
                )
            }

            // Live Badge Pill
            val badgeBg = if (isStreaming) LiveRed else KickSurfaceVariant
            val badgeText = if (isStreaming) "LIVE 24/7" else "OFFLINE"

            Surface(
                color = badgeBg,
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isStreaming) {
                        PulsingLiveDot()
                    }
                    Text(
                        text = badgeText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun PulsingLiveDot() {
    val infiniteTransition = rememberInfiniteTransition(label = "liveDot")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "liveDotAlpha"
    )

    Box(
        modifier = Modifier
            .size(8.dp)
            .background(Color.White.copy(alpha = alpha), shape = CircleShape)
    )
}

@Composable
private fun LiveBroadcastPreviewBox(
    liveStats: StreamStats,
    currentSettings: StreamSettingsEntity?
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(230.dp)
            .testTag("live_broadcast_preview_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = KickSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Background Canvas animation simulating video stream output
            val infiniteTransition = rememberInfiniteTransition(label = "streamAnim")
            val animOffset by infiniteTransition.animateFloat(
                initialValue = 0f,
                targetValue = 1000f,
                animationSpec = infiniteRepeatable(
                    animation = tween(15000, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "animOffset"
            )

            Canvas(modifier = Modifier.fillMaxSize()) {
                val canvasWidth = size.width
                val canvasHeight = size.height

                // Dark ambient gradient
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF0F172A),
                            Color(0xFF0B0E14)
                        )
                    )
                )

                if (liveStats.isStreaming) {
                    // Draw synthwave grid line accents
                    val gridColor = KickGreen.copy(alpha = 0.15f)
                    for (x in 0..canvasWidth.toInt() step 60) {
                        drawLine(
                            color = gridColor,
                            start = Offset(x.toFloat(), 0f),
                            end = Offset(x.toFloat(), canvasHeight),
                            strokeWidth = 1f
                        )
                    }
                    for (y in 0..canvasHeight.toInt() step 40) {
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y.toFloat()),
                            end = Offset(canvasWidth, y.toFloat()),
                            strokeWidth = 1f
                        )
                    }

                    // Pulsing center halo
                    drawCircle(
                        color = KickGreen.copy(alpha = 0.08f),
                        radius = 180f + (animOffset % 50f),
                        center = Offset(canvasWidth / 2f, canvasHeight / 2f)
                    )
                }
            }

            // iPhone Glass Blur Overlay on Live Video Preview
            if (liveStats.isStreaming && liveStats.currentVideoTitle.isNotBlank()) {
                IPhoneGlassBlurOverlay(
                    trackTitle = liveStats.currentVideoTitle,
                    settings = currentSettings,
                    modifier = Modifier.padding(bottom = 36.dp)
                )
            }

            // Foreground Live Video Info Overlay
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Overlay Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.CellTower,
                                contentDescription = "Kick Platform",
                                tint = KickGreen,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "KICK.COM RTMP",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }

                    Surface(
                        color = Color.Black.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = if (liveStats.isStreaming) "${liveStats.fps} FPS • 1080p" else "STANDBY",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (liveStats.isStreaming) NeonCyan else TextMuted,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                // Center Icon / Status
                Column(
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (!liveStats.isStreaming) {
                        Icon(
                            imageVector = Icons.Default.WifiOff,
                            contentDescription = "Offline",
                            tint = TextMuted,
                            modifier = Modifier.size(38.dp)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Stream Engine Ready",
                            fontSize = 14.sp,
                            color = TextSecondary
                        )
                    }
                }

                // Bottom Overlay Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.65f), shape = RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = liveStats.statusMessage,
                        fontSize = 11.sp,
                        color = if (liveStats.isStreaming) KickGreen else TextSecondary
                    )

                    if (liveStats.isStreaming) {
                        Text(
                            text = FormatUtils.formatBitrate(liveStats.bitrateKbps),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = NeonCyan
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AnimatedEqualizerIcon(
    modifier: Modifier = Modifier,
    barColor: Color = KickGreen
) {
    val infiniteTransition = rememberInfiniteTransition(label = "equalizer")
    val bar1 by infiniteTransition.animateFloat(
        initialValue = 0.3f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bar1"
    )
    val bar2 by infiniteTransition.animateFloat(
        initialValue = 0.8f, targetValue = 0.2f,
        animationSpec = infiniteRepeatable(tween(550, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bar2"
    )
    val bar3 by infiniteTransition.animateFloat(
        initialValue = 0.4f, targetValue = 0.9f,
        animationSpec = infiniteRepeatable(tween(350, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bar3"
    )

    Row(
        modifier = modifier.height(14.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        Box(modifier = Modifier.width(3.dp).fillMaxHeight(bar1).background(barColor, RoundedCornerShape(1.dp)))
        Box(modifier = Modifier.width(3.dp).fillMaxHeight(bar2).background(barColor, RoundedCornerShape(1.dp)))
        Box(modifier = Modifier.width(3.dp).fillMaxHeight(bar3).background(barColor, RoundedCornerShape(1.dp)))
    }
}

@Composable
fun IPhoneGlassBlurOverlay(
    trackTitle: String,
    settings: StreamSettingsEntity?,
    modifier: Modifier = Modifier
) {
    val showOverlay = settings?.showAudioNameOverlay ?: true
    if (!showOverlay || trackTitle.isBlank()) return

    val style = settings?.audioNameStyle ?: "GLASS_BLUR"
    val position = settings?.audioNamePosition ?: "BOTTOM_LEFT"
    val scale = settings?.audioNameScale ?: "MEDIUM"
    val prefix = settings?.customAudioName ?: ""
    val showEq = settings?.showEqualizerIcon ?: true

    val alignment = when (position) {
        "BOTTOM_CENTER" -> Alignment.BottomCenter
        "BOTTOM_RIGHT" -> Alignment.BottomEnd
        "TOP_LEFT" -> Alignment.TopStart
        "TOP_CENTER" -> Alignment.TopCenter
        "TOP_RIGHT" -> Alignment.TopEnd
        "CENTER" -> Alignment.Center
        else -> Alignment.BottomStart
    }

    val textSize = when (scale) {
        "SMALL" -> 11.sp
        "LARGE" -> 15.sp
        else -> 13.sp
    }

    val paddingVertical = when (scale) {
        "SMALL" -> 5.dp
        "LARGE" -> 9.dp
        else -> 7.dp
    }

    val paddingHorizontal = when (scale) {
        "SMALL" -> 10.dp
        "LARGE" -> 16.dp
        else -> 12.dp
    }

    val containerBg = when (style) {
        "GLASS_BLUR" -> Color.White.copy(alpha = 0.18f)
        "NEON_CYBER" -> Color(0xFF0F172A).copy(alpha = 0.88f)
        "SOLID_PILL" -> Color.Black.copy(alpha = 0.85f)
        "MINIMAL_OUTLINE" -> Color.Transparent
        "GRADIENT_LOFI" -> Brush.horizontalGradient(listOf(NeonPurple.copy(alpha = 0.75f), NeonCyan.copy(alpha = 0.75f)))
        else -> Color.White.copy(alpha = 0.18f)
    }

    val borderStroke = when (style) {
        "GLASS_BLUR" -> BorderStroke(1.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.5f), Color.White.copy(alpha = 0.15f))))
        "NEON_CYBER" -> BorderStroke(1.5.dp, KickGreen)
        "SOLID_PILL" -> BorderStroke(1.dp, Color.White.copy(alpha = 0.15f))
        "MINIMAL_OUTLINE" -> BorderStroke(1.5.dp, Color.White.copy(alpha = 0.85f))
        "GRADIENT_LOFI" -> BorderStroke(1.dp, Color.White.copy(alpha = 0.4f))
        else -> BorderStroke(1.dp, Color.White.copy(alpha = 0.4f))
    }

    val textColor = when (style) {
        "NEON_CYBER" -> KickGreen
        else -> Color.White
    }

    val displayText = if (prefix.isNotBlank()) "$prefix: $trackTitle" else trackTitle

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(8.dp),
        contentAlignment = alignment
    ) {
        Surface(
            modifier = Modifier.clip(RoundedCornerShape(20.dp)),
            color = Color.Transparent,
            shape = RoundedCornerShape(20.dp),
            border = borderStroke
        ) {
            Box(
                modifier = Modifier
                    .run {
                        if (containerBg is Brush) background(containerBg)
                        else if (containerBg is Color) background(containerBg)
                        else this
                    }
                    .padding(horizontal = paddingHorizontal, vertical = paddingVertical)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (showEq) {
                        AnimatedEqualizerIcon(
                            barColor = if (style == "NEON_CYBER") KickGreen else NeonCyan
                        )
                    }

                    Text(
                        text = displayText,
                        fontSize = textSize,
                        fontWeight = FontWeight.Bold,
                        color = textColor,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun JukeboxTrackSwitcherCard(
    playlist: List<VideoEntity>,
    currentTitle: String,
    isStreaming: Boolean,
    onJumpToTrack: (Int) -> Unit
) {
    if (playlist.isEmpty()) return

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("jukebox_track_switcher_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = KickSurface)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = "Jukebox Switcher",
                        tint = NeonPurple,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Instant Track Switcher",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                }

                Surface(
                    color = KickGreen.copy(alpha = 0.15f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "Tap to change instantly",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = KickGreen,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Horizontally Scrollable Track Switcher Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                playlist.forEachIndexed { index, track ->
                    val isCurrent = (track.title == currentTitle)
                    Surface(
                        onClick = { onJumpToTrack(index) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isCurrent) KickGreen.copy(alpha = 0.25f) else KickSurfaceVariant,
                        border = if (isCurrent) BorderStroke(1.5.dp, KickGreen) else null,
                        modifier = Modifier.testTag("jukebox_chip_$index")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (isCurrent && isStreaming) {
                                AnimatedEqualizerIcon(barColor = KickGreen)
                            } else {
                                Icon(
                                    imageVector = if (track.mediaType == "AUDIO") Icons.Default.MusicNote else Icons.Default.Movie,
                                    contentDescription = track.title,
                                    tint = if (isCurrent) KickGreen else TextMuted,
                                    modifier = Modifier.size(14.dp)
                                )
                            }

                            Text(
                                text = "${index + 1}. ${track.title}",
                                fontSize = 12.sp,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                color = if (isCurrent) KickGreen else TextPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StreamControlCard(
    isStreaming: Boolean,
    onStartStream: () -> Unit,
    onStopStream: () -> Unit,
    onSkipVideo: () -> Unit,
    onNavigateToSettings: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = KickSurface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Stream Controller",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )

            // Primary Start/Stop Streaming Button
            if (!isStreaming) {
                Button(
                    onClick = onStartStream,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("start_stream_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KickGreen,
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Start Stream",
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "START 24/7 KICK STREAM",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Button(
                    onClick = onStopStream,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("stop_stream_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LiveRed,
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Stop,
                        contentDescription = "Stop Stream",
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "STOP LIVE BROADCAST",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Sub Action Controls Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onSkipVideo,
                    enabled = isStreaming,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = "Skip Track",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Skip Track", fontSize = 12.sp)
                }

                OutlinedButton(
                    onClick = onNavigateToSettings,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Configure RTMP",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("RTMP Keys", fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun LiveTelemetryGrid(liveStats: StreamStats) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Live Stream Telemetry",
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricCard(
                title = "Bitrate",
                value = if (liveStats.isStreaming) FormatUtils.formatBitrate(liveStats.bitrateKbps) else "0 kbps",
                subtitle = "Target: 4500 kbps",
                icon = Icons.Default.Wifi,
                accentColor = NeonCyan,
                modifier = Modifier.weight(1f)
            )

            MetricCard(
                title = "Uptime",
                value = FormatUtils.formatUptimeSeconds(liveStats.uptimeSeconds),
                subtitle = "24/7 Loop Engine",
                icon = Icons.Default.Timer,
                accentColor = KickGreen,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricCard(
                title = "Playlist Track",
                value = if (liveStats.totalVideosInPlaylist > 0) "${liveStats.currentVideoIndex} / ${liveStats.totalVideosInPlaylist}" else "0 / 0",
                subtitle = liveStats.currentVideoTitle,
                icon = Icons.Default.List,
                accentColor = NeonPurple,
                modifier = Modifier.weight(1f)
            )

            MetricCard(
                title = "Stream Health",
                value = liveStats.streamHealth,
                subtitle = if (liveStats.reconnectCount > 0) "${liveStats.reconnectCount} Reconnects" else "Connection Stable",
                icon = Icons.Default.CheckCircle,
                accentColor = if (liveStats.streamHealth == "EXCELLENT") KickGreen else LiveRed,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun MetricCard(
    title: String,
    value: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = KickSurface)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = title,
                    fontSize = 12.sp,
                    color = TextSecondary
                )
            }

            Text(
                text = value,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )

            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = TextMuted,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun QuickShortcutsRow(
    onNavigateToPlaylist: () -> Unit,
    onNavigateToSettings: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            onClick = onNavigateToPlaylist,
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(12.dp),
            color = KickSurfaceVariant
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.List,
                    contentDescription = "Manage Playlist",
                    tint = KickGreen
                )
                Column {
                    Text("Manage Playlist", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Text("Add/Order Videos", fontSize = 11.sp, color = TextMuted)
                }
            }
        }

        Surface(
            onClick = onNavigateToSettings,
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(12.dp),
            color = KickSurfaceVariant
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Kick Settings",
                    tint = NeonCyan
                )
                Column {
                    Text("Kick Settings", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Text("RTMP Stream Key", fontSize = 11.sp, color = TextMuted)
                }
            }
        }
    }
}
