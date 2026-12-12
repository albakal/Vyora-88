package com.example.ui.channels

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.LiveGift
import com.example.data.model.LiveStream
import com.example.data.model.VyoraChannel
import com.example.data.repository.LivePeerSignaling
import com.example.live.LiveSignalingCoordinator
import com.example.live.WebRtcConnectionState
import com.example.live.WebRtcLiveManager
import com.example.ui.VyoraAppViewModel
import com.example.ui.components.KeepScreenOnEffect
import com.example.ui.live.LiveMultiSpeakerGrid
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.VyoraLiveBadge
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.vString
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Embedded WebRTC LIVE player inside the exact VYORA TV channel screen frame.
 * Launches automatically when the channel broadcaster goes LIVE without needing
 * a manual "Watch Live" tap or navigating away, and returns automatically to the
 * scheduled programming when the broadcaster ends LIVE.
 */
@Composable
fun ChannelEmbeddedLivePlayerCard(
    channel: VyoraChannel,
    streamId: String,
    viewModel: VyoraAppViewModel,
    verifiedUserIds: Set<String>,
    isOwnerOrAdmin: Boolean = false,
    onEndBroadcast: () -> Unit = {},
    onOpenGiftSheet: () -> Unit = {},
    overlayContent: @Composable BoxScope.() -> Unit = {},
    bottomOverlayContent: @Composable BoxScope.() -> Unit = {},
    fullscreenBottomBanner: @Composable () -> Unit = {},
    onOpenInteractiveRoom: (streamId: String, isHost: Boolean) -> Unit
) {
    val context = LocalContext.current
    val tokens = VyoraTheme.tokens
    val scope = rememberCoroutineScope()
    val myUid = viewModel.currentUserId

    val stream by remember(streamId) { viewModel.observeLiveStream(streamId) }
        .collectAsStateWithLifecycle(initialValue = null)
    val liveGifts by remember(streamId) { viewModel.observeLiveGifts(streamId) }
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val isDisposed = remember(streamId) { AtomicBoolean(false) }
    var isMuted by remember(streamId) { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(false) }
    var bannerGift by remember(streamId) { mutableStateOf<LiveGift?>(null) }
    var lastGiftId by remember(streamId) { mutableStateOf<String?>(null) }
    var giftBaselineCaptured by remember(streamId) { mutableStateOf(false) }

    LaunchedEffect(liveGifts) {
        val latest = liveGifts.firstOrNull() ?: return@LaunchedEffect
        if (!giftBaselineCaptured) {
            giftBaselineCaptured = true
            lastGiftId = latest.id
            val ageSec = (System.currentTimeMillis() / 1000L) - (latest.createdAt?.seconds ?: 0L)
            if (ageSec <= 12L) {
                bannerGift = latest
                delay(3800L)
                if (bannerGift?.id == latest.id) bannerGift = null
            }
            return@LaunchedEffect
        }
        if (latest.id != lastGiftId) {
            lastGiftId = latest.id
            bannerGift = latest
            delay(3800L)
            if (bannerGift?.id == latest.id) bannerGift = null
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var isLifecycleActive by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isLifecycleActive = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isLifecycleActive = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val resolvedHostId = stream?.hostId?.ifBlank { channel.ownerUserId } ?: ""
    val isBroadcasterSelf = resolvedHostId.isNotBlank() && resolvedHostId == myUid
    val activeLifecycleRef by rememberUpdatedState(isLifecycleActive)
    val broadcasterSelfRef by rememberUpdatedState(isBroadcasterSelf)

    val webRtcManager = remember(streamId) {
        WebRtcLiveManager(
            context = context,
            isPrimaryHost = false,
            onLocalOfferReady = { peerDocId, nonce, sdp ->
                scope.launch { viewModel.publishLiveHostOffer(streamId, peerDocId, sdp, nonce) }
            },
            onLocalAnswerReady = { peerDocId, nonce, sdp ->
                scope.launch { viewModel.publishLiveViewerAnswer(streamId, peerDocId, sdp, nonce) }
            },
            onLocalIceCandidate = { peerDocId, fromBroadcaster, _, cand ->
                scope.launch { viewModel.appendLiveIceCandidate(streamId, peerDocId, fromBroadcaster, cand) }
            },
            onPeerConnectionFailed = { failedPeerId, isOutbound ->
                scope.launch {
                    if (!isOutbound && !isDisposed.get() && activeLifecycleRef && !broadcasterSelfRef) {
                        viewModel.removeLivePeerSlot(streamId, failedPeerId)
                        delay(500L)
                        val spkId = failedPeerId.substringBefore("__")
                        if (spkId.isNotBlank() && spkId != myUid && !isDisposed.get() && activeLifecycleRef && !broadcasterSelfRef) {
                            viewModel.ensureLiveSpeakerReceiverSlot(streamId, spkId, forceReset = true)
                        }
                    }
                }
            }
        )
    }

    val connState by webRtcManager.connectionState.collectAsStateWithLifecycle()
    val hasLocalVideo by webRtcManager.hasLocalVideo.collectAsStateWithLifecycle()
    val remoteVideoSpeakerIds by webRtcManager.remoteVideoSpeakerIds.collectAsStateWithLifecycle()
    val renderedVideoSpeakerIds by webRtcManager.renderedVideoSpeakerIds.collectAsStateWithLifecycle()
    val remoteAudioSpeakerIds by webRtcManager.remoteAudioSpeakerIds.collectAsStateWithLifecycle()

    val isLocalCoHost = !isBroadcasterSelf && !isOwnerOrAdmin && stream != null && myUid in stream!!.coHostIds
    val isLocalAudioOnly = isLocalCoHost && (stream?.isAudioOnlySpeaker(myUid) == true)
    val hasRequestedJoin = !isBroadcasterSelf && !isLocalCoHost && stream != null && myUid in (stream?.speakerRequestIds ?: emptyList())
    var localMicMuted by remember(streamId) { mutableStateOf(false) }

    var hasAudioPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasFullPerms by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
                hasAudioPerm
        )
    }
    val hasRequiredPerms = if (isLocalAudioOnly) hasAudioPerm else hasFullPerms

    val audioRequestLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasAudioPerm = granted
        if (granted) {
            viewModel.requestJoinLiveAsAudioCaller(streamId)
        } else {
            viewModel.showToast(context.getString(R.string.permission_audio_only))
        }
    }
    val coHostPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        val mic = res[Manifest.permission.RECORD_AUDIO] == true || hasAudioPerm
        val cam = res[Manifest.permission.CAMERA] == true
        hasAudioPerm = mic
        hasFullPerms = cam && mic
    }

    KeepScreenOnEffect(enabled = !isFullscreen && isLifecycleActive)

    var countedViewerPresence by remember(streamId) { mutableStateOf(false) }
    LaunchedEffect(streamId, stream, isBroadcasterSelf) {
        if (stream != null && !isBroadcasterSelf && !countedViewerPresence) {
            countedViewerPresence = true
            viewModel.joinOrLeaveLiveViewer(streamId, 1L)
        }
    }

    DisposableEffect(streamId) {
        onDispose {
            isDisposed.set(true)
            if (countedViewerPresence && !broadcasterSelfRef) {
                viewModel.joinOrLeaveLiveViewer(streamId, -1L)
                viewModel.removeAllInboundLivePeersForMe(streamId)
                viewModel.removeAllOutboundLivePeersForMe(streamId)
            }
            webRtcManager.release()
        }
    }

    LaunchedEffect(streamId, isLifecycleActive, isBroadcasterSelf, isLocalCoHost, isLocalAudioOnly, hasRequiredPerms) {
        if (isLifecycleActive && !isBroadcasterSelf && isLocalCoHost && hasRequiredPerms) {
            if (isLocalAudioOnly) {
                webRtcManager.startLocalAudioOnlyMedia()
            } else {
                webRtcManager.startLocalMedia()
            }
        } else {
            webRtcManager.stopLocalMediaForDemotion()
            if (!isBroadcasterSelf) {
                viewModel.removeAllOutboundLivePeersForMe(streamId)
            }
        }
    }

    LaunchedEffect(streamId, isLifecycleActive, isBroadcasterSelf, isLocalCoHost, hasRequiredPerms, myUid) {
        if (isLifecycleActive && !isBroadcasterSelf && isLocalCoHost && hasRequiredPerms) {
            viewModel.observeOutboundLivePeers(streamId, myUid).collect { outboundPeers ->
                val diff = LiveSignalingCoordinator.reconcileOutboundPeers(
                    myUid = myUid,
                    activeOutboundPeerIds = webRtcManager.snapshotOutboundPeerIds(),
                    snapshotPeers = outboundPeers
                )
                diff.departedPeerIds.forEach { departedPeerId ->
                    webRtcManager.removePeer(departedPeerId)
                }
                diff.peersNeedingOffer.forEach { peer ->
                    webRtcManager.createOfferForReceiver(peer.id, peer.sessionNonce)
                }
                diff.peersWithAnswer.forEach { peer ->
                    webRtcManager.applyReceiverAnswer(peer.id, peer.answerSdp, peer.sessionNonce)
                }
                diff.peersWithViewerIce.forEach { peer ->
                    webRtcManager.applyRemoteIceCandidates(peer.id, peer.parsedViewerCandidates(), peer.sessionNonce)
                }
            }
        }
    }

    // Wait for actual LiveStream doc so we know the real hostId (owner or producer) before creating peer slots.
    val activeSpeakerIds = remember(stream) {
        stream?.activeSpeakerIds(LiveStream.MAX_LIVE_SPEAKERS)
            ?.ifEmpty { listOfNotNull(stream?.hostId?.ifBlank { null }) }
            ?: emptyList()
    }

    val initializedEmbeddedSpeakers = remember(streamId, isLifecycleActive) { HashSet<String>() }
    LaunchedEffect(streamId, isLifecycleActive, isBroadcasterSelf, activeSpeakerIds, myUid) {
        if (!isLifecycleActive || isBroadcasterSelf) {
            activeSpeakerIds.forEach { spkId -> webRtcManager.removeSpeakerInboundConnections(spkId) }
            return@LaunchedEffect
        }
        activeSpeakerIds
            .filter { it.isNotBlank() && it != myUid }
            .forEach { spkId ->
                val firstForSession = initializedEmbeddedSpeakers.add(spkId)
                viewModel.ensureLiveSpeakerReceiverSlot(
                    streamId = streamId,
                    broadcasterId = spkId,
                    forceReset = firstForSession
                )
            }
    }

    val latestSpeakers by rememberUpdatedState(activeSpeakerIds)
    LaunchedEffect(streamId, isLifecycleActive, isBroadcasterSelf, myUid, stream?.hostId, channel.ownerUserId) {
        if (!isLifecycleActive || isBroadcasterSelf || stream == null) return@LaunchedEffect
        val defaultHost = stream?.hostId?.ifBlank { channel.ownerUserId } ?: channel.ownerUserId
        viewModel.observeInboundLivePeers(streamId, myUid).collect { inboundPeers ->
            val diff = LiveSignalingCoordinator.reconcileInboundPeers(
                myUid = myUid,
                defaultHostId = defaultHost,
                currentSpeakers = latestSpeakers,
                activeRemoteVideoSpeakerIds = webRtcManager.remoteVideoSpeakerIds.value,
                snapshotPeers = inboundPeers
            )
            diff.obsoletePeerIds.forEach { obsoleteId ->
                webRtcManager.removePeer(obsoleteId)
                viewModel.removeLivePeerSlot(streamId, obsoleteId)
            }
            diff.peersNeedingAnswer.forEach { peer ->
                webRtcManager.applySpeakerOfferAndCreateAnswer(
                    peerDocId = peer.id,
                    speakerId = peer.broadcasterId,
                    offerSdp = peer.offerSdp,
                    sessionNonce = peer.sessionNonce
                )
            }
            diff.peersWithHostIce.forEach { peer ->
                webRtcManager.applyRemoteIceCandidates(
                    peerDocId = peer.id,
                    candidates = peer.parsedHostCandidates(),
                    sessionNonce = peer.sessionNonce
                )
            }
            diff.staleSpeakersToClean.forEach { departedId ->
                webRtcManager.removeSpeakerInboundConnections(departedId)
            }
        }
    }

    val hasAnyRemoteMedia = renderedVideoSpeakerIds.isNotEmpty() ||
        remoteAudioSpeakerIds.isNotEmpty() ||
        (remoteVideoSpeakerIds.isNotEmpty() && connState == WebRtcConnectionState.CONNECTED)
    var isConnectingLong by remember(streamId, connState, hasAnyRemoteMedia) { mutableStateOf(false) }
    LaunchedEffect(streamId, isLifecycleActive, isBroadcasterSelf, activeSpeakerIds, connState, hasAnyRemoteMedia) {
        if (!isLifecycleActive || isBroadcasterSelf || activeSpeakerIds.none { it.isNotBlank() && it != myUid }) {
            isConnectingLong = false
            return@LaunchedEffect
        }
        if (!hasAnyRemoteMedia && connState != WebRtcConnectionState.CONNECTED) {
            var retries = 0
            while (retries < 3 && !isDisposed.get() && activeLifecycleRef && !broadcasterSelfRef) {
                delay(9_000L)
                if (isDisposed.get() || !activeLifecycleRef || broadcasterSelfRef) break
                val connectedNow = webRtcManager.connectionState.value == WebRtcConnectionState.CONNECTED ||
                    webRtcManager.renderedVideoSpeakerIds.value.isNotEmpty() ||
                    webRtcManager.remoteAudioSpeakerIds.value.isNotEmpty()
                if (connectedNow) break
                isConnectingLong = true
                retries++
                val remoteSpeakers = activeSpeakerIds.filter { it.isNotBlank() && it != myUid }
                remoteSpeakers.forEach { spkId -> webRtcManager.removeSpeakerInboundConnections(spkId) }
                remoteSpeakers.forEach { spkId ->
                    viewModel.ensureLiveSpeakerReceiverSlot(streamId, spkId, forceReset = true)
                }
            }
            isConnectingLong = webRtcManager.connectionState.value != WebRtcConnectionState.CONNECTED &&
                webRtcManager.renderedVideoSpeakerIds.value.isEmpty() &&
                webRtcManager.remoteAudioSpeakerIds.value.isEmpty()
        } else {
            isConnectingLong = false
        }
    }

    val reconnectEmbeddedLive: () -> Unit = {
        scope.launch {
            if (!isBroadcasterSelf) {
                isConnectingLong = false
                val remoteSpeakers = activeSpeakerIds.filter { it.isNotBlank() && it != myUid }
                remoteSpeakers.forEach { spkId -> webRtcManager.removeSpeakerInboundConnections(spkId) }
                viewModel.removeAllInboundLivePeersForMe(streamId)
                delay(300L)
                remoteSpeakers.forEach { spkId ->
                    if (!isDisposed.get() && activeLifecycleRef) {
                        viewModel.ensureLiveSpeakerReceiverSlot(streamId, spkId, forceReset = true)
                    }
                }
            }
        }
    }

    val isOwnerViewingOwnChannel = channel.ownerUserId == myUid
    val canActAsRoomHost = if (stream != null) isBroadcasterSelf else isOwnerViewingOwnChannel

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.3.dp, EmeraldLive.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("channel_embedded_live_player_card")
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.LiveTv,
                        contentDescription = null,
                        tint = EmeraldLive,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = stream?.title?.ifBlank { channel.name } ?: channel.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Visibility,
                                contentDescription = null,
                                tint = tokens.secondary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = vString(
                                    R.string.channels_viewers_count,
                                    (stream?.viewerCount ?: channel.viewerCount).coerceAtLeast(1L).toInt()
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.secondary
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    VyoraLiveBadge(label = vString(R.string.channels_live_badge))
                    if (isOwnerOrAdmin) {
                        IconButton(
                            onClick = onEndBroadcast,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("channel_embedded_live_end_btn")
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = CrimsonError.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.55f))
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = vString(R.string.end_live_btn),
                                    tint = CrimsonError,
                                    modifier = Modifier.padding(6.dp)
                                )
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(CHANNEL_PLAYER_INLINE_ASPECT_RATIO)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                if (isBroadcasterSelf) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Videocam,
                            contentDescription = null,
                            tint = EmeraldLive,
                            modifier = Modifier.size(34.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = vString(R.string.vyora_tv_host_broadcasting_active),
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = { onOpenInteractiveRoom(streamId, true) },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive, contentColor = Color.Black),
                            modifier = Modifier.testTag("channel_embedded_host_return_room_btn")
                        ) {
                            Text(
                                text = vString(R.string.vyora_tv_embedded_live_room_btn),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else {
                    if (!isFullscreen) {
                        LiveMultiSpeakerGrid(
                            stream = stream,
                            fallbackHostId = resolvedHostId.ifBlank { channel.ownerUserId },
                            currentUserId = myUid,
                            isPrimaryHost = false,
                            isLocalSpeakerActive = isLocalCoHost,
                            hasLocalPermissions = hasRequiredPerms,
                            hasLocalVideo = hasLocalVideo && !isLocalAudioOnly,
                            remoteVideoSpeakerIds = remoteVideoSpeakerIds,
                            renderedVideoSpeakerIds = renderedVideoSpeakerIds,
                            isRemoteConnected = connState == WebRtcConnectionState.CONNECTED,
                            isConnectionStalledOrFailed = connState == WebRtcConnectionState.FAILED || isConnectingLong,
                            onRetryConnection = reconnectEmbeddedLive,
                            verifiedUserIds = verifiedUserIds,
                            webRtcManager = webRtcManager,
                            onRemoveCoHost = { uid -> viewModel.removeLiveCoHost(streamId, uid) },
                            onRequestPermissions = {
                                if (isLocalAudioOnly) {
                                    coHostPermLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                                } else {
                                    coHostPermLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    if (connState == WebRtcConnectionState.FAILED || isConnectingLong) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Black.copy(alpha = 0.82f),
                            border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.55f)),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Warning,
                                        contentDescription = null,
                                        tint = AmberGold,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = vString(R.string.vyora_tv_stream_interrupted_notice),
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelMedium,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                OutlinedButton(
                                    onClick = reconnectEmbeddedLive,
                                    modifier = Modifier.testTag("channel_embedded_inline_retry_btn")
                                ) {
                                    Text(
                                        text = vString(R.string.live_reconnect_stream_btn),
                                        color = AmberGold,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    } else if (!hasAnyRemoteMedia) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.Black.copy(alpha = 0.6f)
                        ) {
                            Text(
                                text = vString(R.string.vyora_tv_embedded_live_connecting),
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = bannerGift != null,
                    enter = slideInVertically { -it } + fadeIn(),
                    exit = slideOutVertically { -it } + fadeOut(),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                ) {
                    bannerGift?.let { g ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = tokens.primary.copy(alpha = 0.92f),
                            border = BorderStroke(1.2.dp, AmberGold)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(text = g.giftEmoji, fontSize = 18.sp)
                                Text(
                                    text = vString(
                                        R.string.live_gift_received_banner,
                                        g.senderUsername,
                                        g.giftName,
                                        g.giftEmoji,
                                        g.pointsCost.toInt()
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.onPrimary,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                overlayContent()
                bottomOverlayContent()
            }

            if (stream?.hostAskingAudioInput == true && !isOwnerViewingOwnChannel && !isLocalCoHost && !hasRequestedJoin) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = EmeraldLive.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, EmeraldLive),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.RecordVoiceOver, contentDescription = null, tint = EmeraldLive, modifier = Modifier.size(18.dp))
                        Text(
                            text = vString(R.string.live_audio_callin_host_prompt_banner),
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldLive,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (!isOwnerViewingOwnChannel && stream != null) {
                val stageHasRoom = activeSpeakerIds.size < LiveStream.MAX_LIVE_SPEAKERS
                if (isLocalCoHost) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                val next = !localMicMuted
                                localMicMuted = next
                                webRtcManager.setMicMuted(next)
                            },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(
                                imageVector = if (localMicMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                                contentDescription = "Mic"
                            )
                        }
                        OutlinedButton(
                            onClick = { viewModel.removeLiveCoHost(streamId, myUid) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("channel_embedded_leave_callin_btn")
                        ) {
                            Text(vString(R.string.live_audio_callin_leave_btn), color = CrimsonError, fontWeight = FontWeight.Bold)
                        }
                    }
                } else if (hasRequestedJoin) {
                    OutlinedButton(
                        onClick = { viewModel.cancelLiveSpeakerRequest(streamId) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("channel_embedded_cancel_callin_btn")
                    ) {
                        Text(vString(R.string.live_audio_callin_requested_pending))
                    }
                } else if (stream!!.allowAudioCallIns && stageHasRoom) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (hasAudioPerm) viewModel.requestJoinLiveAsAudioCaller(streamId)
                                else audioRequestLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("channel_embedded_request_audio_callin_btn")
                        ) {
                            Icon(Icons.Filled.Mic, contentDescription = null, tint = EmeraldLive, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(vString(R.string.live_audio_callin_request_btn), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        Button(
                            onClick = {
                                if (hasFullPerms) viewModel.requestJoinLiveAsSpeaker(streamId)
                                else coHostPermLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive, contentColor = Color.Black),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("channel_embedded_request_video_callin_btn")
                        ) {
                            Icon(Icons.Filled.Videocam, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(vString(R.string.live_request_join_btn), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }

            // All controls neatly below the video container
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { onOpenInteractiveRoom(streamId, canActAsRoomHost) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldLive,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("channel_embedded_live_room_btn")
                ) {
                    Icon(Icons.Filled.LiveTv, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = vString(R.string.vyora_tv_embedded_live_room_btn),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!canActAsRoomHost) {
                    Button(
                        onClick = onOpenGiftSheet,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AmberGold,
                            contentColor = Color.Black
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("channel_embedded_live_gift_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CardGiftcard,
                            contentDescription = vString(R.string.channels_send_gift_btn),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        val next = !isMuted
                        isMuted = next
                        webRtcManager.setRemoteAudioMuted(next)
                    },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("channel_embedded_live_mute_btn")
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = if (isMuted) {
                            vString(R.string.channels_ext_stream_unmute)
                        } else {
                            vString(R.string.channels_ext_stream_mute)
                        }
                    )
                }

                OutlinedButton(
                    onClick = reconnectEmbeddedLive,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("channel_embedded_live_reconnect_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = vString(R.string.channels_quran_reconnect_btn)
                    )
                }

                IconButton(
                    onClick = { isFullscreen = true },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("channel_embedded_live_fullscreen_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Fullscreen,
                        contentDescription = vString(R.string.channels_ext_stream_fullscreen),
                        tint = tokens.primary
                    )
                }
            }
        }
    }

    if (isFullscreen) {
        Dialog(
            onDismissRequest = { isFullscreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            KeepScreenOnEffect(enabled = true)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                LiveMultiSpeakerGrid(
                    stream = stream,
                    fallbackHostId = resolvedHostId.ifBlank { channel.ownerUserId },
                    currentUserId = myUid,
                    isPrimaryHost = false,
                    isLocalSpeakerActive = isLocalCoHost,
                    hasLocalPermissions = hasRequiredPerms,
                    hasLocalVideo = hasLocalVideo && !isLocalAudioOnly,
                    remoteVideoSpeakerIds = remoteVideoSpeakerIds,
                    renderedVideoSpeakerIds = renderedVideoSpeakerIds,
                    isRemoteConnected = connState == WebRtcConnectionState.CONNECTED,
                    isConnectionStalledOrFailed = connState == WebRtcConnectionState.FAILED || isConnectingLong,
                    onRetryConnection = reconnectEmbeddedLive,
                    verifiedUserIds = verifiedUserIds,
                    webRtcManager = webRtcManager,
                    onRemoveCoHost = { uid -> viewModel.removeLiveCoHost(streamId, uid) },
                    onRequestPermissions = {
                        if (isLocalAudioOnly) {
                            coHostPermLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                        } else {
                            coHostPermLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
                overlayContent()
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        bottomOverlayContent()
                    }
                    fullscreenBottomBanner()
                }
                IconButton(
                    onClick = { isFullscreen = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                        .size(48.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Black.copy(alpha = 0.65f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloseFullscreen,
                            contentDescription = vString(R.string.back),
                            tint = Color.White,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
            }
        }
    }
}
