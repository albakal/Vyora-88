package com.example.ui.live

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.LiveBattle
import com.example.data.model.LiveBattleInvite
import com.example.data.model.LiveStream
import com.example.data.model.UserProfile
import com.example.data.model.formatVideoDurationMs
import com.example.ui.components.VyoraAvatar
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.VyoraTheme
import com.example.ui.theme.vString
import kotlinx.coroutines.delay

private val PkBlue = Color(0xFF2563EB)
private val PkCrimson = Color(0xFFE11D48)
private val PkGold = Color(0xFFFFD700)

@Composable
fun PkBattleScoreBanner(
    battle: LiveBattle,
    remainingSec: Long,
    displayScore1: Long,
    displayScore2: Long,
    displayTaps1: Long,
    displayTaps2: Long,
    isHost: Boolean,
    onEndEarly: () -> Unit,
    modifier: Modifier = Modifier
) {
    val total = (displayScore1 + displayScore2).coerceAtLeast(1L)
    val targetRatio = if (displayScore1 == 0L && displayScore2 == 0L) {
        0.5f
    } else {
        (displayScore1.toFloat() / total.toFloat()).coerceIn(0.08f, 0.92f)
    }
    val animatedRatio by animateFloatAsState(
        targetValue = targetRatio,
        animationSpec = spring(stiffness = 380f),
        label = "pk_score_ratio"
    )
    val isUrgent = remainingSec in 1L..10L

    Surface(
        color = Color.Black.copy(alpha = 0.78f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.5.dp, if (isUrgent) PkCrimson else PkGold.copy(alpha = 0.85f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("pk_battle_score_banner")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Host 1 (Blue Team)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    VyoraAvatar(
                        avatarUrl = battle.host1AvatarUrl,
                        name = battle.host1Username.ifBlank { "Host 1" },
                        size = 32.dp
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = "@${battle.host1Username.ifBlank { "Host 1" }}",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = displayScore1.toString(),
                            color = PkGold,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = vString(R.string.pk_battle_taps_and_gifts, displayTaps1.toString(), battle.giftsScore1.toString()),
                            color = Color.White.copy(alpha = 0.75f),
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp
                        )
                    }
                }

                // Center Timer + VS Pill
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(horizontal = 6.dp)
                ) {
                    Surface(
                        color = if (remainingSec <= 0L) Color(0xFF475569) else if (isUrgent) PkCrimson else Color(0xFFDC2626),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Timer,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = formatVideoDurationMs(remainingSec * 1000L),
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.testTag("pk_battle_timer_text")
                            )
                        }
                    }
                    if (isHost && remainingSec > 0L) {
                        Text(
                            text = vString(R.string.pk_battle_end_now_btn),
                            color = Color.White.copy(alpha = 0.72f),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier
                                .clickable { onEndEarly() }
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                                .testTag("pk_battle_end_early_btn")
                        )
                    }
                }

                // Host 2 (Red/Magenta Team)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                        modifier = Modifier.padding(end = 6.dp)
                    ) {
                        Text(
                            text = "@${battle.host2Username.ifBlank { "Challenger" }}",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = displayScore2.toString(),
                            color = PkGold,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = vString(R.string.pk_battle_taps_and_gifts, displayTaps2.toString(), battle.giftsScore2.toString()),
                            color = Color.White.copy(alpha = 0.75f),
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp
                        )
                    }
                    VyoraAvatar(
                        avatarUrl = battle.host2AvatarUrl,
                        name = battle.host2Username.ifBlank { "Challenger" },
                        size = 32.dp
                    )
                }
            }

            // Dual Tug-of-War Animated Score Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(9.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color.White.copy(alpha = 0.14f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .weight(animatedRatio)
                        .background(Brush.horizontalGradient(listOf(PkBlue, Color(0xFF38BDF8))))
                )
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .weight(1f - animatedRatio)
                        .background(Brush.horizontalGradient(listOf(Color(0xFFFB7185), PkCrimson)))
                )
            }
        }
    }
}

@Composable
fun PkBattleTapDock(
    battle: LiveBattle,
    isParticipantLockedSide: Boolean,
    supportHost1: Boolean,
    onSelectSupportSide: (Boolean) -> Unit,
    onTap: (isHost1: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var comboCount by remember(battle.id) { mutableIntStateOf(0) }
    var lastComboAtMs by remember(battle.id) { mutableLongStateOf(0L) }
    var pressedBounce by remember(battle.id) { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (pressedBounce) 0.88f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 700f),
        label = "pk_tap_bounce"
    )

    LaunchedEffect(lastComboAtMs) {
        if (comboCount > 0) {
            delay(1400L)
            comboCount = 0
        }
    }

    LaunchedEffect(pressedBounce) {
        if (pressedBounce) {
            delay(90L)
            pressedBounce = false
        }
    }

    Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
    ) {
        if (!isParticipantLockedSide) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.Black.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (supportHost1) PkBlue else Color.Transparent,
                        modifier = Modifier
                            .clickable { onSelectSupportSide(true) }
                            .testTag("pk_support_host1_btn")
                    ) {
                        Text(
                            text = battle.host1Username.ifBlank { "1" }.take(10),
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (!supportHost1) PkCrimson else Color.Transparent,
                        modifier = Modifier
                            .clickable { onSelectSupportSide(false) }
                            .testTag("pk_support_host2_btn")
                    ) {
                        Text(
                            text = battle.host2Username.ifBlank { "2" }.take(10),
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = comboCount > 0,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut()
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = (if (supportHost1) PkBlue else PkCrimson).copy(alpha = 0.92f)
            ) {
                Text(
                    text = "+$comboCount 👆",
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        Surface(
            shape = CircleShape,
            color = Color.Transparent,
            shadowElevation = 6.dp,
            modifier = Modifier
                .size(74.dp)
                .scale(scale)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        if (supportHost1) listOf(Color(0xFF38BDF8), PkBlue)
                        else listOf(PkGold, PkCrimson)
                    )
                )
                .border(2.dp, Color.White, CircleShape)
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    pressedBounce = true
                    comboCount += 1
                    lastComboAtMs = System.currentTimeMillis()
                    onTap(supportHost1)
                }
                .testTag("battle_tap_btn")
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                Text(text = "👆", fontSize = 24.sp)
                Text(
                    text = vString(R.string.pk_battle_tap_btn),
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

@Composable
fun PkBattleResultOverlay(
    battle: LiveBattle,
    displayScore1: Long,
    displayScore2: Long,
    isHost: Boolean,
    onRematch: () -> Unit,
    onClose: () -> Unit
) {
    val isDraw = displayScore1 == displayScore2
    val winnerIsHost1 = displayScore1 > displayScore2
    val winnerName = if (winnerIsHost1) battle.host1Username.ifBlank { "Host 1" } else battle.host2Username.ifBlank { "Challenger" }
    val winnerAvatar = if (winnerIsHost1) battle.host1AvatarUrl else battle.host2AvatarUrl

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f))
            .testTag("pk_battle_result_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = Color(0xFF0F172A),
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(2.dp, PkGold),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp)
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.EmojiEvents,
                    contentDescription = null,
                    tint = PkGold,
                    modifier = Modifier.size(44.dp)
                )
                Text(
                    text = vString(R.string.pk_battle_ended_title),
                    color = PkGold,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold
                )
                if (!isDraw) {
                    VyoraAvatar(
                        avatarUrl = winnerAvatar,
                        name = winnerName,
                        size = 56.dp,
                        isLive = true
                    )
                    Text(
                        text = vString(R.string.pk_battle_winner_label, winnerName),
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Text(
                        text = vString(R.string.pk_battle_draw_label),
                        color = EmeraldLive,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White.copy(alpha = 0.08f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(horizontalAlignment = Alignment.Start) {
                            Text(
                                text = "@${battle.host1Username.ifBlank { "Host 1" }}",
                                color = Color(0xFF60A5FA),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "$displayScore1 pts",
                                color = Color.White,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "VS",
                            color = PkGold,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "@${battle.host2Username.ifBlank { "Challenger" }}",
                                color = Color(0xFFFB7185),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "$displayScore2 pts",
                                color = Color.White,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (isHost) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onClose,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("pk_result_close_btn")
                        ) {
                            Text(vString(R.string.pk_battle_close_btn), color = Color.White)
                        }
                        Button(
                            onClick = onRematch,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PkGold,
                                contentColor = Color.Black
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("pk_result_rematch_btn")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(vString(R.string.pk_battle_rematch_btn), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun IncomingPkInviteBanner(
    invite: LiveBattleInvite,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF0F172A).copy(alpha = 0.96f),
        border = BorderStroke(1.5.dp, PkGold),
        tonalElevation = 6.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("pk_incoming_invite_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            VyoraAvatar(
                avatarUrl = invite.fromHostAvatarUrl,
                name = invite.fromHostUsername,
                size = 42.dp,
                isLive = true
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = vString(R.string.pk_battle_incoming_title),
                    color = PkGold,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = vString(
                        R.string.pk_battle_incoming_body,
                        invite.fromHostUsername,
                        formatVideoDurationMs(invite.durationSec * 1000L)
                    ),
                    color = Color.White,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onDecline,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("pk_invite_decline_btn")
            ) {
                Icon(Icons.Filled.Close, contentDescription = vString(R.string.pk_battle_decline_btn), tint = PkCrimson)
            }
            Button(
                onClick = onAccept,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive, contentColor = Color.Black),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                    .heightIn(min = 42.dp)
                    .testTag("pk_invite_accept_btn")
            ) {
                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(vString(R.string.pk_battle_accept_btn), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PkBattleSetupSheet(
    currentStream: LiveStream,
    currentUserId: String,
    activeLiveStreams: List<LiveStream>,
    activeUsers: List<UserProfile>,
    onStartImmediateBattle: (host2Id: String, host2Username: String, host2AvatarUrl: String, durationSec: Long) -> Unit,
    onSendBattleInvite: (toUserId: String, toUsername: String, toAvatarUrl: String, toStreamId: String, durationSec: Long) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = VyoraTheme.tokens
    var selectedDurationSec by remember { mutableLongStateOf(LiveBattle.DEFAULT_DURATION_SEC) }
    val audienceChallengerLabel = vString(R.string.pk_battle_instant_audience_name)

    val otherLiveStreams = remember(activeLiveStreams, currentStream.id, currentUserId) {
        activeLiveStreams.filter { it.id != currentStream.id && it.hostId != currentUserId && it.isActive }
    }
    val coHosts = remember(currentStream.coHostIds) {
        currentStream.coHostIds.filter { it.isNotBlank() && it != currentUserId }
    }
    val invitableCreators = remember(activeUsers, currentUserId, coHosts, otherLiveStreams) {
        val liveHostIds = otherLiveStreams.map { it.hostId }.toSet()
        activeUsers.filter { user ->
            val uid = user.resolvedUserId()
            uid.isNotBlank() && uid != currentUserId && uid !in coHosts && uid !in liveHostIds && !user.isHiddenFromPlatform()
        }.take(20)
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("pk_battle_setup_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Bolt, contentDescription = null, tint = PkGold)
                    Text(
                        text = vString(R.string.pk_battle_start_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = vString(R.string.dismiss))
                }
            }

            // Duration Selector Chips (1m / 3m / 5m)
            Text(
                text = vString(R.string.pk_battle_duration_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    60L to vString(R.string.pk_battle_duration_1m),
                    180L to vString(R.string.pk_battle_duration_3m),
                    300L to vString(R.string.pk_battle_duration_5m)
                ).forEach { (sec, label) ->
                    val selected = selectedDurationSec == sec
                    FilterChip(
                        selected = selected,
                        onClick = { selectedDurationSec = sec },
                        label = { Text(label, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PkCrimson,
                            selectedLabelColor = Color.White
                        ),
                        modifier = Modifier.testTag("pk_duration_chip_$sec")
                    )
                }
            }

            // Instant Battle / Random Match Actions (Always available!)
            Button(
                onClick = {
                    val randomLive = otherLiveStreams.firstOrNull()
                    if (randomLive != null) {
                        onSendBattleInvite(
                            randomLive.hostId,
                            randomLive.hostUsername,
                            randomLive.hostAvatarUrl,
                            randomLive.id,
                            selectedDurationSec
                        )
                        onDismiss()
                    } else {
                        onStartImmediateBattle(
                            LiveBattle.AUDIENCE_CHALLENGER_ID,
                            audienceChallengerLabel,
                            "",
                            selectedDurationSec
                        )
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = PkCrimson,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("pk_random_or_instant_btn")
            ) {
                Icon(
                    imageVector = if (otherLiveStreams.isNotEmpty()) Icons.Filled.Shuffle else Icons.Filled.Bolt,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (otherLiveStreams.isNotEmpty()) {
                        vString(R.string.pk_battle_random_match_btn)
                    } else {
                        vString(R.string.pk_battle_instant_audience_btn)
                    },
                    fontWeight = FontWeight.Bold
                )
            }

            if (otherLiveStreams.isNotEmpty()) {
                OutlinedButton(
                    onClick = {
                        onStartImmediateBattle(
                            LiveBattle.AUDIENCE_CHALLENGER_ID,
                            audienceChallengerLabel,
                            "",
                            selectedDurationSec
                        )
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .testTag("pk_instant_challenger_btn")
                ) {
                    Text(vString(R.string.pk_battle_instant_audience_btn), fontWeight = FontWeight.SemiBold)
                }
            }

            HorizontalDivider()

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (coHosts.isNotEmpty()) {
                    item {
                        Text(
                            text = vString(R.string.pk_battle_section_cohosts),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = tokens.secondary
                        )
                    }
                    items(coHosts, key = { "co_$it" }) { coId ->
                        val coName = currentStream.coHostNames[coId].orEmpty().ifBlank { "Guest" }
                        val coAvatar = currentStream.coHostAvatars[coId].orEmpty()
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                VyoraAvatar(avatarUrl = coAvatar, name = coName, size = 40.dp, isLive = true)
                                Text(
                                    text = "@$coName",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = {
                                        onStartImmediateBattle(coId, coName, coAvatar, selectedDurationSec)
                                        onDismiss()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = PkCrimson, contentColor = Color.White),
                                    modifier = Modifier.testTag("pk_start_cohost_$coId")
                                ) {
                                    Text(vString(R.string.pk_battle_start_now_btn), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                if (otherLiveStreams.isNotEmpty()) {
                    item {
                        Text(
                            text = vString(R.string.pk_battle_section_live_hosts),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldLive
                        )
                    }
                    items(otherLiveStreams, key = { "live_${it.id}" }) { hostStream ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                VyoraAvatar(
                                    avatarUrl = hostStream.hostAvatarUrl,
                                    name = hostStream.hostUsername,
                                    size = 40.dp,
                                    isLive = true
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "@${hostStream.hostUsername}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = vString(R.string.live_viewers, hostStream.viewerCount.toInt()),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Button(
                                    onClick = {
                                        onSendBattleInvite(
                                            hostStream.hostId,
                                            hostStream.hostUsername,
                                            hostStream.hostAvatarUrl,
                                            hostStream.id,
                                            selectedDurationSec
                                        )
                                        onDismiss()
                                    },
                                    modifier = Modifier.testTag("pk_invite_live_host_${hostStream.hostId}")
                                ) {
                                    Text(vString(R.string.pk_battle_invite_btn), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                if (invitableCreators.isNotEmpty()) {
                    item {
                        Text(
                            text = vString(R.string.pk_battle_section_viewers),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    items(invitableCreators, key = { "usr_${it.resolvedUserId()}" }) { candidate ->
                        val uid = candidate.resolvedUserId()
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                VyoraAvatar(avatarUrl = candidate.avatarUrl, name = candidate.username, size = 36.dp)
                                Text(
                                    text = "@${candidate.username.ifBlank { candidate.displayName }}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                OutlinedButton(
                                    onClick = {
                                        onSendBattleInvite(
                                            uid,
                                            candidate.username.ifBlank { candidate.displayName },
                                            candidate.avatarUrl,
                                            "",
                                            selectedDurationSec
                                        )
                                        onDismiss()
                                    },
                                    modifier = Modifier.testTag("pk_invite_user_$uid")
                                ) {
                                    Text(vString(R.string.pk_battle_invite_btn))
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
