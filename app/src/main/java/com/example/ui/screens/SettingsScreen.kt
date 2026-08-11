package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import com.example.util.UriUtils
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.StreamSettingsEntity
import com.example.ui.theme.KickGreen
import com.example.ui.theme.KickSurface
import com.example.ui.theme.KickSurfaceVariant
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.util.FormatUtils

@Composable
fun SettingsScreen(
    currentSettings: StreamSettingsEntity?,
    onSaveSettings: (StreamSettingsEntity) -> Unit,
    onThemeModeChanged: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()

    var platformName by remember(currentSettings) { mutableStateOf(currentSettings?.platformName ?: "Kick.com") }
    var rtmpUrl by remember(currentSettings) { mutableStateOf(currentSettings?.rtmpUrl ?: "rtmps://fa723fc1b429.global-contribute.live-video.net/app/") }
    var streamKey by remember(currentSettings) { mutableStateOf(currentSettings?.streamKey ?: "") }
    var isKeyVisible by remember { mutableStateOf(false) }

    var appThemeMode by remember(currentSettings) { mutableStateOf(currentSettings?.appThemeMode ?: "DARK") }

    var width by remember(currentSettings) { mutableStateOf(currentSettings?.resolutionWidth ?: 1920) }
    var height by remember(currentSettings) { mutableStateOf(currentSettings?.resolutionHeight ?: 1080) }
    var bitrateKbps by remember(currentSettings) { mutableStateOf(currentSettings?.targetBitrateKbps ?: 4500) }
    var fps by remember(currentSettings) { mutableStateOf(currentSettings?.targetFps ?: 30) }
    var autoReconnect by remember(currentSettings) { mutableStateOf(currentSettings?.autoReconnect ?: true) }
    var reconnectDelay by remember(currentSettings) { mutableStateOf((currentSettings?.reconnectDelaySeconds ?: 5).toFloat()) }
    var loopMode by remember(currentSettings) { mutableStateOf(currentSettings?.loopMode ?: "LOOP_ALL") }

    var streamMode by remember(currentSettings) { mutableStateOf(currentSettings?.streamMode ?: "VIDEO_PLAYLIST") }
    var stillImageUri by remember(currentSettings) { mutableStateOf(currentSettings?.stillImageUri ?: "") }
    var stillImageTheme by remember(currentSettings) { mutableStateOf(currentSettings?.stillImageTheme ?: "LOFI_CHILL") }

    // Audio Name Overlay Settings
    var showAudioNameOverlay by remember(currentSettings) { mutableStateOf(currentSettings?.showAudioNameOverlay ?: true) }
    var audioNameStyle by remember(currentSettings) { mutableStateOf(currentSettings?.audioNameStyle ?: "GLASS_BLUR") }
    var audioNamePosition by remember(currentSettings) { mutableStateOf(currentSettings?.audioNamePosition ?: "BOTTOM_LEFT") }
    var audioNameScale by remember(currentSettings) { mutableStateOf(currentSettings?.audioNameScale ?: "MEDIUM") }
    var customAudioName by remember(currentSettings) { mutableStateOf(currentSettings?.customAudioName ?: "NOW PLAYING") }
    var showEqualizerIcon by remember(currentSettings) { mutableStateOf(currentSettings?.showEqualizerIcon ?: true) }

    var showHelpDialog by remember { mutableStateOf(false) }
    var showSavedMessage by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let {
            val localPath = UriUtils.copyUriToInternalFile(context, it, "still_img")
            stillImageUri = localPath
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp)
            .verticalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        Text(
            text = "RTMP Stream & Broadcaster Setup",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary
        )

        // Broadcast UI Appearance & Global Theme
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = KickSurface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (appThemeMode == "LIGHT") Icons.Default.LightMode else Icons.Default.DarkMode,
                        contentDescription = "Theme Mode",
                        tint = KickGreen
                    )
                    Column {
                        Text(
                            text = "Broadcast Appearance & Global Theme",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = "Switch UI between Dark Control Room and Light Studio Day",
                            fontSize = 12.sp,
                            color = TextMuted
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val themeOptions = listOf(
                        Triple("DARK", "🌙 Dark Mode", Icons.Default.DarkMode),
                        Triple("LIGHT", "☀️ Light Mode", Icons.Default.LightMode),
                        Triple("SYSTEM", "📱 System Auto", Icons.Default.BrightnessAuto)
                    )

                    themeOptions.forEach { (modeCode, label, icon) ->
                        FilterChip(
                            selected = (appThemeMode == modeCode),
                            onClick = {
                                appThemeMode = modeCode
                                onThemeModeChanged(modeCode)
                            },
                            label = { Text(label, fontSize = 12.sp) },
                            leadingIcon = {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = KickGreen,
                                selectedLabelColor = Color.Black,
                                containerColor = KickSurfaceVariant,
                                labelColor = TextSecondary
                            )
                        )
                    }
                }
            }
        }

        // Platform Presets Selector
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = KickSurface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Streaming Platform Preset",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val presets = listOf(
                        Triple("Kick.com", "rtmps://fa723fc1b429.global-contribute.live-video.net/app/", "sk_us-west-2_IWx0cC6UXNw3_pL6szDqokkELfAb3yhKG8ImLDb4D18"),
                        Triple("Twitch", "rtmp://live.twitch.tv/app/", "live_1527260756_gC0UCJL359Dv5ME7BdcQXn7EctsqY6"),
                        Triple("YouTube", "rtmp://a.rtmp.youtube.com/live2", ""),
                        Triple("Custom RTMP", rtmpUrl, streamKey)
                    )

                    presets.forEach { (name, url, key) ->
                        FilterChip(
                            selected = (platformName == name),
                            onClick = {
                                platformName = name
                                if (name != "Custom RTMP") {
                                    rtmpUrl = url
                                    if (key.isNotBlank()) {
                                        streamKey = key
                                    }
                                }
                            },
                            label = { Text(name, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = KickGreen,
                                selectedLabelColor = Color.White,
                                containerColor = KickSurfaceVariant,
                                labelColor = TextSecondary
                            )
                        )
                    }
                }
            }
        }

        // Stream Mode & Background Image Setup
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = KickSurface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Broadcast Mode & Visual Style",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = (streamMode == "VIDEO_PLAYLIST"),
                        onClick = { streamMode = "VIDEO_PLAYLIST" },
                        label = { Text("🎬 Video Loop", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NeonCyan,
                            selectedLabelColor = Color.White,
                            containerColor = KickSurfaceVariant,
                            labelColor = TextSecondary
                        )
                    )

                    FilterChip(
                        selected = (streamMode == "STILL_IMAGE_AUDIO"),
                        onClick = { streamMode = "STILL_IMAGE_AUDIO" },
                        label = { Text("🎵 Still Image + Audio Loop", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NeonPurple,
                            selectedLabelColor = Color.White,
                            containerColor = KickSurfaceVariant,
                            labelColor = TextSecondary
                        )
                    )
                }

                if (streamMode == "STILL_IMAGE_AUDIO") {
                    Text("Background Artwork Theme", fontSize = 13.sp, color = TextSecondary)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val themes = listOf(
                            "LOFI_CHILL" to "🌙 Lo-Fi Radio",
                            "CYBERPUNK" to "🌆 Cyberpunk",
                            "RETRO_RADIO" to "📻 Retro Vinyl",
                            "SUNSET_LOUNGE" to "🌅 Sunset Beats"
                        )
                        themes.forEach { (code, label) ->
                            FilterChip(
                                selected = (stillImageTheme == code),
                                onClick = { stillImageTheme = code },
                                label = { Text(label, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = KickGreen,
                                    selectedLabelColor = Color.White,
                                    containerColor = KickSurfaceVariant,
                                    labelColor = TextSecondary
                                )
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = { imagePickerLauncher.launch("image/*") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Image, contentDescription = "Pick Image", tint = NeonCyan)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (stillImageUri.isBlank()) "Choose Custom Background Image (Optional)" else "Custom Image Loaded ✓",
                            fontSize = 12.sp,
                            color = TextPrimary
                        )
                    }
                }
            }
        }

        // Audio Overlay & iPhone Glass Blur Customization
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = KickSurface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MusicNote,
                                contentDescription = "Audio Overlay",
                                tint = NeonPurple,
                                modifier = Modifier.size(18.dp)
                            )
                            Text("Audio Overlay & iPhone Glass Blur", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        }
                        Text("Show song title badge on stream with glassmorphism blur", fontSize = 12.sp, color = TextMuted)
                    }

                    Switch(
                        checked = showAudioNameOverlay,
                        onCheckedChange = { showAudioNameOverlay = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = KickGreen
                        )
                    )
                }

                if (showAudioNameOverlay) {
                    // Live Interactive Preview Box
                    Text("Interactive Real-time Glass Blur Preview", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = NeonCyan)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .background(
                                brush = Brush.verticalGradient(
                                    listOf(Color(0xFF0F172A), Color(0xFF020617))
                                ),
                                shape = RoundedCornerShape(12.dp)
                            )
                    ) {
                        IPhoneGlassBlurOverlay(
                            trackTitle = "Midnight City (Lofi Chill Remix)",
                            settings = StreamSettingsEntity(
                                showAudioNameOverlay = true,
                                audioNameStyle = audioNameStyle,
                                audioNamePosition = audioNamePosition,
                                audioNameScale = audioNameScale,
                                customAudioName = customAudioName,
                                showEqualizerIcon = showEqualizerIcon
                            )
                        )
                    }

                    // Glass Effect Style Selector
                    Text("Glass Blur & Visual Style", fontSize = 13.sp, color = TextSecondary)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val styles = listOf(
                            "GLASS_BLUR" to "🍏 Glass Blur",
                            "NEON_CYBER" to "⚡ Cyber",
                            "SOLID_PILL" to "🖤 Solid",
                            "MINIMAL_OUTLINE" to "🔲 Wireframe",
                            "GRADIENT_LOFI" to "🎨 Lo-Fi"
                        )
                        styles.forEach { (code, label) ->
                            FilterChip(
                                selected = (audioNameStyle == code),
                                onClick = { audioNameStyle = code },
                                label = { Text(label, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = KickGreen,
                                    selectedLabelColor = Color.White,
                                    containerColor = KickSurfaceVariant,
                                    labelColor = TextSecondary
                                )
                            )
                        }
                    }

                    // Position Selector
                    Text("Overlay Screen Position", fontSize = 13.sp, color = TextSecondary)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val positions = listOf(
                            "BOTTOM_LEFT" to "Bottom-Left",
                            "BOTTOM_CENTER" to "Bottom-Center",
                            "BOTTOM_RIGHT" to "Bottom-Right",
                            "TOP_LEFT" to "Top-Left",
                            "TOP_RIGHT" to "Top-Right",
                            "CENTER" to "Center"
                        )
                        positions.forEach { (code, label) ->
                            FilterChip(
                                selected = (audioNamePosition == code),
                                onClick = { audioNamePosition = code },
                                label = { Text(label, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = NeonCyan,
                                    selectedLabelColor = Color.White,
                                    containerColor = KickSurfaceVariant,
                                    labelColor = TextSecondary
                                )
                            )
                        }
                    }

                    // Size / Scale Selector
                    Text("Overlay Size / Scale", fontSize = 13.sp, color = TextSecondary)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("SMALL" to "Small", "MEDIUM" to "Medium", "LARGE" to "Large").forEach { (code, label) ->
                            FilterChip(
                                selected = (audioNameScale == code),
                                onClick = { audioNameScale = code },
                                label = { Text(label, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = NeonPurple,
                                    selectedLabelColor = Color.White,
                                    containerColor = KickSurfaceVariant,
                                    labelColor = TextSecondary
                                )
                            )
                        }
                    }

                    // Custom Audio Title Prefix / Format TextField
                    OutlinedTextField(
                        value = customAudioName,
                        onValueChange = { customAudioName = it },
                        label = { Text("Title Prefix Format (e.g. 'NOW PLAYING', '🎵', or custom)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = NeonCyan,
                            unfocusedBorderColor = KickSurfaceVariant,
                            focusedLabelColor = NeonCyan,
                            unfocusedLabelColor = TextMuted,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        )
                    )

                    // Show Equalizer Animated Icon Switch
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Show Animated Equalizer Bars Icon", fontSize = 13.sp, color = TextPrimary)
                        Switch(
                            checked = showEqualizerIcon,
                            onCheckedChange = { showEqualizerIcon = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = KickGreen
                            )
                        )
                    }
                }
            }
        }

        // Kick RTMP Credentials Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = KickSurface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$platformName RTMP Connection",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )

                    IconButton(
                        onClick = { showHelpDialog = true },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.HelpOutline,
                            contentDescription = "Stream Key Help",
                            tint = NeonCyan
                        )
                    }
                }

                // RTMP URL Field
                OutlinedTextField(
                    value = rtmpUrl,
                    onValueChange = { rtmpUrl = it },
                    label = { Text("RTMP Server URL") },
                    leadingIcon = {
                        Icon(imageVector = Icons.Default.Link, contentDescription = "URL", tint = KickGreen)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rtmp_url_input"),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = KickGreen,
                        unfocusedBorderColor = KickSurfaceVariant,
                        focusedLabelColor = KickGreen,
                        unfocusedLabelColor = TextMuted,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    singleLine = true
                )

                // Stream Key Field
                OutlinedTextField(
                    value = streamKey,
                    onValueChange = { streamKey = it },
                    label = { Text("Stream Key (live_... / sk_live_...)") },
                    leadingIcon = {
                        Icon(imageVector = Icons.Default.Key, contentDescription = "Key", tint = NeonCyan)
                    },
                    trailingIcon = {
                        IconButton(onClick = { isKeyVisible = !isKeyVisible }) {
                            Icon(
                                imageVector = if (isKeyVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Toggle Visibility",
                                tint = TextMuted
                            )
                        }
                    },
                    visualTransformation = if (isKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stream_key_input"),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NeonCyan,
                        unfocusedBorderColor = KickSurfaceVariant,
                        focusedLabelColor = NeonCyan,
                        unfocusedLabelColor = TextMuted,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    singleLine = true
                )

                val validation = FormatUtils.validateRtmpUrl(rtmpUrl)
                if (!validation.first) {
                    Text(
                        text = validation.second,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        // Stream Quality & Encoding Preferences
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = KickSurface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Video Encoding Quality",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )

                // Resolution Selection
                Text("Stream Resolution", fontSize = 13.sp, color = TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val resolutions = listOf(
                        "1080p (1920x1080)" to Pair(1920, 1080),
                        "720p (1280x720)" to Pair(1280, 720),
                        "480p (854x480)" to Pair(854, 480)
                    )
                    resolutions.forEach { (label, res) ->
                        FilterChip(
                            selected = (width == res.first && height == res.second),
                            onClick = {
                                width = res.first
                                height = res.second
                            },
                            label = { Text(label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NeonCyan,
                                selectedLabelColor = Color.White,
                                containerColor = KickSurfaceVariant,
                                labelColor = TextSecondary
                            )
                        )
                    }
                }

                // Target Bitrate Selection
                Text("Video Bitrate: $bitrateKbps kbps (${FormatUtils.formatBitrate(bitrateKbps)})", fontSize = 13.sp, color = TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val bitrates = listOf(6000, 4500, 3000, 1500)
                    bitrates.forEach { b ->
                        FilterChip(
                            selected = (bitrateKbps == b),
                            onClick = { bitrateKbps = b },
                            label = { Text("$b kbps", fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = KickGreen,
                                selectedLabelColor = Color.White,
                                containerColor = KickSurfaceVariant,
                                labelColor = TextSecondary
                            )
                        )
                    }
                }

                // FPS Selection
                Text("Frame Rate (FPS)", fontSize = 13.sp, color = TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(60, 30).forEach { targetFps ->
                        FilterChip(
                            selected = (fps == targetFps),
                            onClick = { fps = targetFps },
                            label = { Text("$targetFps FPS", fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NeonPurple,
                                selectedLabelColor = Color.White,
                                containerColor = KickSurfaceVariant,
                                labelColor = TextSecondary
                            )
                        )
                    }
                }
            }
        }

        // 24/7 Resilience & Auto-Reconnect Settings
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = KickSurface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "24/7 Service Resilience",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto Reconnect on Network Drop", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        Text("Keep stream broadcasting 24/7 without manual intervention", fontSize = 12.sp, color = TextMuted)
                    }

                    Switch(
                        checked = autoReconnect,
                        onCheckedChange = { autoReconnect = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.Black,
                            checkedTrackColor = KickGreen
                        )
                    )
                }

                if (autoReconnect) {
                    Column {
                        Text(
                            text = "Reconnect Retry Interval: ${reconnectDelay.toInt()} seconds",
                            fontSize = 12.sp,
                            color = TextSecondary
                        )
                        Slider(
                            value = reconnectDelay,
                            onValueChange = { reconnectDelay = it },
                            valueRange = 2f..30f,
                            steps = 28,
                            colors = SliderDefaults.colors(
                                thumbColor = KickGreen,
                                activeTrackColor = KickGreen
                            )
                        )
                    }
                }
            }
        }

        // Save Button
        Button(
            onClick = {
                val updated = StreamSettingsEntity(
                    id = 1,
                    platformName = platformName,
                    rtmpUrl = rtmpUrl,
                    streamKey = streamKey,
                    resolutionWidth = width,
                    resolutionHeight = height,
                    targetBitrateKbps = bitrateKbps,
                    targetFps = fps,
                    autoReconnect = autoReconnect,
                    reconnectDelaySeconds = reconnectDelay.toInt(),
                    loopMode = loopMode,
                    streamMode = streamMode,
                    stillImageUri = stillImageUri,
                    stillImageTheme = stillImageTheme,
                    showAudioNameOverlay = showAudioNameOverlay,
                    audioNameStyle = audioNameStyle,
                    audioNamePosition = audioNamePosition,
                    audioNameScale = audioNameScale,
                    customAudioName = customAudioName,
                    showEqualizerIcon = showEqualizerIcon,
                    appThemeMode = appThemeMode
                )
                onSaveSettings(updated)
                showSavedMessage = true
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("save_settings_button"),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = KickGreen,
                contentColor = Color.Black
            )
        ) {
            Icon(
                imageVector = Icons.Default.Save,
                contentDescription = "Save Settings",
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("SAVE STREAM SETTINGS", fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }

        AnimatedVisibility(visible = showSavedMessage) {
            Surface(
                color = KickGreen.copy(alpha = 0.2f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(imageVector = Icons.Default.Check, contentDescription = "Saved", tint = KickGreen)
                    Text("RTMP Stream Settings successfully saved!", fontSize = 13.sp, color = KickGreen, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    // Help Dialog for Stream Key
    if (showHelpDialog) {
        AlertDialog(
            onDismissRequest = { showHelpDialog = false },
            title = {
                Text("How to Get Your Stream Key", fontWeight = FontWeight.Bold, color = TextPrimary)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("1. For Kick: Log into Kick.com -> Creator Dashboard -> Settings -> Stream Key.", fontSize = 13.sp, color = TextSecondary)
                    Text("2. For Twitch: Log into Twitch.tv -> Creator Dashboard -> Settings -> Stream -> Primary Stream Key.", fontSize = 13.sp, color = TextSecondary)
                    Text("3. Copy the RTMP URL & Stream Key into this app.", fontSize = 13.sp, color = TextSecondary)
                    Text("4. Press START 24/7 STREAM in the Studio tab!", fontSize = 13.sp, color = KickGreen, fontWeight = FontWeight.Bold)
                }
            },
            confirmButton = {
                TextButton(onClick = { showHelpDialog = false }) {
                    Text("Got it", color = KickGreen, fontWeight = FontWeight.Bold)
                }
            },
            containerColor = KickSurface
        )
    }
}
