package com.example.ui.messages

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import com.example.data.model.UserProfile
import com.example.data.model.VyoraChatPresence
import com.example.data.model.VyoraChatUserProfile
import com.example.data.model.VyoraPrivateMessage
import com.example.data.model.VyoraPublicRoomMessage

data class VyoraReplyDraft(
    val messageId: String,
    val senderId: String,
    val senderName: String,
    val previewText: String,
    val messageType: String = "text"
)

data class VyoraMentionCandidate(
    val userId: String,
    val displayName: String,
    val username: String = "",
    val avatarUrl: String = "",
    val isDeveloper: Boolean = false,
    val isOnline: Boolean = false,
    val isVerified: Boolean = false,
    val subtitle: String = ""
)

data class VyoraMentionTokenMatch(
    val query: String,
    val atStartIndex: Int,
    val tokenEndIndex: Int
)

data class VyoraResolvedMentions(
    val userIds: List<String>,
    val names: List<String>
)

data class VyoraInteractionItem(
    val messageId: String,
    val senderId: String,
    val senderName: String,
    val senderAvatarUrl: String,
    val text: String,
    val messageType: String,
    val replyToMessageId: String,
    val replyToSenderName: String,
    val replyToText: String,
    val mentionedUserIds: List<String>,
    val mentionedNames: List<String>,
    val likedBy: List<String>,
    val createdAtMs: Long
)

enum class VyoraInteractionTab {
    REPLIES,
    MENTIONS,
    LIKES
}

data class VyoraInteractionSummary(
    val replies: List<VyoraInteractionItem>,
    val mentions: List<VyoraInteractionItem>,
    val likes: List<VyoraInteractionItem>
) {
    val totalCount: Int
        get() = replies.size + mentions.size + likes.size
}

object VyoraChatInteractionHelper {
    const val DEVELOPER_MENTION_ID = "__vyora_developer__"
    const val DEVELOPER_DISPLAY_NAME_AR = "المبرمج"
    const val DEVELOPER_USERNAME = "developer"

    private val developerLookupAliases = setOf(
        "المبرمج",
        "مبرمج",
        "المطور",
        "developer",
        "dev",
        "omranyehya210",
        "mahmoudomran324",
        "admin"
    )

    fun previewTextForMessage(type: String, text: String, isArabic: Boolean = true): String {
        val cleanText = text.trim().replace('\n', ' ')
        return when (type) {
            "image" -> if (cleanText.isNotBlank()) "📷 $cleanText" else if (isArabic) "📷 صورة" else "📷 Photo"
            "video" -> if (cleanText.isNotBlank()) "🎬 $cleanText" else if (isArabic) "🎬 فيديو" else "🎬 Video"
            "audio" -> if (cleanText.isNotBlank()) "🎙️ $cleanText" else if (isArabic) "🎙️ رسالة صوتية" else "🎙️ Voice note"
            else -> cleanText
        }.take(160)
    }

    fun toReplyDraft(message: VyoraPublicRoomMessage, isArabic: Boolean = true): VyoraReplyDraft =
        VyoraReplyDraft(
            messageId = message.id,
            senderId = message.senderId,
            senderName = message.senderName.ifBlank { if (isArabic) "عضو فيورا" else "Member" },
            previewText = previewTextForMessage(message.type, message.text, isArabic),
            messageType = message.type
        )

    fun toReplyDraft(message: VyoraPrivateMessage, fallbackName: String, isArabic: Boolean = true): VyoraReplyDraft =
        VyoraReplyDraft(
            messageId = message.id,
            senderId = message.senderId,
            senderName = message.senderName.ifBlank { fallbackName }.ifBlank { if (isArabic) "عضو فيورا" else "Member" },
            previewText = previewTextForMessage(message.type, message.text, isArabic),
            messageType = message.type
        )

    fun findActiveMentionQuery(
        text: String,
        cursorIndex: Int = text.length
    ): VyoraMentionTokenMatch? {
        if (text.isEmpty()) return null
        val safeCursor = cursorIndex.coerceIn(0, text.length)
        val beforeCursor = text.substring(0, safeCursor)
        val atIdx = beforeCursor.lastIndexOf('@')
        if (atIdx < 0) return null
        if (atIdx > 0 && !beforeCursor[atIdx - 1].isWhitespace()) return null
        val afterAt = beforeCursor.substring(atIdx + 1)
        if (afterAt.any { it == '\n' || it == '\r' || it == '@' }) return null
        // Allow up to 1 space so multi-word Arabic names remain searchable, stop if more than 1 trailing space
        if (afterAt.count { it == ' ' } > 1) return null
        return VyoraMentionTokenMatch(
            query = afterAt,
            atStartIndex = atIdx,
            tokenEndIndex = safeCursor
        )
    }

    fun buildPublicMentionCandidates(
        presences: List<VyoraChatPresence>,
        publicMessages: List<VyoraPublicRoomMessage>,
        chatProfilesMap: Map<String, VyoraChatUserProfile>,
        activeUsersMap: Map<String, UserProfile>,
        currentUserId: String,
        isCurrentUserDeveloper: Boolean = false,
        isArabic: Boolean = true
    ): List<VyoraMentionCandidate> {
        val byId = linkedMapOf<String, VyoraMentionCandidate>()
        val onlineIds = presences.mapNotNull { it.resolvedUserId().ifBlank { null } }.toSet()

        fun isKnownDeveloperProfile(uid: String, displayName: String, username: String, rank: Int): Boolean {
            if (uid == currentUserId && isCurrentUserDeveloper) return true
            val unameLower = username.trim().lowercase()
            val nameLower = displayName.trim().lowercase()
            return unameLower in developerLookupAliases ||
                nameLower in developerLookupAliases ||
                rank >= 20
        }

        // Always include a dedicated Developer entry first so every user can mention the Developer anytime
        val matchedRealDev = presences.firstOrNull {
            isKnownDeveloperProfile(it.resolvedUserId(), it.displayName, it.username, 0)
        }?.let { p ->
            val uid = p.resolvedUserId()
            VyoraMentionCandidate(
                userId = uid,
                displayName = DEVELOPER_DISPLAY_NAME_AR,
                username = p.username.ifBlank { DEVELOPER_USERNAME },
                avatarUrl = p.avatarUrl,
                isDeveloper = true,
                isOnline = true,
                isVerified = true,
                subtitle = if (isArabic) "المبرمج • ${p.displayName}" else "Developer • ${p.displayName}"
            )
        } ?: VyoraMentionCandidate(
            userId = DEVELOPER_MENTION_ID,
            displayName = DEVELOPER_DISPLAY_NAME_AR,
            username = DEVELOPER_USERNAME,
            avatarUrl = "",
            isDeveloper = true,
            isOnline = isCurrentUserDeveloper,
            isVerified = true,
            subtitle = if (isArabic) "مبرمج التطبيق والدعم التقني" else "App Developer"
        )
        byId[matchedRealDev.userId] = matchedRealDev

        for (p in presences) {
            val uid = p.resolvedUserId()
            if (uid.isBlank() || uid == currentUserId) continue
            val cp = chatProfilesMap[uid]
            val up = activeUsersMap[uid]
            val name = cp?.name?.ifBlank { cp.pseudonym }
                ?: p.displayName.ifBlank { up?.displayName.orEmpty() }
                    .ifBlank { p.username }
                    .ifBlank { if (isArabic) "عضو فيورا" else "Member" }
            val username = p.username.ifBlank { up?.username.orEmpty() }
            val dev = isKnownDeveloperProfile(uid, name, username, cp?.rank ?: up?.vyoraRank ?: 1)
            byId.putIfAbsent(
                uid,
                VyoraMentionCandidate(
                    userId = uid,
                    displayName = name,
                    username = username,
                    avatarUrl = cp?.avatarUri?.ifBlank { p.avatarUrl } ?: p.avatarUrl.ifBlank { up?.avatarUrl.orEmpty() },
                    isDeveloper = dev,
                    isOnline = true,
                    isVerified = p.isVerified || up?.isVerified == true,
                    subtitle = if (isArabic) "متصل الآن في الدردشة" else "Online now"
                )
            )
        }

        for (msg in publicMessages.asReversed()) {
            val uid = msg.senderId.trim()
            if (uid.isBlank() || uid == currentUserId || byId.containsKey(uid)) continue
            val cp = chatProfilesMap[uid]
            val up = activeUsersMap[uid]
            val name = cp?.name?.ifBlank { cp.pseudonym }
                ?: msg.senderName.ifBlank { up?.displayName.orEmpty() }
                    .ifBlank { up?.username.orEmpty() }
                    .ifBlank { if (isArabic) "عضو فيورا" else "Member" }
            val username = up?.username.orEmpty()
            val dev = isKnownDeveloperProfile(uid, name, username, cp?.rank ?: up?.vyoraRank ?: 1)
            byId[uid] = VyoraMentionCandidate(
                userId = uid,
                displayName = name,
                username = username,
                avatarUrl = cp?.avatarUri?.ifBlank { msg.senderAvatarUrl }
                    ?: msg.senderAvatarUrl.ifBlank { up?.avatarUrl.orEmpty() },
                isDeveloper = dev,
                isOnline = uid in onlineIds,
                isVerified = up?.isVerified == true,
                subtitle = if (isArabic) "مشارك في الغرفة" else "Room participant"
            )
        }

        for ((uid, cp) in chatProfilesMap) {
            if (uid.isBlank() || uid == currentUserId || byId.containsKey(uid)) continue
            val up = activeUsersMap[uid]
            val name = cp.name.ifBlank { cp.pseudonym }
                .ifBlank { up?.displayName.orEmpty() }
                .ifBlank { if (isArabic) "عضو فيورا" else "Member" }
            val username = up?.username.orEmpty()
            val dev = isKnownDeveloperProfile(uid, name, username, cp.rank)
            byId[uid] = VyoraMentionCandidate(
                userId = uid,
                displayName = name,
                username = username,
                avatarUrl = cp.avatarUri.ifBlank { up?.avatarUrl.orEmpty() },
                isDeveloper = dev,
                isOnline = uid in onlineIds,
                isVerified = up?.isVerified == true,
                subtitle = if (isArabic) "عضو دردشة فيورا" else "Vyora Chat member"
            )
        }

        for (up in activeUsersMap.values) {
            val uid = up.resolvedUserId()
            if (uid.isBlank() || uid == currentUserId || up.isHiddenFromPlatform() || byId.containsKey(uid)) continue
            val name = up.displayName.ifBlank { up.username }.ifBlank { continue }
            val dev = isKnownDeveloperProfile(uid, name, up.username, up.vyoraRank)
            byId[uid] = VyoraMentionCandidate(
                userId = uid,
                displayName = name,
                username = up.username,
                avatarUrl = up.avatarUrl,
                isDeveloper = dev,
                isOnline = uid in onlineIds,
                isVerified = up.isVerified,
                subtitle = if (up.username.isNotBlank()) "@${up.username}" else ""
            )
        }

        return byId.values.toList()
    }

    fun buildPrivateMentionCandidates(
        peerId: String,
        peerName: String,
        peerAvatarUrl: String,
        selfId: String,
        selfName: String,
        selfAvatarUrl: String,
        presences: List<VyoraChatPresence>,
        chatProfilesMap: Map<String, VyoraChatUserProfile>,
        activeUsersMap: Map<String, UserProfile>,
        isCurrentUserDeveloper: Boolean = false,
        isArabic: Boolean = true
    ): List<VyoraMentionCandidate> {
        val byId = linkedMapOf<String, VyoraMentionCandidate>()
        val onlineIds = presences.mapNotNull { it.resolvedUserId().ifBlank { null } }.toSet()

        // Always include Developer first
        byId[DEVELOPER_MENTION_ID] = VyoraMentionCandidate(
            userId = DEVELOPER_MENTION_ID,
            displayName = DEVELOPER_DISPLAY_NAME_AR,
            username = DEVELOPER_USERNAME,
            avatarUrl = "",
            isDeveloper = true,
            isOnline = isCurrentUserDeveloper,
            isVerified = true,
            subtitle = if (isArabic) "مبرمج التطبيق والدعم التقني" else "App Developer"
        )

        if (peerId.isNotBlank()) {
            val peerUp = activeUsersMap[peerId]
            byId[peerId] = VyoraMentionCandidate(
                userId = peerId,
                displayName = peerName.ifBlank { if (isArabic) "الطرف الآخر" else "Peer" },
                username = peerUp?.username.orEmpty(),
                avatarUrl = peerAvatarUrl,
                isDeveloper = false,
                isOnline = peerId in onlineIds,
                isVerified = peerUp?.isVerified == true,
                subtitle = if (isArabic) "في هذه المحادثة الخاصة" else "In this private chat"
            )
        }

        if (selfId.isNotBlank() && selfId !in byId) {
            val selfUp = activeUsersMap[selfId]
            byId[selfId] = VyoraMentionCandidate(
                userId = selfId,
                displayName = selfName.ifBlank { if (isArabic) "أنت" else "You" },
                username = selfUp?.username.orEmpty(),
                avatarUrl = selfAvatarUrl,
                isDeveloper = isCurrentUserDeveloper,
                isOnline = true,
                isVerified = selfUp?.isVerified == true,
                subtitle = if (isArabic) "حسابك" else "You"
            )
        }

        for (p in presences) {
            val uid = p.resolvedUserId()
            if (uid.isBlank() || uid in byId) continue
            val cp = chatProfilesMap[uid]
            val up = activeUsersMap[uid]
            val name = cp?.name?.ifBlank { cp.pseudonym }
                ?: p.displayName.ifBlank { up?.displayName.orEmpty() }
                    .ifBlank { p.username }
                    .ifBlank { continue }
            byId[uid] = VyoraMentionCandidate(
                userId = uid,
                displayName = name,
                username = p.username.ifBlank { up?.username.orEmpty() },
                avatarUrl = cp?.avatarUri?.ifBlank { p.avatarUrl } ?: p.avatarUrl,
                isDeveloper = false,
                isOnline = true,
                isVerified = p.isVerified || up?.isVerified == true,
                subtitle = if (isArabic) "متصل في شات فيورا" else "Online in Vyora Chat"
            )
        }

        return byId.values.toList()
    }

    fun filterMentionCandidates(
        candidates: List<VyoraMentionCandidate>,
        query: String
    ): List<VyoraMentionCandidate> {
        val cleanQuery = query.trim().lowercase()
        val matching = if (cleanQuery.isBlank()) {
            candidates
        } else {
            candidates.filter { candidate ->
                candidate.displayName.lowercase().contains(cleanQuery) ||
                    candidate.username.lowercase().contains(cleanQuery) ||
                    candidate.subtitle.lowercase().contains(cleanQuery) ||
                    (candidate.isDeveloper && developerLookupAliases.any {
                        it.contains(cleanQuery) || cleanQuery.contains(it)
                    })
            }
        }
        return matching.sortedWith(
            compareByDescending<VyoraMentionCandidate> { it.isDeveloper }
                .thenByDescending { it.isOnline }
                .thenByDescending { it.displayName.lowercase().startsWith(cleanQuery) }
                .thenBy { it.displayName }
        ).take(12)
    }

    fun applyMentionCandidate(
        text: String,
        match: VyoraMentionTokenMatch,
        candidate: VyoraMentionCandidate
    ): String {
        val safeStart = match.atStartIndex.coerceIn(0, text.length)
        val safeEnd = match.tokenEndIndex.coerceIn(safeStart, text.length)
        val prefix = text.substring(0, safeStart)
        val suffix = text.substring(safeEnd)
        val insertion = "@${candidate.displayName.trim()} "
        val cleanSuffix = if (suffix.startsWith(" ")) suffix.drop(1) else suffix
        return prefix + insertion + cleanSuffix
    }

    fun resolveSentMentions(
        text: String,
        pendingMentions: Map<String, String>,
        candidates: List<VyoraMentionCandidate>
    ): VyoraResolvedMentions {
        if (text.isBlank()) return VyoraResolvedMentions(emptyList(), emptyList())
        val lowerText = text.lowercase()
        val ids = linkedSetOf<String>()
        val names = linkedSetOf<String>()

        for ((uid, name) in pendingMentions) {
            val cleanName = name.trim()
            if (cleanName.isNotBlank() && lowerText.contains("@${cleanName.lowercase()}")) {
                ids.add(uid)
                names.add(cleanName)
            }
        }

        for (candidate in candidates) {
            val cleanName = candidate.displayName.trim()
            val cleanUser = candidate.username.trim()
            val matchedByDisplay = cleanName.isNotBlank() && lowerText.contains("@${cleanName.lowercase()}")
            val matchedByUsername = cleanUser.isNotBlank() && lowerText.contains("@${cleanUser.lowercase()}")
            val matchedByDevAlias = candidate.isDeveloper && developerLookupAliases.any {
                lowerText.contains("@$it")
            }
            if (matchedByDisplay || matchedByUsername || matchedByDevAlias) {
                ids.add(candidate.userId)
                names.add(cleanName.ifBlank { cleanUser })
            }
        }

        // Also capture any free-form @handle mentions in text so interaction list never misses one
        Regex("@([\\p{L}0-9_\\.]+)").findAll(text).forEach { m ->
            val token = m.groupValues.getOrNull(1).orEmpty().trim()
            if (token.isNotBlank() && names.none { it.equals(token, ignoreCase = true) || it.startsWith(token, ignoreCase = true) }) {
                if (token.lowercase() in developerLookupAliases) {
                    ids.add(DEVELOPER_MENTION_ID)
                    names.add(DEVELOPER_DISPLAY_NAME_AR)
                } else {
                    names.add(token)
                }
            }
        }

        return VyoraResolvedMentions(
            userIds = ids.take(30),
            names = names.take(30)
        )
    }

    fun buildMentionAnnotatedString(
        text: String,
        mentionedNames: List<String>,
        mentionColor: Color,
        developerColor: Color = Color(0xFFFFB300)
    ): AnnotatedString {
        return buildAnnotatedString {
            append(text)
            if (text.isEmpty()) return@buildAnnotatedString
            val lower = text.lowercase()

            fun styleRange(start: Int, end: Int, isDev: Boolean) {
                if (start in 0 until end && end <= text.length) {
                    addStyle(
                        style = SpanStyle(
                            color = if (isDev) developerColor else mentionColor,
                            fontWeight = FontWeight.Bold
                        ),
                        start = start,
                        end = end
                    )
                }
            }

            // Explicit stored multi-word or exact mention names first
            for (rawName in mentionedNames) {
                val needle = "@${rawName.trim()}".lowercase()
                if (needle.length <= 1) continue
                val isDev = rawName.trim().lowercase() in developerLookupAliases
                var idx = lower.indexOf(needle)
                while (idx >= 0) {
                    styleRange(idx, idx + needle.length, isDev)
                    idx = lower.indexOf(needle, idx + needle.length)
                }
            }

            // Fallback regex for any @token including developer keywords
            Regex("@[\\p{L}0-9_\\.]+").findAll(text).forEach { match ->
                val tokenLower = match.value.removePrefix("@").lowercase()
                val isDev = tokenLower in developerLookupAliases
                styleRange(match.range.first, match.range.last + 1, isDev)
            }
        }
    }

    fun toggleLikeList(currentLikedBy: List<String>, uid: String): List<String> {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return currentLikedBy
        val distinct = currentLikedBy.filter { it.isNotBlank() }.distinct()
        return if (cleanUid in distinct) {
            distinct.filterNot { it == cleanUid }
        } else {
            distinct + cleanUid
        }
    }

    fun buildPublicInteractionSummary(
        messages: List<VyoraPublicRoomMessage>
    ): VyoraInteractionSummary {
        val items = messages.map { msg ->
            VyoraInteractionItem(
                messageId = msg.id,
                senderId = msg.senderId,
                senderName = msg.senderName,
                senderAvatarUrl = msg.senderAvatarUrl,
                text = msg.text,
                messageType = msg.type,
                replyToMessageId = msg.replyToMessageId,
                replyToSenderName = msg.replyToSenderName,
                replyToText = msg.replyToText,
                mentionedUserIds = msg.mentionedUserIds,
                mentionedNames = msg.mentionedNames,
                likedBy = msg.likedBy,
                createdAtMs = msg.createdAt?.toDate()?.time ?: 0L
            )
        }
        return summarizeItems(items)
    }

    fun buildPrivateInteractionSummary(
        messages: List<VyoraPrivateMessage>
    ): VyoraInteractionSummary {
        val items = messages.map { msg ->
            VyoraInteractionItem(
                messageId = msg.id,
                senderId = msg.senderId,
                senderName = msg.senderName,
                senderAvatarUrl = msg.senderAvatarUrl,
                text = msg.text,
                messageType = msg.type,
                replyToMessageId = msg.replyToMessageId,
                replyToSenderName = msg.replyToSenderName,
                replyToText = msg.replyToText,
                mentionedUserIds = msg.mentionedUserIds,
                mentionedNames = msg.mentionedNames,
                likedBy = msg.likedBy,
                createdAtMs = msg.createdAtMs.takeIf { it > 0L } ?: (msg.createdAt?.toDate()?.time ?: 0L)
            )
        }
        return summarizeItems(items)
    }

    private fun summarizeItems(items: List<VyoraInteractionItem>): VyoraInteractionSummary {
        val replies = items
            .filter { it.replyToMessageId.isNotBlank() || it.replyToText.isNotBlank() }
            .sortedByDescending { it.createdAtMs }

        val mentions = items
            .filter {
                it.mentionedUserIds.isNotEmpty() ||
                    it.mentionedNames.isNotEmpty() ||
                    Regex("@[\\p{L}0-9_\\.]+").containsMatchIn(it.text)
            }
            .sortedByDescending { it.createdAtMs }

        val likes = items
            .filter { it.likedBy.isNotEmpty() }
            .sortedWith(
                compareByDescending<VyoraInteractionItem> { it.likedBy.size }
                    .thenByDescending { it.createdAtMs }
            )

        return VyoraInteractionSummary(
            replies = replies,
            mentions = mentions,
            likes = likes
        )
    }
}
