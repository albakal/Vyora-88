package com.example.ui.live

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.data.model.LiveStream
import com.example.live.WebRtcLiveManager
import com.example.ui.components.VerifiedBlueBadge
import com.example.ui.components.VyoraAvatar
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.PulseMagenta
import com.example.ui.theme.vString
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer

/**
 * Pure row-based split-screen matrix calculator for 1 to 4 simultaneous LIVE speakers.
 */
object LiveSpeakerSplitLayout {
    fun computeRows(speakerIds: List<String>, isLandscapeOrWide: Boolean = false): List<List<String>> {
        val unique = speakerIds.filter { it.isNotBlank() }.distinct().take(LiveStream.MAX_LIVE_SPEAKERS)
        return when (unique.size) {
            0 -> emptyList()
            1 -> listOf(unique)
            2 -> if (isLandscapeOrWide) listOf(unique) else listOf(listOf(unique[0]), listOf(unique[1]))
            3 -> if (isLandscapeOrWide) listOf(unique) else listOf(listOf(unique[0]), listOf(unique[1], unique[2]))
            else -> listOf(unique.subList(0, 2), unique.subList(2, 4))
        }
    }
}

@Composable
fun LiveMultiSpeakerGrid(
    stream: LiveStream?,
    fallbackHostId: String,
    currentUserId: String,
    isPrimaryHost: Boolean,
    isLocalSpeakerActive: Boolean,
    hasLocalPermissions: Boolean,
    remoteVideoSpeakerIds: Set<String>,
    verifiedUserIds: Set<String>,
    webRtcManager: WebRtcLiveManager,
    onRemoveCoHost: (String) -> Unit,
    onRequestPermissions: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeSpeakers = stream?.activeSpeakerIds(LiveStream.MAX_LIVE_SPEAKERS)
        ?.ifEmpty { if (fallbackHostId.isNotBlank()) listOf(fallbackHostId) else emptyList() }
        ?: if (isPrimaryHost) listOf(currentUserId) else listOfNotNull(fallbackHostId.ifBlank { null })

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth > maxHeight
        val rows = LiveSpeakerSplitLayout.computeRows(activeSpeakers, isLandscapeOrWide = isWide)
        val isSplit = activeSpeakers.size >= 2

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            verticalArrangement = Arrangement.spacedBy(if (isSplit) 3.dp else 0.dp)
        ) {
            rows.forEach { rowSpeakers ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(if (isSplit && rowSpeakers.size > 1) 3.dp else 0.dp)
                ) {
                    rowSpeakers.forEach { speakerId ->
                        key(speakerId) {
                            val isSelf = speakerId == currentUserId && isLocalSpeakerActive
                            val isHostTile = speakerId == (stream?.hostId ?: currentUserId)
                            val speakerName = stream?.speakerUsername(speakerId) ?: if (isSelf) "You" else "Host"
                            val speakerAvatar = stream?.speakerAvatar(speakerId).orEmpty()
                            val hasVideo = if (isSelf) hasLocalPermissions else (speakerId in remoteVideoSpeakerIds)

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(if (isSplit) RoundedCornerShape(10.dp) else RoundedCornerShape(0.dp))
                                    .background(Color(0xFF140D26))
                                    .then(
                                        if (isSplit) {
                                            Modifier.border(
                                                width = 1.dp,
                                                color = if (isHostTile) ElectricViolet.copy(alpha = 0.65f) else NeonCyan.copy(alpha = 0.45f),
                                                shape = RoundedCornerShape(10.dp)
                                            )
                                        } else Modifier
                                    )
                                    .testTag("live_speaker_tile_$speakerId")
                            ) {
                                if (isSelf) {
                                    if (hasLocalPermissions) {
                                        AndroidView(
                                            factory = { ctx ->
                                                SurfaceViewRenderer(ctx).apply {
                                                    setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                                                    webRtcManager.attachLocalRenderer(this)
                                                }
                                            },
                                            onRelease = { renderer ->
                                                webRtcManager.detachLocalRenderer(renderer)
                                            },
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Column(
                                            modifier = Modifier
                                                .align(Alignment.Center)
                                                .padding(16.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = vString(R.string.permission_camera_audio),
                                                color = Color.White,
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                            Button(onClick = onRequestPermissions) {
                                                Text(vString(R.string.grant_permissions))
                                            }
                                        }
                                    }
                                } else {
                                    AndroidView(
                                        factory = { ctx ->
                                            SurfaceViewRenderer(ctx).apply {
                                                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                                                webRtcManager.attachRemoteRenderer(speakerId, this)
                                            }
                                        },
                                        onRelease = { renderer ->
                                            webRtcManager.detachRemoteRenderer(speakerId, renderer)
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    if (!hasVideo) {
                                        Column(
                                            modifier = Modifier
                                                .align(Alignment.Center)
                                                .padding(12.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            VyoraAvatar(
                                                avatarUrl = speakerAvatar,
                                                name = speakerName,
                                                size = if (isSplit) 46.dp else 64.dp,
                                                isLive = true
                                            )
                                            CircularProgressIndicator(
                                                color = NeonCyan,
                                                modifier = Modifier.size(if (isSplit) 22.dp else 30.dp),
                                                strokeWidth = 2.5.dp
                                            )
                                            Text(
                                                text = vString(R.string.live_connecting),
                                                color = Color.White.copy(alpha = 0.85f),
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                }

                                if (isSplit) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color.Black.copy(alpha = 0.62f),
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = if (isHostTile) PulseMagenta else NeonCyan
                                            ) {
                                                Text(
                                                    text = if (isHostTile) vString(R.string.live_host_badge) else vString(R.string.live_cohost_badge),
                                                    color = if (isHostTile) Color.White else Color.Black,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                            Text(
                                                text = "@$speakerName",
                                                color = Color.White,
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (speakerId in verifiedUserIds) {
                                                VerifiedBlueBadge(size = 12.dp)
                                            }
                                        }
                                    }
                                }

                                if (isPrimaryHost && !isHostTile) {
                                    IconButton(
                                        onClick = { onRemoveCoHost(speakerId) },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                            .size(48.dp)
                                            .testTag("live_remove_cohost_tile_$speakerId")
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = Color.Black.copy(alpha = 0.72f),
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Filled.PersonRemove,
                                                    contentDescription = vString(R.string.live_remove_speaker_btn),
                                                    tint = PulseMagenta,
                                                    modifier = Modifier.size(16.dp)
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
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveSpeakersManagementSheet(
    stream: LiveStream,
    verifiedUserIds: Set<String>,
    onApproveSpeaker: (uid: String, username: String) -> Unit,
    onDeclineSpeaker: (uid: String) -> Unit,
    onRemoveCoHost: (uid: String) -> Unit,
    onDismiss: () -> Unit
) {
    val activeSpeakers = stream.activeSpeakerIds(LiveStream.MAX_LIVE_SPEAKERS)
    val canAddMore = stream.coHostIds.size < LiveStream.MAX_CO_HOSTS
    val requests = stream.speakerRequestIds.filter { it !in activeSpeakers }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.Group, contentDescription = null, tint = NeonCyan)
                Text(
                    text = vString(R.string.live_speakers_sheet_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = vString(R.string.live_speakers_limit_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = vString(R.string.live_active_speakers_section, activeSpeakers.size),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = NeonCyan
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(activeSpeakers, key = { "spk_$it" }) { speakerId ->
                    val isHostTile = speakerId == stream.hostId
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            VyoraAvatar(
                                avatarUrl = stream.speakerAvatar(speakerId),
                                name = stream.speakerUsername(speakerId),
                                size = 40.dp,
                                isLive = true
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "@${stream.speakerUsername(speakerId)}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (speakerId in verifiedUserIds) {
                                        VerifiedBlueBadge(size = 14.dp)
                                    }
                                }
                                Text(
                                    text = if (isHostTile) vString(R.string.live_host_badge) else vString(R.string.live_cohost_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isHostTile) PulseMagenta else EmeraldLive
                                )
                            }
                            if (!isHostTile) {
                                OutlinedButton(
                                    onClick = { onRemoveCoHost(speakerId) },
                                    modifier = Modifier.testTag("sheet_remove_cohost_$speakerId")
                                ) {
                                    Text(vString(R.string.live_remove_speaker_btn), color = PulseMagenta)
                                }
                            }
                        }
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = vString(R.string.live_speaker_requests_section, requests.size),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (requests.isEmpty()) {
                    item {
                        Text(
                            text = vString(R.string.live_no_speaker_requests),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                } else {
                    items(requests, key = { "req_$it" }) { reqUid ->
                        val reqName = stream.speakerRequestNames[reqUid]?.ifBlank { "user_${reqUid.take(5)}" } ?: "Guest"
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                VyoraAvatar(
                                    avatarUrl = "",
                                    name = reqName,
                                    size = 38.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "@$reqName",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { onDeclineSpeaker(reqUid) },
                                    modifier = Modifier.testTag("decline_speaker_req_$reqUid")
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = null, tint = PulseMagenta)
                                }
                                Button(
                                    enabled = canAddMore,
                                    onClick = { onApproveSpeaker(reqUid, reqName) },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive, contentColor = Color.Black),
                                    modifier = Modifier.testTag("approve_speaker_req_$reqUid")
                                ) {
                                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(vString(R.string.live_approve_speaker_btn), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
