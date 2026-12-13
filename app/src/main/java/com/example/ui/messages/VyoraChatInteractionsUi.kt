package com.example.ui.messages

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.UserProfile
import com.example.data.model.VyoraChatUserProfile
import com.example.ui.components.VerifiedBlueBadge
import com.example.ui.components.VyoraAvatar
import com.example.ui.theme.vString
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val DevGoldBadgeBg = Color(0xFFFFF4D6)
private val DevGoldAccent = Color(0xFFB26A00)

@Composable
fun SwipeToReplyContainer(
    enabled: Boolean,
    onSwipeReply: () -> Unit,
    accentColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val offsetX = remember { Animatable(0f) }
    val maxOffsetPx = remember(density) { with(density) { 68.dp.toPx() } }
    val triggerThresholdPx = remember(density) { with(density) { 42.dp.toPx() } }
    var triggeredHaptic by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxWidth()) {
        val currentOffset = offsetX.value
        if (abs(currentOffset) > 6f) {
            val progress = (abs(currentOffset) / triggerThresholdPx).coerceIn(0f, 1f)
            val iconAlignment = if (currentOffset >= 0f) Alignment.CenterStart else Alignment.CenterEnd
            Box(
                modifier = Modifier
                    .align(iconAlignment)
                    .padding(horizontal = 14.dp)
                    .size(36.dp)
                    .alpha(progress)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = if (progress >= 1f) 0.92f else 0.35f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Reply,
                    contentDescription = vString(R.string.vyora_chat_reply_action),
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(currentOffset.roundToInt(), 0) }
                .then(
                    if (enabled) {
                        Modifier.pointerInput(Unit) {
                            detectHorizontalDragGestures(
                                onDragStart = { triggeredHaptic = false },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    val next = (offsetX.value + dragAmount).coerceIn(-maxOffsetPx, maxOffsetPx)
                                    if (!triggeredHaptic && abs(next) >= triggerThresholdPx) {
                                        triggeredHaptic = true
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                    scope.launch { offsetX.snapTo(next) }
                                },
                                onDragEnd = {
                                    val shouldTrigger = abs(offsetX.value) >= triggerThresholdPx
                                    scope.launch {
                                        offsetX.animateTo(0f, animationSpec = tween(180))
                                    }
                                    if (shouldTrigger) {
                                        onSwipeReply()
                                    }
                                },
                                onDragCancel = {
                                    scope.launch {
                                        offsetX.animateTo(0f, animationSpec = tween(180))
                                    }
                                }
                            )
                        }
                    } else Modifier
                )
        ) {
            content()
        }
    }
}

@Composable
fun VyoraReplyQuoteBox(
    senderName: String,
    previewText: String,
    accentColor: Color,
    backgroundColor: Color,
    titleColor: Color,
    bodyColor: Color,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = backgroundColor,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.25f)),
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(42.dp)
                    .background(accentColor)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
                Text(
                    text = senderName.ifBlank { "عضو فيورا" },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = previewText.ifBlank { "💬" },
                    style = MaterialTheme.typography.bodySmall,
                    color = bodyColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun VyoraActiveReplyBanner(
    draft: VyoraReplyDraft,
    accentColor: Color,
    backgroundColor: Color,
    inkColor: Color,
    mutedColor: Color,
    onCancel: () -> Unit,
    cancelTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = backgroundColor,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.3f)),
        shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Reply,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = vString(R.string.vyora_chat_replying_to, draft.senderName),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = draft.previewText.ifBlank { "💬" },
                    style = MaterialTheme.typography.bodySmall,
                    color = mutedColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onCancel,
                modifier = Modifier
                    .size(48.dp)
                    .testTag(cancelTag)
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = vString(R.string.vyora_chat_cancel_reply_cd),
                    tint = inkColor
                )
            }
        }
    }
}

@Composable
fun VyoraMentionPickerPanel(
    visible: Boolean,
    candidates: List<VyoraMentionCandidate>,
    accentColor: Color,
    cardBg: Color,
    borderColor: Color,
    inkColor: Color,
    mutedColor: Color,
    onSelect: (VyoraMentionCandidate) -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(visible = visible && candidates.isNotEmpty(), modifier = modifier) {
        Surface(
            color = cardBg,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, borderColor),
            shadowElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp)
                .testTag("vyora_mention_picker_panel")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(accentColor.copy(alpha = 0.08f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.AlternateEmail,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = vString(R.string.vyora_chat_mention_picker_title),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    )
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 190.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(candidates, key = { it.userId }) { candidate ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { onSelect(candidate) }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                .testTag("vyora_mention_candidate_${candidate.userId}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (candidate.isDeveloper) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(DevGoldBadgeBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Code,
                                        contentDescription = vString(R.string.vyora_chat_mention_developer_badge),
                                        tint = DevGoldAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else {
                                Box {
                                    VyoraAvatar(
                                        avatarUrl = candidate.avatarUrl,
                                        name = candidate.displayName,
                                        size = 34.dp
                                    )
                                    if (candidate.isOnline) {
                                        Box(
                                            modifier = Modifier
                                                .size(9.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFF00E676))
                                                .align(Alignment.BottomEnd)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = "@${candidate.displayName}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (candidate.isDeveloper) DevGoldAccent else inkColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (candidate.isDeveloper) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = DevGoldBadgeBg
                                        ) {
                                            Text(
                                                text = "👑 ${vString(R.string.vyora_chat_mention_developer_badge)}",
                                                color = DevGoldAccent,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                    } else if (candidate.isVerified) {
                                        VerifiedBlueBadge(size = 14.dp)
                                    }
                                }
                                if (candidate.subtitle.isNotBlank()) {
                                    Text(
                                        text = candidate.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = mutedColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VyoraChatInteractionsSheet(
    summary: VyoraInteractionSummary,
    initialTab: VyoraInteractionTab,
    currentUserId: String,
    chatProfilesMap: Map<String, VyoraChatUserProfile>,
    activeUsersMap: Map<String, UserProfile>,
    isPrivateTheme: Boolean,
    onJumpToMessage: (String) -> Unit,
    onToggleLike: (String) -> Unit,
    onReplyToItem: (VyoraInteractionItem) -> Unit,
    onDismiss: () -> Unit
) {
    val accent = if (isPrivateTheme) RedRosePrimary else Color(0xFFD81B60)
    val darkHeader = if (isPrivateTheme) RedRoseDark else Color(0xFFEC407A)
    val softBg = if (isPrivateTheme) RedRoseSoftBg else Color(0xFFFFFAFC)
    val cardBorder = if (isPrivateTheme) RedRoseCardBorder else Color(0xFFF3BBD0)
    val inkColor = if (isPrivateTheme) RedRoseInk else Color(0xFF3A1424)
    val mutedColor = if (isPrivateTheme) RedRoseMuted else Color(0xFF7B5263)

    var selectedTab by remember(initialTab) { mutableStateOf(initialTab) }

    val resolveLikerNames: (List<String>) -> String = { uids ->
        uids.mapNotNull { uid ->
            if (uid == currentUserId) {
                "أنت"
            } else {
                val cp = chatProfilesMap[uid]
                val up = activeUsersMap[uid]
                cp?.pseudonym?.ifBlank { cp.name }
                    ?: up?.displayName?.ifBlank { up.username }
                    ?: "عضو فيورا"
            }
        }.distinct().joinToString("، ")
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = softBg,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .testTag("vyora_interactions_sheet")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.horizontalGradient(listOf(darkHeader, accent)))
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "✨ ${vString(R.string.vyora_chat_interactions_title)}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("vyora_interactions_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = vString(R.string.vyora_chat_close_preview),
                            tint = Color.White
                        )
                    }
                }
            }

            TabRow(
                selectedTabIndex = selectedTab.ordinal,
                containerColor = Color.White,
                contentColor = accent,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab.ordinal]),
                        color = accent
                    )
                }
            ) {
                Tab(
                    selected = selectedTab == VyoraInteractionTab.REPLIES,
                    onClick = { selectedTab = VyoraInteractionTab.REPLIES },
                    text = {
                        Text(
                            text = vString(R.string.vyora_chat_interactions_tab_replies, summary.replies.size),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier.testTag("vyora_interactions_tab_replies")
                )
                Tab(
                    selected = selectedTab == VyoraInteractionTab.MENTIONS,
                    onClick = { selectedTab = VyoraInteractionTab.MENTIONS },
                    text = {
                        Text(
                            text = vString(R.string.vyora_chat_interactions_tab_mentions, summary.mentions.size),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier.testTag("vyora_interactions_tab_mentions")
                )
                Tab(
                    selected = selectedTab == VyoraInteractionTab.LIKES,
                    onClick = { selectedTab = VyoraInteractionTab.LIKES },
                    text = {
                        Text(
                            text = vString(R.string.vyora_chat_interactions_tab_likes, summary.likes.size),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier.testTag("vyora_interactions_tab_likes")
                )
            }

            val itemsToShow = when (selectedTab) {
                VyoraInteractionTab.REPLIES -> summary.replies
                VyoraInteractionTab.MENTIONS -> summary.mentions
                VyoraInteractionTab.LIKES -> summary.likes
            }

            if (itemsToShow.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = when (selectedTab) {
                            VyoraInteractionTab.REPLIES -> vString(R.string.vyora_chat_interactions_empty_replies)
                            VyoraInteractionTab.MENTIONS -> vString(R.string.vyora_chat_interactions_empty_mentions)
                            VyoraInteractionTab.LIKES -> vString(R.string.vyora_chat_interactions_empty_likes)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = mutedColor,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(itemsToShow, key = { "${selectedTab.name}_${it.messageId}" }) { item ->
                        val isLikedByMe = currentUserId in item.likedBy
                        val timeText = remember(item.createdAtMs) {
                            if (item.createdAtMs > 0L) {
                                SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(item.createdAtMs))
                            } else ""
                        }
                        val mentionsMe = currentUserId in item.mentionedUserIds
                        val mentionsDev = VyoraChatInteractionHelper.DEVELOPER_MENTION_ID in item.mentionedUserIds ||
                            item.mentionedNames.any { it.contains("المبرمج", ignoreCase = true) || it.contains("developer", ignoreCase = true) }

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, cardBorder),
                            shadowElevation = 1.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onJumpToMessage(item.messageId)
                                    onDismiss()
                                }
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    VyoraAvatar(
                                        avatarUrl = item.senderAvatarUrl,
                                        name = item.senderName.ifBlank { "عضو فيورا" },
                                        size = 34.dp
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = item.senderName.ifBlank { "عضو فيورا" },
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = inkColor,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (mentionsMe) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = accent.copy(alpha = 0.14f)
                                                ) {
                                                    Text(
                                                        text = vString(R.string.vyora_chat_interactions_mentioned_you),
                                                        color = accent,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                    )
                                                }
                                            }
                                            if (mentionsDev) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = DevGoldBadgeBg
                                                ) {
                                                    Text(
                                                        text = "@${vString(R.string.vyora_chat_mention_developer_badge)}",
                                                        color = DevGoldAccent,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                    )
                                                }
                                            }
                                        }
                                        if (timeText.isNotBlank()) {
                                            Text(
                                                text = timeText,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = mutedColor
                                            )
                                        }
                                    }
                                }

                                if (item.replyToMessageId.isNotBlank() || item.replyToText.isNotBlank()) {
                                    VyoraReplyQuoteBox(
                                        senderName = item.replyToSenderName,
                                        previewText = item.replyToText,
                                        accentColor = accent,
                                        backgroundColor = softBg,
                                        titleColor = accent,
                                        bodyColor = mutedColor
                                    )
                                }

                                Text(
                                    text = VyoraChatInteractionHelper.buildMentionAnnotatedString(
                                        text = VyoraChatInteractionHelper.previewTextForMessage(
                                            type = item.messageType,
                                            text = item.text
                                        ),
                                        mentionedNames = item.mentionedNames,
                                        mentionColor = accent,
                                        developerColor = DevGoldAccent
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = inkColor
                                )

                                if (item.likedBy.isNotEmpty()) {
                                    Text(
                                        text = vString(
                                            R.string.vyora_chat_interactions_liked_by,
                                            resolveLikerNames(item.likedBy)
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accent,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                HorizontalDivider(color = cardBorder.copy(alpha = 0.4f))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = { onToggleLike(item.messageId) },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isLikedByMe) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                                contentDescription = if (isLikedByMe) {
                                                    vString(R.string.vyora_chat_unlike_cd)
                                                } else {
                                                    vString(R.string.vyora_chat_like_cd)
                                                },
                                                tint = if (isLikedByMe) accent else mutedColor,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        if (item.likedBy.isNotEmpty()) {
                                            Text(
                                                text = vString(R.string.vyora_chat_likes_count, item.likedBy.size),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = mutedColor
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                onReplyToItem(item)
                                                onDismiss()
                                            },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Reply,
                                                contentDescription = vString(R.string.vyora_chat_reply_action),
                                                tint = accent,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }

                                    TextButton(
                                        onClick = {
                                            onJumpToMessage(item.messageId)
                                            onDismiss()
                                        }
                                    ) {
                                        Text(
                                            text = vString(R.string.vyora_chat_interactions_jump),
                                            color = accent,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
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
