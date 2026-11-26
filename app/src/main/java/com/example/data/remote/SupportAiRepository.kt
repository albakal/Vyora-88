package com.example.data.remote

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.model.SupportMessage
import com.example.data.model.SupportTicket
import com.example.data.model.UserProfile
import com.example.security.clearStoredAppCheckToken
import com.example.security.ensureValidAppCheckToken
import com.example.security.formatAppCheckServerRejectionMessage
import com.example.security.isAppCheckTokenError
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

data class PreparedSupportPrompt(
    val historyTurns: List<Pair<String, String>>,
    val outgoingMessage: String
)

object SupportAiChatHelper {
    /**
     * Builds strictly alternating (user -> model -> ... -> model) history for Gemini startChat(),
     * preventing HTTP 400 INVALID_ARGUMENT when consecutive user/moderator messages exist.
     */
    fun prepareConversation(
        messages: List<SupportMessage>,
        excludeMessageId: String,
        contextPrefix: String,
        latestUserText: String,
        maxHistoryTurns: Int = 8
    ): PreparedSupportPrompt {
        val normalized = messages
            .filter { it.id != excludeMessageId && it.text.isNotBlank() }
            .sortedWith(
                compareBy<SupportMessage> { it.createdAt?.seconds ?: Long.MAX_VALUE }
                    .thenBy { it.createdAt?.nanoseconds ?: Int.MAX_VALUE }
            )

        val merged = mutableListOf<Pair<String, String>>()
        for (msg in normalized) {
            val role = if (msg.senderRole == "ai") "model" else "user"
            val text = msg.text.trim()
            if (merged.isEmpty()) {
                if (role == "user") {
                    merged.add(role to text)
                }
                // Skip leading model turn because Gemini multi-turn history must begin with user
            } else {
                val last = merged.last()
                if (last.first == role) {
                    merged[merged.lastIndex] = role to "${last.second}\n$text"
                } else {
                    merged.add(role to text)
                }
            }
        }

        val sliced = if (merged.size > maxHistoryTurns) {
            val tail = merged.takeLast(maxHistoryTurns).toMutableList()
            while (tail.isNotEmpty() && tail.first().first != "user") {
                tail.removeAt(0)
            }
            tail
        } else {
            merged
        }

        val combinedUserText = buildString {
            append(contextPrefix)
            if (sliced.isNotEmpty() && sliced.last().first == "user") {
                val trailingUser = sliced.removeAt(sliced.lastIndex).second
                append("Previous user message: ").append(trailingUser).append('\n')
            }
            append("User message: ").append(latestUserText.trim())
        }

        return PreparedSupportPrompt(
            historyTurns = sliced,
            outgoingMessage = combinedUserText
        )
    }
}

class SupportAiRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val appContext: Context? = null
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id)),
        auth = FirebaseAuth.getInstance(),
        appContext = context.applicationContext
    )

    private val supportSystemInstruction by lazy {
        content {
            text(
                "You are VYORA Support AI, an accurate and polite customer care assistant inside the VYORA short-video mobile app. " +
                    "Respond in the same language as the user (Arabic or English). Keep replies concise, helpful, and direct (max 4 sentences). " +
                    "Key app facts: Users top up their wallet in Points via Vodafone Cash or InstaPay from the Wallet screen; " +
                    "Creators earn from live gifts (split set by Admin) and Earn With Us referrals/daily streaks; " +
                    "Ads can be created in Settings > Create Ad using wallet points (Interstitial or Fixed Banner); " +
                    "If an issue requires manual account inspection, payment verification, or ban/report appeal, let the user know a human moderator from the VYORA team has this ticket queued and will join shortly."
            )
        }
    }

    private val supportModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            systemInstruction = supportSystemInstruction
        )
    }

    private val liteFallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            systemInstruction = supportSystemInstruction
        )
    }

    private suspend fun generateSupportText(
        historyTurns: List<Pair<String, String>>,
        outgoingMessage: String
    ): String {
        val chatHistory = historyTurns.map { (role, text) ->
            content(role) { text(text) }
        }
        suspend fun invokeModel(model: com.google.firebase.ai.GenerativeModel): String {
            return withTimeout(60_000L) {
                if (chatHistory.isNotEmpty()) {
                    model.startChat(history = chatHistory).sendMessage(outgoingMessage).text
                } else {
                    model.generateContent(outgoingMessage).text
                }
            }?.trim()?.take(1950).orEmpty()
        }

        suspend fun invokeWithModelFallback(): String {
            return try {
                val primary = invokeModel(supportModel)
                primary.ifBlank { invokeModel(liteFallbackModel) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.message.orEmpty()
                val shouldFallback = msg.contains("quota", ignoreCase = true) ||
                    msg.contains("RESOURCE_EXHAUSTED", ignoreCase = true) ||
                    msg.contains("429", ignoreCase = true) ||
                    msg.contains("503", ignoreCase = true) ||
                    msg.contains("overloaded", ignoreCase = true) ||
                    msg.contains("temporarily unavailable", ignoreCase = true) ||
                    e is TimeoutCancellationException
                if (shouldFallback) {
                    Log.w(TAG, "Primary support AI model fallback triggered: ${e.message}")
                    invokeModel(liteFallbackModel)
                } else {
                    throw e
                }
            }
        }

        // Verify or refresh App Check token BEFORE invoking Firebase.ai so underlying provider
        // exceptions are surfaced directly instead of being masked by DUMMY_TOKEN.
        ensureValidAppCheckToken(appContext, forceRefresh = false).getOrThrow()

        return try {
            invokeWithModelFallback()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isAppCheckTokenError(e.message)) {
                throw e
            }
            Log.w(TAG, "Gemini rejected App Check token; clearing cache & forcing token refresh.", e)
            clearStoredAppCheckToken(appContext)
            ensureValidAppCheckToken(appContext, forceRefresh = true).getOrThrow()
            try {
                invokeWithModelFallback()
            } catch (retryErr: CancellationException) {
                throw retryErr
            } catch (retryErr: Exception) {
                if (isAppCheckTokenError(retryErr.message)) {
                    throw IllegalStateException(
                        formatAppCheckServerRejectionMessage(retryErr.message),
                        retryErr
                    )
                }
                throw retryErr
            }
        }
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

    suspend fun testAiConnection(sampleQuestion: String = "مرحباً، كيف أشحن محفظتي في التطبيق؟"): Result<String> {
        return try {
            val cleanQuestion = sampleQuestion.trim().ifBlank { "Hello, how can you help me in VYORA?" }
            val text = generateSupportText(
                historyTurns = emptyList(),
                outgoingMessage = cleanQuestion
            )
            if (text.isBlank()) {
                Result.failure(IllegalStateException("AI returned an empty response."))
            } else {
                Result.success(text)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI connection test timed out", e)
            Result.failure(IllegalStateException("Generation timed out after 60 seconds. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI connection test failed", e)
            Result.failure(e)
        }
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
                excludeMessageId = msgId,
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
                }
            }.getOrDefault(emptyList())

            val aiOutcome = tryGenerateAndSaveAiReply(
                ticketId = ticketId,
                uid = uid,
                subject = existingTicket.subject,
                latestUserText = cleanText,
                excludeMessageId = msgId,
                historyMessages = historyDocs,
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

    suspend fun retryAiReplyForTicket(
        ticketId: String,
        welcomeContext: String = ""
    ): Result<SupportActionOutcome> {
        return try {
            val uid = requireUid()
            val ticketRef = db.collection("support_tickets").document(ticketId)
            val ticketSnap = ticketRef.get().await()
            val existingTicket = ticketSnap.toObject(
                SupportTicket::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: throw IllegalStateException("Support ticket not found")

            if (existingTicket.handledByHuman || existingTicket.status == "resolved") {
                return Result.success(SupportActionOutcome(ticketId = ticketId))
            }

            val allMsgs = ticketRef.collection("messages").get().await().documents.mapNotNull {
                it.toObject(SupportMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.sortedWith(
                compareBy<SupportMessage> { it.createdAt?.seconds ?: Long.MAX_VALUE }
                    .thenBy { it.createdAt?.nanoseconds ?: Int.MAX_VALUE }
            )
            val latestUserMsg = allMsgs.lastOrNull { it.senderRole == "user" && it.text.isNotBlank() }
                ?: return Result.failure(IllegalStateException("No user message found to reply to."))

            val aiOutcome = tryGenerateAndSaveAiReply(
                ticketId = ticketId,
                uid = uid,
                subject = existingTicket.subject,
                latestUserText = latestUserMsg.text,
                excludeMessageId = latestUserMsg.id,
                historyMessages = allMsgs,
                welcomeContext = welcomeContext
            )
            Result.success(aiOutcome)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun tryGenerateAndSaveAiReply(
        ticketId: String,
        uid: String,
        subject: String,
        latestUserText: String,
        excludeMessageId: String,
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

            val prepared = SupportAiChatHelper.prepareConversation(
                messages = historyMessages,
                excludeMessageId = excludeMessageId,
                contextPrefix = contextPrefix,
                latestUserText = latestUserText
            )

            val aiReplyText = generateSupportText(
                historyTurns = prepared.historyTurns,
                outgoingMessage = prepared.outgoingMessage
            )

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
