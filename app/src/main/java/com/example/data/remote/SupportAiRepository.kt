package com.example.data.remote

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.model.SupportMessage
import com.example.data.model.SupportTicket
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.content
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.util.UUID

data class SupportActionOutcome(
    val ticketId: String,
    val aiReplyGenerated: Boolean = false,
    val aiError: String? = null
)

class SupportAiRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id)),
        auth = FirebaseAuth.getInstance()
    )

    private val supportModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            systemInstruction = content {
                text(
                    "You are VYORA Support AI, an accurate and polite customer care assistant inside the VYORA short-video mobile app. " +
                        "Respond in the same language as the user (Arabic or English). Keep replies concise, helpful, and direct (max 4 sentences). " +
                        "Key app facts: Users top up their wallet in Points via Vodafone Cash or InstaPay from the Wallet screen; " +
                        "Creators earn from live gifts (split set by Admin) and Earn With Us referrals/daily streaks; " +
                        "Ads can be created in Settings > Create Ad using wallet points (Interstitial or Fixed Banner); " +
                        "If an issue requires manual account inspection, payment verification, or ban/report appeal, let the user know a human moderator from the VYORA team has this ticket queued and will join shortly."
                )
            }
        )
    }

    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User must be signed in.")

    fun observeMyTickets(userId: String): Flow<List<SupportTicket>> =
        db.collection("support_tickets")
            .whereEqualTo("userId", userId)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(SupportTicket::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "support_tickets", auth)
                emit(emptyList())
            }

    fun observeAllTicketsAdmin(): Flow<List<SupportTicket>> =
        db.collection("support_tickets")
            .limit(100)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(SupportTicket::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "support_tickets", auth)
                emit(emptyList())
            }

    fun observeTicketMessages(ticketId: String): Flow<List<SupportMessage>> =
        db.collection("support_tickets").document(ticketId)
            .collection("messages")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(SupportMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedBy { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(
                    err as Exception,
                    OperationType.LIST,
                    "support_tickets/$ticketId/messages",
                    auth
                )
                emit(emptyList())
            }

    suspend fun createTicketAndReply(
        senderProfile: UserProfile?,
        subject: String,
        initialMessage: String,
        aiAutoReplyEnabled: Boolean,
        welcomeContext: String = ""
    ): Result<SupportActionOutcome> {
        return try {
            val uid = requireUid()
            val cleanSubject = subject.trim().take(150)
            val cleanText = initialMessage.trim().take(2000)
            require(cleanSubject.isNotEmpty() && cleanText.isNotEmpty()) {
                "Subject and message are required"
            }

            val ticketId = "tkt_" + UUID.randomUUID().toString().replace("-", "").take(20)
            val msgId = "msg_" + UUID.randomUUID().toString().replace("-", "").take(20)
            val ticketRef = db.collection("support_tickets").document(ticketId)
            val msgRef = ticketRef.collection("messages").document(msgId)

            val displayName = senderProfile?.displayName?.ifBlank { senderProfile.username }
                ?: "Creator_${uid.take(6)}"
            val username = senderProfile?.username.orEmpty().ifBlank { "user_${uid.take(6)}" }

            db.runBatch { batch ->
                batch.set(
                    ticketRef,
                    mapOf(
                        "userId" to uid,
                        "username" to username.take(50),
                        "displayName" to displayName.take(80),
                        "subject" to cleanSubject,
                        "status" to "open",
                        "handledByHuman" to false,
                        "assignedModeratorId" to "",
                        "assignedModeratorName" to "",
                        "lastMessage" to cleanText,
                        "lastSenderRole" to "user",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    msgRef,
                    mapOf(
                        "ticketId" to ticketId,
                        "senderId" to uid,
                        "senderName" to displayName.take(80),
                        "senderRole" to "user",
                        "text" to cleanText,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            if (!aiAutoReplyEnabled) {
                return Result.success(SupportActionOutcome(ticketId = ticketId))
            }

            val aiOutcome = tryGenerateAndSaveAiReply(
                ticketId = ticketId,
                uid = uid,
                subject = cleanSubject,
                latestUserText = cleanText,
                historyMessages = emptyList(),
                welcomeContext = welcomeContext
            )
            Result.success(aiOutcome)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.CREATE, "support_tickets", auth)
            Result.failure(e)
        }
    }

    suspend fun sendUserMessageAndMaybeAiReply(
        ticketId: String,
        senderProfile: UserProfile?,
        text: String,
        aiAutoReplyEnabled: Boolean,
        welcomeContext: String = ""
    ): Result<SupportActionOutcome> {
        return try {
            val uid = requireUid()
            val cleanText = text.trim().take(2000)
            require(cleanText.isNotEmpty()) { "Message cannot be empty" }

            val ticketRef = db.collection("support_tickets").document(ticketId)
            val ticketSnap = ticketRef.get().await()
            val existingTicket = ticketSnap.toObject(
                SupportTicket::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: throw IllegalStateException("Support ticket not found")

            val senderName = senderProfile?.displayName?.ifBlank { senderProfile.username }
                ?: existingTicket.displayName.ifBlank { "Creator" }

            val msgId = "msg_" + UUID.randomUUID().toString().replace("-", "").take(20)
            val msgRef = ticketRef.collection("messages").document(msgId)
            val nextStatus = if (existingTicket.handledByHuman) "human_active" else "open"

            db.runBatch { batch ->
                batch.set(
                    msgRef,
                    mapOf(
                        "ticketId" to ticketId,
                        "senderId" to uid,
                        "senderName" to senderName.take(80),
                        "senderRole" to "user",
                        "text" to cleanText,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    ticketRef,
                    mapOf(
                        "status" to nextStatus,
                        "lastMessage" to cleanText,
                        "lastSenderRole" to "user",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            // Stop AI auto-replies completely once a human moderator has taken over this ticket.
            if (existingTicket.handledByHuman || !aiAutoReplyEnabled) {
                return Result.success(SupportActionOutcome(ticketId = ticketId))
            }

            val historyDocs = runCatching {
                ticketRef.collection("messages").get().await().documents.mapNotNull {
                    it.toObject(SupportMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedBy { it.createdAt ?: Timestamp(0, 0) }
            }.getOrDefault(emptyList())

            val aiOutcome = tryGenerateAndSaveAiReply(
                ticketId = ticketId,
                uid = uid,
                subject = existingTicket.subject,
                latestUserText = cleanText,
                historyMessages = historyDocs.dropLast(1).takeLast(8),
                welcomeContext = welcomeContext
            )
            Result.success(aiOutcome)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, "support_tickets/$ticketId", auth)
            Result.failure(e)
        }
    }

    private suspend fun tryGenerateAndSaveAiReply(
        ticketId: String,
        uid: String,
        subject: String,
        latestUserText: String,
        historyMessages: List<SupportMessage>,
        welcomeContext: String
    ): SupportActionOutcome {
        return try {
            val contextPrefix = buildString {
                if (welcomeContext.isNotBlank()) {
                    append("Admin support note: ").append(welcomeContext.trim()).append('\n')
                }
                append("Ticket subject: ").append(subject).append('\n')
            }

            val chatHistory = historyMessages.map { msg ->
                val role = if (msg.senderRole == "ai") "model" else "user"
                content(role) { text(msg.text) }
            }

            val aiReplyText = withTimeout(60_000L) {
                if (chatHistory.isNotEmpty()) {
                    val chat = supportModel.startChat(history = chatHistory)
                    chat.sendMessage("${contextPrefix}User message: $latestUserText").text
                } else {
                    supportModel.generateContent("${contextPrefix}User inquiry: $latestUserText").text
                }
            }?.trim()?.take(1950).orEmpty()

            if (aiReplyText.isEmpty()) {
                return SupportActionOutcome(
                    ticketId = ticketId,
                    aiReplyGenerated = false,
                    aiError = "Support AI returned an empty response."
                )
            }

            // Double check no human moderator joined while AI was generating.
            val ticketRef = db.collection("support_tickets").document(ticketId)
            val freshSnap = ticketRef.get().await()
            if (freshSnap.getBoolean("handledByHuman") == true) {
                return SupportActionOutcome(ticketId = ticketId, aiReplyGenerated = false)
            }

            val aiMsgId = "ai_" + UUID.randomUUID().toString().replace("-", "").take(20)
            val aiMsgRef = ticketRef.collection("messages").document(aiMsgId)
            db.runBatch { batch ->
                batch.set(
                    aiMsgRef,
                    mapOf(
                        "ticketId" to ticketId,
                        "senderId" to uid,
                        "senderName" to "VYORA AI",
                        "senderRole" to "ai",
                        "text" to aiReplyText,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    ticketRef,
                    mapOf(
                        "status" to "ai_replied",
                        "lastMessage" to aiReplyText,
                        "lastSenderRole" to "ai",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            SupportActionOutcome(ticketId = ticketId, aiReplyGenerated = true)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Firebase AI support timed out", e)
            SupportActionOutcome(
                ticketId = ticketId,
                aiReplyGenerated = false,
                aiError = "AI assistant timed out after 60s. A human moderator can still reply. / استغرق المساعد الذكي وقتاً طويلاً، تذكرتك مسجلة وسيرد عليك المشرف."
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI support generation failed", e)
            SupportActionOutcome(
                ticketId = ticketId,
                aiReplyGenerated = false,
                aiError = e.localizedMessage
                    ?: "AI assistant temporarily unavailable; a human moderator will reply. / المساعد الذكي غير متاح مؤقتاً وسيرد عليك المشرف."
            )
        }
    }

    suspend fun moderatorJoinAndReply(
        ticketId: String,
        moderatorProfile: UserProfile?,
        replyText: String
    ): Result<Unit> {
        return try {
            val modUid = requireUid()
            val cleanText = replyText.trim().take(2000)
            val modName = moderatorProfile?.displayName?.ifBlank { moderatorProfile.username }
                ?: moderatorProfile?.username?.takeIf { it.isNotBlank() }
                ?: (auth.currentUser?.email?.substringBefore("@") ?: "Moderator")

            val ticketRef = db.collection("support_tickets").document(ticketId)
            db.runBatch { batch ->
                if (cleanText.isNotEmpty()) {
                    val msgId = "mod_" + UUID.randomUUID().toString().replace("-", "").take(20)
                    batch.set(
                        ticketRef.collection("messages").document(msgId),
                        mapOf(
                            "ticketId" to ticketId,
                            "senderId" to modUid,
                            "senderName" to modName.take(80),
                            "senderRole" to "moderator",
                            "text" to cleanText,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                val ticketUpdates = hashMapOf<String, Any>(
                    "handledByHuman" to true,
                    "assignedModeratorId" to modUid,
                    "assignedModeratorName" to modName.take(80),
                    "status" to "human_active",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanText.isNotEmpty()) {
                    ticketUpdates["lastMessage"] = cleanText
                    ticketUpdates["lastSenderRole"] = "moderator"
                }
                batch.update(ticketRef, ticketUpdates)
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, "support_tickets/$ticketId", auth)
            Result.failure(e)
        }
    }

    suspend fun resolveTicket(ticketId: String): Result<Unit> {
        return try {
            requireUid()
            db.collection("support_tickets").document(ticketId)
                .update(
                    mapOf(
                        "status" to "resolved",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, "support_tickets/$ticketId", auth)
            Result.failure(e)
        }
    }

    companion object {
        private const val TAG = "SupportAiRepo"
    }
}
