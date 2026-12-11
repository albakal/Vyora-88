package com.example

import com.example.data.model.FriendRequest
import com.example.data.model.FriendshipStatus
import com.example.data.model.resolveFriendshipStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class FriendshipLogicTest {

    @Test
    fun `self or blank user always resolves to NONE`() {
        assertEquals(
            FriendshipStatus.NONE,
            resolveFriendshipStatus(
                targetUserId = "alice",
                currentUserId = "alice",
                friendIds = setOf("alice"),
                incomingRequests = emptyList(),
                outgoingRequests = emptyList()
            )
        )
        assertEquals(
            FriendshipStatus.NONE,
            resolveFriendshipStatus(
                targetUserId = "  ",
                currentUserId = "alice",
                friendIds = setOf("bob"),
                incomingRequests = emptyList(),
                outgoingRequests = emptyList()
            )
        )
    }

    @Test
    fun `friendIds resolves to FRIENDS even if old requests are present`() {
        val status = resolveFriendshipStatus(
            targetUserId = "bob",
            currentUserId = "alice",
            friendIds = setOf("bob"),
            incomingRequests = listOf(FriendRequest(id = "bob_alice", requesterId = "bob", targetId = "alice", status = "pending")),
            outgoingRequests = emptyList()
        )
        assertEquals(FriendshipStatus.FRIENDS, status)
    }

    @Test
    fun `pending incoming request resolves to INCOMING_PENDING`() {
        val status = resolveFriendshipStatus(
            targetUserId = "bob",
            currentUserId = "alice",
            friendIds = emptySet(),
            incomingRequests = listOf(FriendRequest(id = "bob_alice", requesterId = "bob", targetId = "alice", status = "pending")),
            outgoingRequests = emptyList()
        )
        assertEquals(FriendshipStatus.INCOMING_PENDING, status)
    }

    @Test
    fun `pending outgoing request resolves to OUTGOING_PENDING`() {
        val status = resolveFriendshipStatus(
            targetUserId = "bob",
            currentUserId = "alice",
            friendIds = emptySet(),
            incomingRequests = emptyList(),
            outgoingRequests = listOf(FriendRequest(id = "alice_bob", requesterId = "alice", targetId = "bob", status = "pending"))
        )
        assertEquals(FriendshipStatus.OUTGOING_PENDING, status)
    }

    @Test
    fun `rejected or non-pending requests resolve to NONE`() {
        val status = resolveFriendshipStatus(
            targetUserId = "bob",
            currentUserId = "alice",
            friendIds = emptySet(),
            incomingRequests = listOf(FriendRequest(id = "bob_alice", requesterId = "bob", targetId = "alice", status = "rejected")),
            outgoingRequests = listOf(FriendRequest(id = "alice_bob", requesterId = "alice", targetId = "bob", status = "accepted"))
        )
        assertEquals(FriendshipStatus.NONE, status)
    }
}
