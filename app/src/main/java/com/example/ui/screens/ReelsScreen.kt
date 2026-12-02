package com.example.ui.screens

import android.net.Uri
import android.widget.VideoView
import androidx.core.net.toUri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.domain.model.ReelItem
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.LocalProtonMonoTypography
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.TerminalGreen
import com.example.ui.theme.VoidObsidian

@Composable
fun ReelsScreen(
    reels: List<ReelItem>,
    lowDataMode: Boolean,
    onToggleLowData: (Boolean) -> Unit,
    onImportVideo: (Uri, String, String) -> Unit,
    onToggleOffline: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    // Zero-permission Android Photo Picker (Play-policy compliant)
    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onImportVideo(uri, "My Imported Video", "Imported via Android Photo Picker for offline Reels playback.")
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(VoidObsidian)
    ) {
        // Header + Low-Data + Import controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("PROTON Reels", style = MaterialTheme.typography.headlineMedium, color = ElectricCyan)
                Text("Authorized & User-Imported Only", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Low-Data", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.width(4.dp))
                Switch(checked = lowDataMode, onCheckedChange = onToggleLowData)
                Spacer(Modifier.width(6.dp))
                Button(
                    onClick = {
                        videoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonViolet),
                    modifier = Modifier.testTag("import_reel_video_button")
                ) {
                    Icon(Icons.Default.AddCircle, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Import", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        if (reels.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No reels yet. Tap Import to pick a local video.", style = MaterialTheme.typography.bodyLarge)
            }
        } else {
            val pagerState = rememberPagerState(pageCount = { reels.size })
            VerticalPager(
                state = pagerState,
                beyondViewportPageCount = 0,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val reel = reels[page]
                val isCurrent = pagerState.currentPage == page
                ReelPageCard(
                    reel = reel,
                    isActivePage = isCurrent,
                    lowDataMode = lowDataMode,
                    onToggleOffline = { onToggleOffline(reel.id, !reel.isSavedOffline) }
                )
            }
        }
    }
}

@Composable
private fun ReelPageCard(
    reel: ReelItem,
    isActivePage: Boolean,
    lowDataMode: Boolean,
    onToggleOffline: () -> Unit
) {
    var isPlaying by remember(reel.id, isActivePage, lowDataMode) {
        mutableStateOf(isActivePage && (!lowDataMode || reel.isUserImported))
    }
    var playbackError by remember(reel.id) { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        if (!lowDataMode || reel.isUserImported || isPlaying) {
            val lifecycleOwner = LocalLifecycleOwner.current
            var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
            DisposableEffect(lifecycleOwner, reel.id) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                            videoViewRef?.pause()
                            isPlaying = false
                        }
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                    videoViewRef?.apply {
                        setOnPreparedListener(null)
                        setOnErrorListener(null)
                        runCatching { stopPlayback() }
                    }
                    videoViewRef = null
                }
            }
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setVideoURI(reel.videoUri.toUri())
                        setOnPreparedListener { mp ->
                            mp.isLooping = true
                            playbackError = null
                            if (isPlaying && isActivePage) start()
                        }
                        setOnErrorListener { _, _, _ ->
                            playbackError = "Video unavailable offline or network unreachable."
                            true
                        }
                        videoViewRef = this
                    }
                },
                update = { view ->
                    if (isPlaying && isActivePage && !view.isPlaying) {
                        view.start()
                    } else if ((!isPlaying || !isActivePage) && view.isPlaying) {
                        view.pause()
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Low-Data Mode Active", style = MaterialTheme.typography.titleSmall, color = CautionAmber)
                    Spacer(Modifier.height(6.dp))
                    Text("Tap Play to load authorized stream", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        // Play / Pause + Overlay metadata
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(VoidObsidian.copy(alpha = 0.78f), RoundedCornerShape(16.dp))
                .padding(14.dp)
        ) {
            if (playbackError != null) {
                Text(playbackError!!, style = MaterialTheme.typography.labelSmall, color = CautionAmber)
                Spacer(Modifier.height(4.dp))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Surface(
                        color = ElectricCyan.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = "${reel.sourceLabel} • ${reel.durationLabel}",
                            style = LocalProtonMonoTypography.current.technicalSmall,
                            color = ElectricCyan,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(reel.title, style = MaterialTheme.typography.titleMedium)
                    Text(reel.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = { isPlaying = !isPlaying },
                        modifier = Modifier.testTag("reel_play_pause_button")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Play or Pause",
                            tint = ElectricCyan
                        )
                    }
                    IconButton(onClick = onToggleOffline) {
                        Icon(
                            imageVector = Icons.Default.Bookmark,
                            contentDescription = "Toggle Offline",
                            tint = if (reel.isSavedOffline) TerminalGreen else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
