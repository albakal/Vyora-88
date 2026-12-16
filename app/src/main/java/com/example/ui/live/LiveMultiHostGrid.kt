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
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.Switch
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
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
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
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.vString
import io.livekit.android.renderer.TextureViewRenderer
import livekit.org.webrtc.RendererCommon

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
    hasLocalVideo: Boolean = true,
    remoteVideoSpeakerIds: Set<String>,
    renderedVideoSpeakerIds: Set<String> = emptySet(),
    isRemoteConnected: Boolean = false,
    isConnectionStalledOrFailed: Boolean = false,
    lastErrorReason: String? = null,
    onRetryConnection: (() -> Unit)? = null,
    verifiedUserIds: Set<String>,
    webRtcManager: WebRtcLiveManager,
    onRemoveCoHost: (String) -> Unit,
    onRequestPermissions: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = VyoraTheme.tokens
    val activeSpeakers = stream?.activeSpeakerIds(LiveStream.MAX_LIVE_SPEAKERS)
        ?.ifEmpty { if (fallbackHostId.isNotBlank()) listOf(fallbackHostId) else emptyList() }
        ?: if (isPrimaryHost) listOf(currentUserId) else listOfNotNull(fallbackHostId.ifBlank { null })

    // Keep each speaker's TextureViewRenderer alive across 1 -> 2 -> 3 -> 4 grid transitions
    // so moving a tile between Row slots never disposes/recreates the texture surface.
    val speakerSurfaceSlots = activeSpeakers.associateWith { speakerId ->
        remember(speakerId, isLocalSpeakerActive, hasLocalPermissions, webRtcManager) {
            movableContentOf {
                val isSelfSlot = speakerId == currentUserId && isLocalSpeakerActive
                if (isSelfSlot) {
                    if (hasLocalPermissions) {
                        AndroidView(
                            factory = { ctx ->
                                TextureViewRenderer(ctx).apply {
                                    setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                                    setEnableHardwareScaler(true)
                                    webRtcManager.attachLocalRenderer(this)
                                }
                            },
                            update = { renderer ->
                                webRtcManager.attachLocalRenderer(renderer)
                            },
                            onRelease = { renderer ->
                                webRtcManager.detachLocalRenderer(renderer)
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = vString(R.string.permission_camera_audio),
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(onClick = onRequestPermissions) {
                                Text(vString(R.string.grant_permissions))
                            }
                        }
                    }
                } else {
                    AndroidView(
                        factory = { ctx ->
                            TextureViewRenderer(ctx).apply {
                                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                                setEnableHardwareScaler(true)
                                webRtcManager.attachRemoteRenderer(speakerId, this)
                            }
                        },
                        update = { renderer ->
                            webRtcManager.attachRemoteRenderer(speakerId, renderer)
                        },
                        onRelease = { renderer ->
                            webRtcManager.detachRemoteRenderer(speakerId, renderer)
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }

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
                            val isAudioOnlyTile = !isHostTile && (stream?.isAudioOnlySpeaker(speakerId) == true)
                            val speakerName = stream?.speakerUsername(speakerId) ?: if (isSelf) "You" else "Host"
                            val speakerAvatar = stream?.speakerAvatar(speakerId).orEmpty()
                            val hasVideo = if (isAudioOnlyTile) false else if (isSelf) {
                                hasLocalPermissions && hasLocalVideo
                            } else {
                                speakerId in renderedVideoSpeakerIds
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(if (isSplit) RoundedCornerShape(10.dp) else RoundedCornerShape(0.dp))
                                    .then(
                                        if (isAudioOnlyTile || !hasVideo) Modifier.background(tokens.surface) else Modifier
                                    )
                                    .then(
                                        if (isSplit) {
                                            Modifier.border(
                                                width = 1.dp,
                                                color = if (isHostTile) tokens.primary.copy(alpha = 0.65f) else tokens.secondary.copy(alpha = 0.45f),
                                                shape = RoundedCornerShape(10.dp)
                                            )
                                        } else Modifier
                                    )
                                    .testTag("live_speaker_tile_$speakerId")
                            ) {
                                if (!isAudioOnlyTile) {
                                    speakerSurfaceSlots[speakerId]?.invoke()
                                }
                                if (isAudioOnlyTile) {
                                    Column(
                                        modifier = Modifier
                                            .align(Alignment.Center)
                                            .padding(12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.BottomEnd) {
                                            VyoraAvatar(
                                                avatarUrl = speakerAvatar,
                                                name = speakerName,
                                                size = if (isSplit) 50.dp else 70.dp,
                                                isLive = true
                                            )
                                            Surface(
                                                shape = CircleShape,
                                                color = EmeraldLive,
                                                modifier = Modifier.size(22.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Mic,
                                                        contentDescription = null,
                                                        tint = Color.Black,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = EmeraldLive.copy(alpha = 0.2f)
                                        ) {
                                            Text(
                                                text = vString(R.string.live_audio_callin_badge),
                                                color = EmeraldLive,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                } else if (!hasVideo && (!isSelf || hasLocalPermissions)) {
                                    val isAwaitingFirstFrame = !isSelf && isRemoteConnected && speakerId in remoteVideoSpeakerIds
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
                                        if (!isConnectionStalledOrFailed) {
                                            CircularProgressIndicator(
                                                color = tokens.secondary,
                                                modifier = Modifier.size(if (isSplit) 22.dp else 30.dp),
                                                strokeWidth = 2.5.dp
                                            )
                                        }
                                        Text(
                                            text = when {
                                                !isSelf && isConnectionStalledOrFailed -> vString(R.string.live_connection_failed)
                                                isAwaitingFirstFrame -> vString(R.string.live_waiting_host)
                                                else -> vString(R.string.live_connecting)
                                            },
                                            color = Color.White.copy(alpha = 0.85f),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                        if (!isSelf && isConnectionStalledOrFailed && !lastErrorReason.isNullOrBlank()) {
                                            Text(
                                                text = lastErrorReason.take(96),
                                                color = tokens.secondary.copy(alpha = 0.85f),
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (!isSelf && isConnectionStalledOrFailed && onRetryConnection != null) {
                                            OutlinedButton(
                                                onClick = onRetryConnection,
                                                modifier = Modifier.testTag("live_tile_retry_btn")
                                            ) {
                                                Text(
                                                    text = vString(R.string.live_reconnect_stream_btn),
                                                    color = tokens.secondary,
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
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
                                                color = when {
                                                    isHostTile -> tokens.tertiary
                                                    isAudioOnlyTile -> EmeraldLive
                                                    else -> tokens.secondary
                                                }
                                            ) {
                                                Text(
                                                    text = when {
                                                        isHostTile -> vString(R.string.live_host_badge)
                                                        isAudioOnlyTile -> vString(R.string.live_audio_callin_badge)
                                                        else -> vString(R.string.live_cohost_badge)
                                                    },
                                                    color = when {
                                                        isHostTile -> tokens.onTertiary
                                                        isAudioOnlyTile -> Color.Black
                                                        else -> tokens.onSecondary
                                                    },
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
                                                    tint = tokens.tertiary,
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
    onApproveSpeaker: (uid: String, username: String, asAudioOnly: Boolean) -> Unit,
    onDeclineSpeaker: (uid: String) -> Unit,
    onRemoveCoHost: (uid: String) -> Unit,
    onToggleAudioCallIns: (allowAudioCallIns: Boolean, hostAskingAudioInput: Boolean) -> Unit = { _, _ -> },
    onDismiss: () -> Unit
) {
    val tokens = VyoraTheme.tokens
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
                Icon(Icons.Filled.Group, contentDescription = null, tint = tokens.secondary)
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

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = vString(R.string.live_audio_callin_allow_toggle),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = stream.allowAudioCallIns,
                            onCheckedChange = { enabled ->
                                onToggleAudioCallIns(enabled, if (enabled) stream.hostAskingAudioInput else false)
                            },
                            modifier = Modifier.testTag("sheet_allow_audio_callin_switch")
                        )
                    }
                    Button(
                        enabled = stream.allowAudioCallIns,
                        onClick = {
                            onToggleAudioCallIns(true, !stream.hostAskingAudioInput)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (stream.hostAskingAudioInput) tokens.tertiary else EmeraldLive,
                            contentColor = if (stream.hostAskingAudioInput) tokens.onTertiary else Color.Black
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("sheet_ask_audio_callin_btn")
                    ) {
                        Icon(Icons.Filled.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (stream.hostAskingAudioInput) {
                                vString(R.string.live_audio_callin_stop_ask_btn)
                            } else {
                                vString(R.string.live_audio_callin_ask_btn)
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Text(
                text = vString(R.string.live_active_speakers_section, activeSpeakers.size),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = tokens.secondary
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
                                    text = when {
                                        isHostTile -> vString(R.string.live_host_badge)
                                        stream.isAudioOnlySpeaker(speakerId) -> vString(R.string.live_audio_callin_badge)
                                        else -> vString(R.string.live_cohost_badge)
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isHostTile) tokens.tertiary else EmeraldLive
                                )
                            }
                            if (!isHostTile) {
                                OutlinedButton(
                                    onClick = { onRemoveCoHost(speakerId) },
                                    modifier = Modifier.testTag("sheet_remove_cohost_$speakerId")
                                ) {
                                    Text(vString(R.string.live_remove_speaker_btn), color = tokens.tertiary)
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
                        val wantsAudio = stream.isAudioRequest(reqUid)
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
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "@$reqName",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (wantsAudio) vString(R.string.live_audio_callin_badge)
                                        else vString(R.string.live_cohost_badge),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (wantsAudio) EmeraldLive else tokens.secondary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                IconButton(
                                    onClick = { onDeclineSpeaker(reqUid) },
                                    modifier = Modifier.testTag("decline_speaker_req_$reqUid")
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = null, tint = tokens.tertiary)
                                }
                                Button(
                                    enabled = canAddMore,
                                    onClick = { onApproveSpeaker(reqUid, reqName, wantsAudio) },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive, contentColor = Color.Black),
                                    modifier = Modifier.testTag("approve_speaker_req_$reqUid")
                                ) {
                                    Icon(
                                        imageVector = if (wantsAudio) Icons.Filled.Mic else Icons.Filled.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (wantsAudio) {
                                            vString(R.string.live_audio_callin_approve_btn)
                                        } else {
                                            vString(R.string.live_approve_speaker_btn)
                                        },
                                        fontWeight = FontWeight.Bold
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
