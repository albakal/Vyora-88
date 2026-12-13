package com.example

import androidx.compose.ui.graphics.Color
import com.example.data.model.UserProfile
import com.example.data.model.VyoraChatPresence
import com.example.data.model.VyoraChatUserProfile
import com.example.data.model.VyoraPrivateMessage
import com.example.data.model.VyoraPublicRoomMessage
import com.example.ui.messages.VyoraChatInteractionHelper
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class VyoraChatInteractionsTest {

    @Test
    fun activeMentionQueryDetectsValidAtTokensAndIgnoresEmails() {
        val bareAt = VyoraChatInteractionHelper.findActiveMentionQuery("@")
        assertNotNull(bareAt)
        assertEquals("", bareAt!!.query)
        assertEquals(0, bareAt.atStartIndex)

        val devQuery = VyoraChatInteractionHelper.findActiveMentionQuery("مرحبا @المبر")
        assertNotNull(devQuery)
        assertEquals("المبر", devQuery!!.query)
        assertEquals(6, devQuery.atStartIndex)

        val twoWordQuery = VyoraChatInteractionHelper.findActiveMentionQuery("أهلا @أحمد محم")
        assertNotNull(twoWordQuery)
        assertEquals("أحمد محم", twoWordQuery!!.query)

        // Email address should not trigger mention autocomplete
        assertNull(VyoraChatInteractionHelper.findActiveMentionQuery("user@example.com"))
        // Completed sentence with multiple spaces stops matching old mention
        assertNull(VyoraChatInteractionHelper.findActiveMentionQuery("@alice hello world"))
    }

    @Test
    fun publicAndPrivateMentionCandidatesAlwaysIncludeDeveloperAndMembers() {
        val presences = listOf(
            VyoraChatPresence(
                id = "u_sara",
                userId = "u_sara",
                displayName = "سارة علي",
                username = "sara_ali",
                isVerified = true
            )
        )
        val publicMessages = listOf(
            VyoraPublicRoomMessage(
                id = "m1",
                roomId = "room_general",
                senderId = "u_omar",
                senderName = "عمر",
                text = "السلام عليكم"
            )
        )
        val profiles = mapOf(
            "u_omar" to VyoraChatUserProfile(
                id = "u_omar",
                userId = "u_omar",
                name = "عمر",
                pseudonym = "عمر المميز",
                rank = 12
            )
        )
        val activeUsers = mapOf(
            "u_sara" to UserProfile(id = "u_sara", displayName = "سارة علي", username = "sara_ali", isVerified = true),
            "u_omar" to UserProfile(id = "u_omar", displayName = "عمر", username = "omar_v")
        )

        val publicCandidates = VyoraChatInteractionHelper.buildPublicMentionCandidates(
            presences = presences,
            publicMessages = publicMessages,
            chatProfilesMap = profiles,
            activeUsersMap = activeUsers,
            currentUserId = "me_1",
            isCurrentUserDeveloper = false,
            isArabic = true
        )

        val devCandidate = publicCandidates.firstOrNull { it.isDeveloper }
        assertNotNull(devCandidate)
        assertEquals(VyoraChatInteractionHelper.DEVELOPER_DISPLAY_NAME_AR, devCandidate!!.displayName)
        assertTrue(publicCandidates.any { it.userId == "u_sara" && it.isOnline })
        assertTrue(publicCandidates.any { it.userId == "u_omar" && it.displayName == "عمر المميز" })
        assertFalse(publicCandidates.any { it.userId == "me_1" })

        val filteredForDev = VyoraChatInteractionHelper.filterMentionCandidates(publicCandidates, "مبرمج")
        assertTrue(filteredForDev.isNotEmpty())
        assertTrue(filteredForDev.first().isDeveloper)

        val privateCandidates = VyoraChatInteractionHelper.buildPrivateMentionCandidates(
            peerId = "peer_9",
            peerName = "ليلى",
            peerAvatarUrl = "",
            selfId = "me_1",
            selfName = "أنا",
            selfAvatarUrl = "",
            presences = presences,
            chatProfilesMap = profiles,
            activeUsersMap = activeUsers,
            isCurrentUserDeveloper = false,
            isArabic = true
        )
        assertTrue(privateCandidates.any { it.isDeveloper })
        assertTrue(privateCandidates.any { it.userId == "peer_9" && it.displayName == "ليلى" })
    }

    @Test
    fun applyingAndResolvingMentionsHandlesDeveloperAndArabicNames() {
        val candidate = VyoraChatInteractionHelper.filterMentionCandidates(
            candidates = VyoraChatInteractionHelper.buildPrivateMentionCandidates(
                peerId = "peer_9",
                peerName = "ليلى",
                peerAvatarUrl = "",
                selfId = "me_1",
                selfName = "أنا",
                selfAvatarUrl = "",
                presences = emptyList(),
                chatProfilesMap = emptyMap(),
                activeUsersMap = emptyMap(),
                isArabic = true
            ),
            query = "المبر"
        ).first()

        val initialText = "شكرا @المبر"
        val tokenMatch = VyoraChatInteractionHelper.findActiveMentionQuery(initialText)!!
        val updatedText = VyoraChatInteractionHelper.applyMentionCandidate(initialText, tokenMatch, candidate)
        assertEquals("شكرا @المبرمج ", updatedText)

        val finalMessage = "$updatedText و @ليلى على المساعدة"
        val resolved = VyoraChatInteractionHelper.resolveSentMentions(
            text = finalMessage,
            pendingMentions = mapOf(candidate.userId to candidate.displayName),
            candidates = listOf(
                candidate,
                com.example.ui.messages.VyoraMentionCandidate(
                    userId = "peer_9",
                    displayName = "ليلى",
                    username = "laila"
                )
            )
        )
        assertTrue(resolved.userIds.contains(VyoraChatInteractionHelper.DEVELOPER_MENTION_ID))
        assertTrue(resolved.userIds.contains("peer_9"))
        assertTrue(resolved.names.contains("المبرمج"))
        assertTrue(resolved.names.contains("ليلى"))

        val annotated = VyoraChatInteractionHelper.buildMentionAnnotatedString(
            text = finalMessage,
            mentionedNames = resolved.names,
            mentionColor = Color.Red,
            developerColor = Color.Yellow
        )
        assertEquals(finalMessage, annotated.text)
        assertTrue(annotated.spanStyles.isNotEmpty())
    }

    @Test
    fun likeToggleAddsRemovesAndReAddsUidCleanlyWithoutDuplicates() {
        val step1 = VyoraChatInteractionHelper.toggleLikeList(emptyList(), "u1")
        assertEquals(listOf("u1"), step1)

        val step2 = VyoraChatInteractionHelper.toggleLikeList(step1, "u2")
        assertEquals(listOf("u1", "u2"), step2)

        // Unlike u1
        val step3 = VyoraChatInteractionHelper.toggleLikeList(step2, "u1")
        assertEquals(listOf("u2"), step3)

        // Re-like u1
        val step4 = VyoraChatInteractionHelper.toggleLikeList(step3, "u1")
        assertEquals(listOf("u2", "u1"), step4)
    }

    @Test
    fun replyDraftAndInteractionSummariesWorkInBothPublicRoomsAndPrivateChats() {
        val origPublic = VyoraPublicRoomMessage(
            id = "pub_1",
            roomId = "room_general",
            senderId = "u_sara",
            senderName = "سارة",
            type = "text",
            text = "أهلا بكم جميعا",
            likedBy = listOf("u_omar", "u_me"),
            createdAt = Timestamp(Date(1000L))
        )
        val replyDraft = VyoraChatInteractionHelper.toReplyDraft(origPublic, isArabic = true)
        assertEquals("pub_1", replyDraft.messageId)
        assertEquals("سارة", replyDraft.senderName)
        assertEquals("أهلا بكم جميعا", replyDraft.previewText)

        val replyPublic = VyoraPublicRoomMessage(
            id = "pub_2",
            roomId = "room_general",
            senderId = "u_omar",
            senderName = "عمر",
            type = "text",
            text = "أهلا @سارة و @المبرمج",
            replyToMessageId = replyDraft.messageId,
            replyToSenderName = replyDraft.senderName,
            replyToText = replyDraft.previewText,
            mentionedUserIds = listOf("u_sara", VyoraChatInteractionHelper.DEVELOPER_MENTION_ID),
            mentionedNames = listOf("سارة", "المبرمج"),
            likedBy = listOf("u_sara"),
            createdAt = Timestamp(Date(2000L))
        )

        val pubSummary = VyoraChatInteractionHelper.buildPublicInteractionSummary(listOf(origPublic, replyPublic))
        assertEquals(1, pubSummary.replies.size)
        assertEquals("pub_2", pubSummary.replies.first().messageId)
        assertEquals("pub_1", pubSummary.replies.first().replyToMessageId)
        assertEquals(1, pubSummary.mentions.size)
        assertEquals(2, pubSummary.likes.size)
        assertEquals("pub_1", pubSummary.likes.first().messageId) // sorted by likes desc (2 > 1)

        val privMsg1 = VyoraPrivateMessage(
            id = "priv_1",
            chatId = "me_peer",
            senderId = "peer",
            senderName = "نور",
            type = "image",
            text = "",
            likedBy = listOf("me"),
            createdAtMs = 3000L
        )
        val privDraft = VyoraChatInteractionHelper.toReplyDraft(privMsg1, fallbackName = "نور", isArabic = true)
        assertEquals("📷 صورة", privDraft.previewText)

        val privMsg2 = VyoraPrivateMessage(
            id = "priv_2",
            chatId = "me_peer",
            senderId = "me",
            senderName = "أنا",
            type = "text",
            text = "صورة جميلة @نور",
            replyToMessageId = privDraft.messageId,
            replyToSenderName = privDraft.senderName,
            replyToText = privDraft.previewText,
            mentionedUserIds = listOf("peer"),
            mentionedNames = listOf("نور"),
            createdAtMs = 4000L
        )

        val privSummary = VyoraChatInteractionHelper.buildPrivateInteractionSummary(listOf(privMsg1, privMsg2))
        assertEquals(1, privSummary.replies.size)
        assertEquals(1, privSummary.mentions.size)
        assertEquals(1, privSummary.likes.size)
        assertEquals(3, privSummary.totalCount)
    }
}
