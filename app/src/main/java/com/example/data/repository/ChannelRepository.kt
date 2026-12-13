package com.example.data.repository

import com.example.data.model.ChannelCategory
import com.example.data.model.ChannelGift
import com.example.data.model.ChannelPackage
import com.example.data.model.ChannelProgram
import com.example.data.model.ChannelPurchaseDuration
import com.example.data.model.ExternalStreamContentType
import com.example.data.model.GiftSplitCalculator
import com.example.data.model.LiveGiftItem
import com.example.data.model.QuranRadioDefaults
import com.example.data.model.UserProfile
import com.example.data.model.VyoraChannel
import com.example.data.remote.FirestoreErrorHandler
import com.example.data.remote.OperationType
import com.example.util.ChannelShareLinkBuilder
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID

class ChannelRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth
) {
    val tv: ChannelTvRepository = ChannelTvRepository(db, auth)

    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Authentication required")

    fun observeVisibleChannels(): Flow<List<VyoraChannel>> = callbackFlow {
        if (auth.currentUser == null) {
            trySend(emptyList())
            awaitClose {}
            return@callbackFlow
        }
        val listener = db.collection("vyora_channels")
            .whereEqualTo("isVisible", true)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    FirestoreErrorHandler.handleFirestoreError(err, OperationType.LIST, "vyora_channels", auth)
                    return@addSnapshotListener
                }
                val list = snap?.documents
                    ?.mapNotNull { doc ->
                        doc.toObject(
                            VyoraChannel::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                    ?.sortedWith(
                        compareByDescending<VyoraChannel> { it.isQuranRadio }
                            .thenByDescending { it.isLive }
                            .thenByDescending { it.viewerCount }
                            .thenBy { it.name.lowercase() }
                    )
                    .orEmpty()
                trySend(list)
            }
        awaitClose { listener.remove() }
    }

    fun observeAllChannelsAdmin(): Flow<List<VyoraChannel>> = callbackFlow {
        if (auth.currentUser == null) {
            trySend(emptyList())
            awaitClose {}
            return@callbackFlow
        }
        val listener = db.collection("vyora_channels")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    FirestoreErrorHandler.handleFirestoreError(err, OperationType.LIST, "vyora_channels", auth)
                    return@addSnapshotListener
                }
                val list = snap?.documents
                    ?.mapNotNull { doc ->
                        doc.toObject(
                            VyoraChannel::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                    ?.sortedWith(
                        compareByDescending<VyoraChannel> { it.isQuranRadio }
                            .thenByDescending { it.isActive }
                            .thenByDescending { it.createdAt?.seconds ?: 0L }
                    )
                    .orEmpty()
                trySend(list)
            }
        awaitClose { listener.remove() }
    }

    fun observeChannel(channelId: String): Flow<VyoraChannel?> = callbackFlow {
        if (auth.currentUser == null || channelId.isBlank()) {
            trySend(null)
            awaitClose {}
            return@callbackFlow
        }
        val listener = db.collection("vyora_channels").document(channelId)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    FirestoreErrorHandler.handleFirestoreError(err, OperationType.GET, "vyora_channels/$channelId", auth)
                    return@addSnapshotListener
                }
                val ch = snap?.toObject(
                    VyoraChannel::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                trySend(ch)
            }
        awaitClose { listener.remove() }
    }

    fun observeActivePackages(): Flow<List<ChannelPackage>> = callbackFlow {
        if (auth.currentUser == null) {
            trySend(emptyList())
            awaitClose {}
            return@callbackFlow
        }
        val listener = db.collection("channel_packages")
            .whereEqualTo("isActive", true)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    FirestoreErrorHandler.handleFirestoreError(err, OperationType.LIST, "channel_packages", auth)
                    return@addSnapshotListener
                }
                val list = snap?.documents
                    ?.mapNotNull {
                        it.toObject(ChannelPackage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                    ?.sortedBy { it.sortOrder }
                    .orEmpty()
                trySend(list)
            }
        awaitClose { listener.remove() }
    }

    fun observeAllPackagesAdmin(): Flow<List<ChannelPackage>> = callbackFlow {
        if (auth.currentUser == null) {
            trySend(emptyList())
            awaitClose {}
            return@callbackFlow
        }
        val listener = db.collection("channel_packages")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    FirestoreErrorHandler.handleFirestoreError(err, OperationType.LIST, "channel_packages", auth)
                    return@addSnapshotListener
                }
                val list = snap?.documents
                    ?.mapNotNull {
                        it.toObject(ChannelPackage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                    ?.sortedBy { it.sortOrder }
                    .orEmpty()
                trySend(list)
            }
        awaitClose { listener.remove() }
    }

    fun observeChannelGifts(channelId: String): Flow<List<ChannelGift>> = callbackFlow {
        if (auth.currentUser == null || channelId.isBlank()) {
            trySend(emptyList())
            awaitClose {}
            return@callbackFlow
        }
        val listener = db.collection("vyora_channels").document(channelId)
            .collection("gifts")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(40)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    FirestoreErrorHandler.handleFirestoreError(err, OperationType.LIST, "vyora_channels/$channelId/gifts", auth)
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(ChannelGift::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.orEmpty()
                trySend(list)
            }
        awaitClose { listener.remove() }
    }

    suspend fun purchaseAndCreateChannel(
        owner: UserProfile,
        name: String,
        description: String,
        category: String,
        operatingHours: String,
        packageId: String,
        pricePoints: Long,
        pointValueUsd: Double,
        subscriptionMonths: Int = 12,
        smartLinkBaseUrl: String = "",
        fallbackDownloadUrl: String = ""
    ): Result<VyoraChannel> = runCatching {
        val uid = requireUid()
        val cleanName = name.trim().take(100)
        require(cleanName.isNotEmpty()) { "اسم القناة مطلوب" }
        val resolvedPrice = pricePoints.coerceAtLeast(1L)
        val safePointValueUsd = pointValueUsd.coerceIn(0.0001, 1.0)
        val amountUsd = Math.round((resolvedPrice * safePointValueUsd) * 10000.0) / 10000.0
        val durationSpec = ChannelPurchaseDuration.fromMonths(subscriptionMonths)
        val nowMs = System.currentTimeMillis()
        val channelExpiresAtMs = nowMs + (durationSpec.days * 86_400_000L)
        val cleanCategory = ChannelCategory.fromKey(category)
            .let { if (it == ChannelCategory.QURAN_RADIO) ChannelCategory.BROADCASTER else it }
            .key
        val channelId = "ch_" + UUID.randomUUID().toString().replace("-", "").take(20)
        val resolvedSmartSlug = ChannelShareLinkBuilder.generateChannelSlug(cleanName, channelId)
        val resolvedSmartLinkUrl = ChannelShareLinkBuilder.buildChannelWebUrl(
            channelId = channelId,
            channelName = cleanName,
            category = cleanCategory,
            smartSlug = resolvedSmartSlug,
            baseUrl = smartLinkBaseUrl,
            fallbackDownloadUrl = fallbackDownloadUrl
        ).take(1000)
        val walletRef = db.collection("wallets").document(uid)
        val txRef = walletRef.collection("transactions").document(UUID.randomUUID().toString().replace("-", ""))
        val channelRef = db.collection("vyora_channels").document(channelId)

        db.runTransaction { tx ->
            val walletSnap = tx.get(walletRef)
            val currentPts = (walletSnap.getLong("points") ?: 0L).coerceAtLeast(0L)
            val currentUsd = (walletSnap.getDouble("balanceUsd") ?: 0.0).coerceAtLeast(0.0)
            if (!walletSnap.exists() || currentPts < resolvedPrice) {
                throw IllegalStateException("INSUFFICIENT_BALANCE:$currentPts:$resolvedPrice")
            }
            val nextPts = (currentPts - resolvedPrice).coerceAtLeast(0L)
            val nextUsd = Math.round((currentUsd - amountUsd).coerceAtLeast(0.0) * 10000.0) / 10000.0

            tx.update(
                walletRef,
                mapOf(
                    "points" to nextPts,
                    "balanceUsd" to nextUsd,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            tx.set(
                txRef,
                mapOf(
                    "userId" to uid,
                    "type" to "channel_purchase",
                    "pointsDelta" to -resolvedPrice,
                    "amountDelta" to -amountUsd,
                    "description" to "شراء قناة: $cleanName".take(300),
                    "channelId" to channelId,
                    "status" to "completed",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            tx.set(
                channelRef,
                mapOf(
                    "name" to cleanName,
                    "description" to description.trim().take(1000),
                    "category" to cleanCategory,
                    "ownerUserId" to uid,
                    "ownerUsername" to owner.username.trim().ifBlank { "creator" }.take(60),
                    "ownerDisplayName" to owner.displayName.trim().ifBlank { owner.username }.take(80),
                    "avatarUrl" to owner.avatarUrl.trim().take(2000),
                    "coverUrl" to "",
                    "isQuranRadio" to false,
                    "isFree" to false,
                    "streamUrl" to "",
                    "externalStreamEnabled" to false,
                    "externalStreamType" to ExternalStreamContentType.NONE.key,
                    "externalStreamLabel" to "",
                    "logoUrl" to "",
                    "logoPosition" to "top_end",
                    "logoSize" to "medium",
                    "broadcastMode" to "auto_cinema",
                    "currentMovieId" to "",
                    "isPlayingScheduledMovie" to false,
                    "isLive" to false,
                    "activeLiveStreamId" to "",
                    "viewerCount" to 0L,
                    "operatingHours" to operatingHours.trim().ifBlank { "يومياً 8:00 م - 12:00 ص" }.take(200),
                    "upcomingBroadcastNote" to "",
                    "upcomingStartAtLabel" to "",
                    "bumperDurationSec" to 10L,
                    "programs" to emptyList<Map<String, Any>>(),
                    "isActive" to true,
                    "isVisible" to true,
                    "isEncrypted" to false,
                    "subscriptionPricePoints" to 100L,
                    "subscriptionDurationDays" to 30L,
                    "totalSubscribersCount" to 0L,
                    "totalSubscriptionRevenuePoints" to 0L,
                    "adRevenueSharePercent" to 70L,
                    "totalAdImpressions" to 0L,
                    "totalAdClicks" to 0L,
                    "totalAdRevenuePoints" to 0L,
                    "availableEarningsPoints" to 0L,
                    "withdrawnEarningsPoints" to 0L,
                    "newsTickerEnabled" to true,
                    "newsTickerSpeed" to "medium",
                    "tickerBlockedByAdmin" to false,
                    "canManageNewsTicker" to true,
                    "canUseEncryption" to true,
                    "canRunAds" to true,
                    "canUploadMovies" to true,
                    "isSuspendedByAdmin" to false,
                    "suspensionReason" to "",
                    "pinnedNotificationText" to "",
                    "pinnedNotificationAtMs" to 0L,
                    "packageId" to packageId.trim().take(128),
                    "pricePointsPaid" to resolvedPrice,
                    "subscriptionMonths" to durationSpec.months.toLong(),
                    "channelExpiresAtMs" to channelExpiresAtMs,
                    "producerUids" to emptyList<String>(),
                    "giftsCount" to 0L,
                    "giftsPointsTotal" to 0L,
                    "smartSlug" to resolvedSmartSlug,
                    "smartLinkUrl" to resolvedSmartLinkUrl,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()

        channelRef.get().await().toObject(
            VyoraChannel::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        ) ?: VyoraChannel(
            id = channelId,
            name = cleanName,
            description = description.trim(),
            category = cleanCategory,
            ownerUserId = uid,
            ownerUsername = owner.username,
            ownerDisplayName = owner.displayName,
            avatarUrl = owner.avatarUrl,
            operatingHours = operatingHours.trim(),
            isActive = true,
            isVisible = true,
            packageId = packageId,
            pricePointsPaid = resolvedPrice,
            subscriptionMonths = durationSpec.months.toLong(),
            channelExpiresAtMs = channelExpiresAtMs,
            smartSlug = resolvedSmartSlug,
            smartLinkUrl = resolvedSmartLinkUrl
        )
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.CREATE, "vyora_channels", auth)
    }

    suspend fun updateChannelSmartLink(
        channelId: String,
        smartSlug: String,
        smartLinkUrl: String
    ): Result<Unit> = runCatching {
        requireUid()
        if (channelId.isBlank() || channelId == QuranRadioDefaults.QURAN_RADIO_CHANNEL_ID) return@runCatching
        val cleanSlug = ChannelShareLinkBuilder.sanitizeSlug(smartSlug, "", channelId).take(64)
        val cleanUrl = smartLinkUrl.trim().take(1000)
        if (cleanUrl.isBlank()) return@runCatching
        db.collection("vyora_channels").document(channelId)
            .update(
                mapOf(
                    "smartSlug" to cleanSlug,
                    "smartLinkUrl" to cleanUrl,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "vyora_channels/$channelId", auth)
    }

    suspend fun updateChannelScheduleAndHours(
        channelId: String,
        name: String,
        description: String,
        category: String,
        operatingHours: String,
        upcomingBroadcastNote: String,
        upcomingStartAtLabel: String,
        programs: List<ChannelProgram>,
        externalStreamEnabled: Boolean = false,
        externalStreamType: String = ExternalStreamContentType.NONE.key,
        externalStreamLabel: String = "",
        streamUrl: String = ""
    ): Result<Unit> = runCatching {
        requireUid()
        require(channelId.isNotBlank() && channelId != QuranRadioDefaults.QURAN_RADIO_CHANNEL_ID)
        val cleanName = name.trim().take(100)
        require(cleanName.isNotEmpty()) { "اسم القناة مطلوب" }
        val cleanCat = ChannelCategory.fromKey(category)
            .let { if (it == ChannelCategory.QURAN_RADIO) ChannelCategory.BROADCASTER else it }
            .key
        val cleanStreamUrl = streamUrl.trim().take(1000)
        if (externalStreamEnabled) {
            require(cleanStreamUrl.startsWith("https://")) {
                "يرجى إدخال رابط بث مباشر صحيح يبدأ بـ https://"
            }
        } else if (cleanStreamUrl.isNotBlank()) {
            require(cleanStreamUrl.startsWith("https://")) {
                "يرجى إدخال رابط بث مباشر صحيح يبدأ بـ https://"
            }
        }
        val cleanExtType = ExternalStreamContentType.fromKey(externalStreamType).let {
            if (externalStreamEnabled && it == ExternalStreamContentType.NONE) ExternalStreamContentType.LIVE_TV else it
        }.key
        val cleanExtLabel = externalStreamLabel.trim().take(120)
        val programMaps = programs.take(30).map { prog ->
            val resolvedId = prog.id.ifBlank { UUID.randomUUID().toString().replace("-", "").take(16) }
            prog.copy(id = resolvedId).toFirestoreMap()
        }
        val chRef = db.collection("vyora_channels").document(channelId)
        db.runTransaction { tx ->
            val snap = tx.get(chRef)
            val activeLiveId = snap.getString("activeLiveStreamId").orEmpty()
            val effectiveIsLive = externalStreamEnabled || activeLiveId.isNotBlank()
            tx.update(
                chRef,
                mapOf(
                    "name" to cleanName,
                    "description" to description.trim().take(1000),
                    "category" to cleanCat,
                    "operatingHours" to operatingHours.trim().take(200),
                    "upcomingBroadcastNote" to upcomingBroadcastNote.trim().take(400),
                    "upcomingStartAtLabel" to upcomingStartAtLabel.trim().take(100),
                    "programs" to programMaps,
                    "streamUrl" to cleanStreamUrl,
                    "externalStreamEnabled" to externalStreamEnabled,
                    "externalStreamType" to cleanExtType,
                    "externalStreamLabel" to cleanExtLabel,
                    "isLive" to effectiveIsLive,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "vyora_channels/$channelId", auth)
    }

    suspend fun linkLiveStreamToChannel(channelId: String, streamId: String): Result<Unit> = runCatching {
        requireUid()
        if (channelId.isBlank() || channelId == QuranRadioDefaults.QURAN_RADIO_CHANNEL_ID) return@runCatching
        db.collection("vyora_channels").document(channelId)
            .update(
                mapOf(
                    "isLive" to true,
                    "activeLiveStreamId" to streamId,
                    "viewerCount" to 1L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "vyora_channels/$channelId", auth)
    }

    suspend fun updateChannelProgramsSchedule(
        channelId: String,
        programs: List<ChannelProgram>,
        bumperDurationSec: Long
    ): Result<Unit> = runCatching {
        requireUid()
        require(channelId.isNotBlank() && channelId != QuranRadioDefaults.QURAN_RADIO_CHANNEL_ID)
        val safeBumperSec = bumperDurationSec.coerceIn(3L, 60L)
        val normalized = programs.take(40).mapIndexed { idx, prog ->
            val resolvedId = prog.id.ifBlank { UUID.randomUUID().toString().replace("-", "").take(16) }
            prog.copy(id = resolvedId, sortOrder = idx)
        }
        val programMaps = normalized.map { it.toFirestoreMap() }
        val firstUpcoming = normalized.firstOrNull { it.isAutoEnabled && it.title.isNotBlank() }
        val updates = hashMapOf<String, Any>(
            "programs" to programMaps,
            "bumperDurationSec" to safeBumperSec,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (firstUpcoming != null) {
            updates["upcomingStartAtLabel"] = firstUpcoming.startTime.trim().take(100)
            updates["upcomingBroadcastNote"] = firstUpcoming.title.trim().take(400)
        }
        db.collection("vyora_channels").document(channelId)
            .update(updates)
            .await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "vyora_channels/$channelId", auth)
    }

    suspend fun clearLiveStreamFromChannels(streamId: String): Result<Unit> = runCatching {
        if (auth.currentUser == null || streamId.isBlank()) return@runCatching
        val snaps = db.collection("vyora_channels")
            .whereEqualTo("activeLiveStreamId", streamId)
            .get()
            .await()
        for (doc in snaps.documents) {
            runCatching {
                val keepExternalLive = doc.getBoolean("externalStreamEnabled") == true &&
                    !doc.getString("streamUrl").isNullOrBlank()
                doc.reference.update(
                    mapOf(
                        "broadcastMode" to "auto_cinema",
                        "currentMovieId" to "",
                        "isPlayingScheduledMovie" to false,
                        "isLive" to keepExternalLive,
                        "activeLiveStreamId" to "",
                        "viewerCount" to 0L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
    }

    suspend fun updateChannelViewerPresence(channelId: String, delta: Long): Result<Unit> = runCatching {
        requireUid()
        if (channelId.isBlank()) return@runCatching
        val step = if (delta >= 0L) 1L else -1L
        val ref = db.collection("vyora_channels").document(channelId)
        db.runTransaction { tx ->
            val snap = tx.get(ref)
            if (snap.exists() && snap.getBoolean("isActive") == true) {
                val cur = snap.getLong("viewerCount") ?: 0L
                val next = cur + step
                if (next >= 0L) {
                    tx.update(ref, mapOf("viewerCount" to next))
                }
            }
        }.await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
    }

    suspend fun sendChannelGift(
        channel: VyoraChannel,
        sender: UserProfile,
        gift: LiveGiftItem,
        pointValueUsd: Double,
        hostSharePercent: Long = 75L
    ): Result<ChannelGift> = runCatching {
        val uid = requireUid()
        require(!channel.isQuranRadio && channel.ownerUserId.isNotBlank()) {
            "إذاعة القرآن الكريم مجانية ولا تقبل الهدايا المدفوعة"
        }
        require(channel.ownerUserId != uid) {
            "لا يمكنك إرسال هدية لقناتك الشخصية"
        }
        val chRef = db.collection("vyora_channels").document(channel.id)
        val senderWalletRef = db.collection("wallets").document(uid)
        val hostWalletRef = db.collection("wallets").document(channel.ownerUserId)
        val giftRecordId = UUID.randomUUID().toString().replace("-", "")
        val giftRef = chRef.collection("gifts").document(giftRecordId)
        val senderTxRef = senderWalletRef.collection("transactions").document(UUID.randomUUID().toString().replace("-", ""))
        val hostTxRef = hostWalletRef.collection("transactions").document(UUID.randomUUID().toString().replace("-", ""))
        val appRevenueRef = db.collection("app_revenue").document(giftRecordId)

        val split = GiftSplitCalculator.calculateSplit(
            pointsCost = gift.pointsCost,
            pointValueUsd = pointValueUsd,
            hostSharePercent = hostSharePercent
        )
        val cost = split.grossPoints
        val cleanSenderUsername = sender.username.ifBlank { "viewer_${uid.take(6)}" }.take(50)

        db.runTransaction { tx ->
            val chSnap = tx.get(chRef)
            val senderWalletSnap = tx.get(senderWalletRef)
            val hostWalletSnap = tx.get(hostWalletRef)

            require(chSnap.exists() && chSnap.getBoolean("isActive") == true) {
                "القناة غير متاحة حالياً"
            }
            val currentPoints = (senderWalletSnap.getLong("points") ?: 0L).coerceAtLeast(0L)
            val currentBalanceUsd = (senderWalletSnap.getDouble("balanceUsd") ?: 0.0).coerceAtLeast(0.0)
            if (!senderWalletSnap.exists() || currentPoints < cost) {
                throw IllegalStateException("INSUFFICIENT_BALANCE:$currentPoints:$cost")
            }

            val curGiftsCount = chSnap.getLong("giftsCount") ?: 0L
            val curGiftsPoints = chSnap.getLong("giftsPointsTotal") ?: 0L
            val newSenderPoints = (currentPoints - cost).coerceAtLeast(0L)
            val newSenderUsd = Math.round(((currentBalanceUsd - split.grossAmountUsd).coerceAtLeast(0.0)) * 10000.0) / 10000.0

            val curHostPoints = (hostWalletSnap.getLong("points") ?: 0L).coerceAtLeast(0L)
            val curHostUsd = (hostWalletSnap.getDouble("balanceUsd") ?: 0.0).coerceAtLeast(0.0)
            val curHostTotalUsd = (hostWalletSnap.getDouble("totalEarnedUsd") ?: 0.0).coerceAtLeast(0.0)
            val newHostPoints = curHostPoints + split.hostPointsEarned
            val newHostUsd = Math.round((curHostUsd + split.hostAmountUsd) * 10000.0) / 10000.0
            val newHostTotalUsd = Math.round((curHostTotalUsd + split.hostAmountUsd) * 10000.0) / 10000.0

            tx.set(
                giftRef,
                mapOf(
                    "channelId" to channel.id,
                    "senderId" to uid,
                    "senderUsername" to cleanSenderUsername,
                    "senderAvatarUrl" to sender.avatarUrl.take(2000),
                    "hostId" to channel.ownerUserId,
                    "giftId" to gift.id.take(60),
                    "giftName" to gift.nameAr.ifBlank { gift.nameEn }.take(80),
                    "giftEmoji" to gift.emoji.take(20),
                    "pointsCost" to cost,
                    "amountUsd" to split.grossAmountUsd,
                    "grossAmountUsd" to split.grossAmountUsd,
                    "hostSharePercent" to split.hostSharePercent,
                    "hostPointsEarned" to split.hostPointsEarned,
                    "hostAmountUsd" to split.hostAmountUsd,
                    "appSharePercent" to split.appSharePercent,
                    "appPointsEarned" to split.appPointsEarned,
                    "appAmountUsd" to split.appAmountUsd,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            tx.update(
                senderWalletRef,
                mapOf(
                    "points" to newSenderPoints,
                    "balanceUsd" to newSenderUsd,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            tx.set(
                senderTxRef,
                mapOf(
                    "userId" to uid,
                    "type" to "channel_gift_sent",
                    "pointsDelta" to -cost,
                    "amountDelta" to -split.grossAmountUsd,
                    "description" to "إرسال هدية ${gift.emoji} ${gift.nameAr} إلى قناة ${channel.name}".take(300),
                    "channelId" to channel.id,
                    "giftId" to giftRecordId,
                    "status" to "completed",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            if (hostWalletSnap.exists()) {
                tx.update(
                    hostWalletRef,
                    mapOf(
                        "points" to newHostPoints,
                        "balanceUsd" to newHostUsd,
                        "totalEarnedUsd" to newHostTotalUsd,
                        "lastGiftChannelId" to channel.id,
                        "lastGiftId" to giftRecordId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                tx.set(
                    hostWalletRef,
                    mapOf(
                        "userId" to channel.ownerUserId,
                        "points" to split.hostPointsEarned,
                        "balanceUsd" to split.hostAmountUsd,
                        "totalEarnedUsd" to split.hostAmountUsd,
                        "lastGiftChannelId" to channel.id,
                        "lastGiftId" to giftRecordId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            tx.set(
                hostTxRef,
                mapOf(
                    "userId" to channel.ownerUserId,
                    "type" to "channel_gift_received",
                    "pointsDelta" to split.hostPointsEarned,
                    "amountDelta" to split.hostAmountUsd,
                    "description" to "هدية قناة ${gift.emoji} ${gift.nameAr} من @$cleanSenderUsername (${split.hostSharePercent}%)".take(300),
                    "channelId" to channel.id,
                    "giftId" to giftRecordId,
                    "status" to "completed",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            tx.set(
                appRevenueRef,
                mapOf(
                    "giftId" to giftRecordId,
                    "streamId" to "",
                    "channelId" to channel.id,
                    "senderId" to uid,
                    "hostId" to channel.ownerUserId,
                    "grossPoints" to cost,
                    "hostPoints" to split.hostPointsEarned,
                    "appPointsEarned" to split.appPointsEarned,
                    "appSharePercent" to split.appSharePercent,
                    "amountUsd" to split.appAmountUsd,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            tx.update(
                chRef,
                mapOf(
                    "giftsCount" to curGiftsCount + 1L,
                    "giftsPointsTotal" to curGiftsPoints + cost
                )
            )
        }.await()

        ChannelGift(
            id = giftRecordId,
            channelId = channel.id,
            senderId = uid,
            senderUsername = cleanSenderUsername,
            senderAvatarUrl = sender.avatarUrl,
            hostId = channel.ownerUserId,
            giftId = gift.id,
            giftName = gift.nameAr.ifBlank { gift.nameEn },
            giftEmoji = gift.emoji,
            pointsCost = cost,
            amountUsd = split.grossAmountUsd,
            grossAmountUsd = split.grossAmountUsd,
            hostSharePercent = split.hostSharePercent,
            hostPointsEarned = split.hostPointsEarned,
            hostAmountUsd = split.hostAmountUsd,
            appSharePercent = split.appSharePercent,
            appPointsEarned = split.appPointsEarned,
            appAmountUsd = split.appAmountUsd
        )
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "vyora_channels/${channel.id}/gifts", auth)
    }

    // --- Admin Controls ---

    suspend fun adminUpsertChannel(
        channelId: String?,
        name: String,
        description: String,
        category: String,
        ownerUserId: String,
        ownerUsername: String,
        ownerDisplayName: String,
        operatingHours: String,
        upcomingBroadcastNote: String,
        upcomingStartAtLabel: String,
        isActive: Boolean,
        isVisible: Boolean,
        pricePointsPaid: Long,
        externalStreamEnabled: Boolean = false,
        externalStreamType: String = ExternalStreamContentType.NONE.key,
        externalStreamLabel: String = "",
        streamUrl: String = "",
        smartLinkBaseUrl: String = "",
        fallbackDownloadUrl: String = ""
    ): Result<String> = runCatching {
        requireUid()
        val cleanName = name.trim().take(100)
        require(cleanName.isNotEmpty()) { "اسم القناة مطلوب" }
        val resolvedId = channelId?.trim()?.takeIf { it.isNotBlank() }
            ?: ("ch_" + UUID.randomUUID().toString().replace("-", "").take(20))
        require(resolvedId != QuranRadioDefaults.QURAN_RADIO_CHANNEL_ID) {
            "إذاعة القرآن الكريم تُدار من قسم الإعدادات المخصص لها"
        }
        val cleanStreamUrl = streamUrl.trim().take(1000)
        if (externalStreamEnabled || cleanStreamUrl.isNotBlank()) {
            require(cleanStreamUrl.startsWith("https://")) {
                "يرجى إدخال رابط بث مباشر صحيح يبدأ بـ https://"
            }
        }
        val cleanCategory = ChannelCategory.fromKey(category)
            .let { if (it == ChannelCategory.QURAN_RADIO) ChannelCategory.BROADCASTER else it }
            .key
        val cleanExtType = ExternalStreamContentType.fromKey(externalStreamType).let {
            if (externalStreamEnabled && it == ExternalStreamContentType.NONE) ExternalStreamContentType.LIVE_TV else it
        }.key
        val ref = db.collection("vyora_channels").document(resolvedId)
        val existingSnap = runCatching { ref.get().await() }.getOrNull()
        val existingActiveStreamId = existingSnap?.getString("activeLiveStreamId").orEmpty()
        val existingEncrypted = existingSnap?.getBoolean("isEncrypted") == true
        val existingSlug = existingSnap?.getString("smartSlug")?.trim().orEmpty()
        val resolvedSmartSlug = if (existingSlug.isNotBlank()) {
            ChannelShareLinkBuilder.sanitizeSlug(existingSlug, cleanName, resolvedId)
        } else {
            ChannelShareLinkBuilder.generateChannelSlug(cleanName, resolvedId)
        }
        val resolvedSmartLinkUrl = ChannelShareLinkBuilder.buildChannelWebUrl(
            channelId = resolvedId,
            channelName = cleanName,
            category = cleanCategory,
            smartSlug = resolvedSmartSlug,
            baseUrl = smartLinkBaseUrl,
            fallbackDownloadUrl = fallbackDownloadUrl
        ).take(1000)
        val payload = hashMapOf<String, Any>(
            "name" to cleanName,
            "description" to description.trim().take(1000),
            "category" to cleanCategory,
            "ownerUserId" to ownerUserId.trim().take(128),
            "ownerUsername" to ownerUsername.trim().take(60),
            "ownerDisplayName" to ownerDisplayName.trim().take(80),
            "isQuranRadio" to false,
            "isFree" to false,
            "streamUrl" to if (existingEncrypted) "" else cleanStreamUrl,
            "externalStreamEnabled" to externalStreamEnabled,
            "externalStreamType" to cleanExtType,
            "externalStreamLabel" to externalStreamLabel.trim().take(120),
            "isLive" to (externalStreamEnabled || existingActiveStreamId.isNotBlank()),
            "operatingHours" to operatingHours.trim().take(200),
            "upcomingBroadcastNote" to upcomingBroadcastNote.trim().take(400),
            "upcomingStartAtLabel" to upcomingStartAtLabel.trim().take(100),
            "isActive" to isActive,
            "isVisible" to isVisible,
            "pricePointsPaid" to pricePointsPaid.coerceAtLeast(0L),
            "smartSlug" to resolvedSmartSlug,
            "smartLinkUrl" to resolvedSmartLinkUrl,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (existingSnap == null || !existingSnap.exists()) {
            payload["avatarUrl"] = ""
            payload["coverUrl"] = ""
            payload["logoUrl"] = ""
            payload["logoPosition"] = "top_end"
            payload["logoSize"] = "medium"
            payload["broadcastMode"] = "auto_cinema"
            payload["currentMovieId"] = ""
            payload["isPlayingScheduledMovie"] = false
            payload["activeLiveStreamId"] = ""
            payload["viewerCount"] = 0L
            payload["programs"] = emptyList<Map<String, Any>>()
            payload["bumperDurationSec"] = 10L
            payload["packageId"] = ""
            payload["isEncrypted"] = false
            payload["subscriptionPricePoints"] = 100L
            payload["subscriptionDurationDays"] = 30L
            payload["totalSubscribersCount"] = 0L
            payload["totalSubscriptionRevenuePoints"] = 0L
            payload["adRevenueSharePercent"] = 70L
            payload["totalAdImpressions"] = 0L
            payload["totalAdClicks"] = 0L
            payload["totalAdRevenuePoints"] = 0L
            payload["availableEarningsPoints"] = 0L
            payload["withdrawnEarningsPoints"] = 0L
            payload["newsTickerEnabled"] = true
            payload["newsTickerSpeed"] = "medium"
            payload["tickerBlockedByAdmin"] = false
            payload["canManageNewsTicker"] = true
            payload["canUseEncryption"] = true
            payload["canRunAds"] = true
            payload["canUploadMovies"] = true
            payload["isSuspendedByAdmin"] = false
            payload["suspensionReason"] = ""
            payload["pinnedNotificationText"] = ""
            payload["pinnedNotificationAtMs"] = 0L
            payload["giftsCount"] = 0L
            payload["giftsPointsTotal"] = 0L
            payload["createdAt"] = FieldValue.serverTimestamp()
            ref.set(payload).await()
        } else {
            ref.update(payload).await()
        }
        if (cleanStreamUrl.isNotBlank()) {
            runCatching {
                ref.collection("protected").document("stream_config").set(
                    mapOf(
                        "channelId" to resolvedId,
                        "streamUrl" to cleanStreamUrl,
                        "backupStreamUrl" to "",
                        "updatedBy" to requireUid(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
        resolvedId
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "vyora_channels", auth)
    }

    suspend fun adminToggleChannelState(
        channelId: String,
        isActive: Boolean? = null,
        isVisible: Boolean? = null
    ): Result<Unit> = runCatching {
        requireUid()
        val updates = hashMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
        if (isActive != null) updates["isActive"] = isActive
        if (isVisible != null) updates["isVisible"] = isVisible
        db.collection("vyora_channels").document(channelId).update(updates).await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "vyora_channels/$channelId", auth)
    }

    suspend fun adminDeleteChannelAndCollectMediaUrls(channelId: String): Result<List<String>> = runCatching {
        requireUid()
        val cleanId = channelId.trim()
        require(cleanId != QuranRadioDefaults.QURAN_RADIO_CHANNEL_ID) {
            "لا يمكن حذف إذاعة القرآن الكريم؛ يمكنك إيقافها مؤقتاً من الإعدادات."
        }
        val chRef = db.collection("vyora_channels").document(cleanId)
        val collectedUrls = mutableListOf<String>()

        val chSnap = runCatching { chRef.get().await() }.getOrNull()
        if (chSnap != null && chSnap.exists()) {
            listOf("avatarUrl", "coverUrl", "logoUrl").forEach { key ->
                chSnap.getString(key)?.trim()?.takeIf { it.startsWith("https://") }?.let { collectedUrls.add(it) }
            }
        }

        // Delete movies subcollection & collect uploaded media/posters
        runCatching {
            val movSnap = chRef.collection("movies").limit(500).get().await()
            movSnap.documents.forEach { d ->
                d.getString("mediaUrl")?.trim()?.takeIf { it.startsWith("https://") }?.let { collectedUrls.add(it) }
                d.getString("posterUrl")?.trim()?.takeIf { it.startsWith("https://") }?.let { collectedUrls.add(it) }
            }
            movSnap.documents.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
        }

        // Delete ads subcollection & collect media
        runCatching {
            val adsSnap = chRef.collection("ads").limit(500).get().await()
            adsSnap.documents.forEach { d ->
                d.getString("mediaUrl")?.trim()?.takeIf { it.startsWith("https://") }?.let { collectedUrls.add(it) }
            }
            adsSnap.documents.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
        }

        // Delete protected & subscriptions subcollections
        listOf("protected", "subscriptions").forEach { subCol ->
            runCatching {
                val snap = chRef.collection(subCol).limit(500).get().await()
                snap.documents.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }
        }

        // Delete channel news ticker items
        runCatching {
            val newsSnap = db.collection("vyora_tv_news").whereEqualTo("channelId", cleanId).limit(200).get().await()
            newsSnap.documents.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
        }

        chRef.delete().await()
        collectedUrls.distinct()
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.DELETE, "vyora_channels/$channelId", auth)
    }

    suspend fun adminDeleteChannel(channelId: String): Result<Unit> =
        adminDeleteChannelAndCollectMediaUrls(channelId).map { }

    suspend fun adminSaveQuranRadioChannel(
        enabled: Boolean,
        title: String,
        streamUrl: String,
        smartLinkBaseUrl: String = "",
        fallbackDownloadUrl: String = ""
    ): Result<Unit> = runCatching {
        requireUid()
        val cleanTitle = title.trim().ifBlank { QuranRadioDefaults.DEFAULT_TITLE_AR }.take(100)
        val cleanUrl = streamUrl.trim()
            .takeIf { it.startsWith("https://") }
            ?: QuranRadioDefaults.DEFAULT_STREAM_URL
        val quranId = QuranRadioDefaults.QURAN_RADIO_CHANNEL_ID
        val quranSlug = ChannelShareLinkBuilder.generateChannelSlug(cleanTitle, quranId)
        val quranSmartUrl = ChannelShareLinkBuilder.buildChannelWebUrl(
            channelId = quranId,
            channelName = cleanTitle,
            category = ChannelCategory.QURAN_RADIO.key,
            smartSlug = quranSlug,
            baseUrl = smartLinkBaseUrl,
            fallbackDownloadUrl = fallbackDownloadUrl
        ).take(1000)
        val ref = db.collection("vyora_channels").document(quranId)
        val existingSnap = runCatching { ref.get().await() }.getOrNull()
        val payload = hashMapOf<String, Any>(
            "name" to cleanTitle,
            "description" to "بث مباشر متواصل لتلاوات القرآن الكريم على مدار الساعة مجاناً بالكامل لجميع مستخدمي فيورا.",
            "category" to ChannelCategory.QURAN_RADIO.key,
            "ownerUserId" to "",
            "ownerUsername" to "VYORA",
            "ownerDisplayName" to cleanTitle,
            "isQuranRadio" to true,
            "isFree" to true,
            "streamUrl" to cleanUrl.take(1000),
            "externalStreamEnabled" to false,
            "externalStreamType" to ExternalStreamContentType.NONE.key,
            "externalStreamLabel" to "",
            "isLive" to enabled,
            "operatingHours" to QuranRadioDefaults.OPERATING_HOURS_24_7_AR,
            "isActive" to enabled,
            "isVisible" to enabled,
            "pricePointsPaid" to 0L,
            "smartSlug" to quranSlug,
            "smartLinkUrl" to quranSmartUrl,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (existingSnap == null || !existingSnap.exists()) {
            payload["avatarUrl"] = ""
            payload["coverUrl"] = ""
            payload["activeLiveStreamId"] = ""
            payload["viewerCount"] = 0L
            payload["upcomingBroadcastNote"] = ""
            payload["upcomingStartAtLabel"] = ""
            payload["bumperDurationSec"] = 10L
            payload["programs"] = emptyList<Map<String, Any>>()
            payload["packageId"] = ""
            payload["giftsCount"] = 0L
            payload["giftsPointsTotal"] = 0L
            payload["createdAt"] = FieldValue.serverTimestamp()
            ref.set(payload).await()
        } else {
            ref.update(payload).await()
        }
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "vyora_channels/quran_radio", auth)
    }

    suspend fun adminUpsertChannelPackage(
        packageId: String?,
        nameAr: String,
        nameEn: String,
        descriptionAr: String,
        pricePoints: Long,
        features: List<String>,
        services: List<String>,
        benefits: List<String>,
        isActive: Boolean,
        sortOrder: Long
    ): Result<String> = runCatching {
        requireUid()
        val cleanNameAr = nameAr.trim().take(100)
        require(cleanNameAr.isNotEmpty()) { "اسم الباقة مطلوب" }
        val resolvedId = packageId?.trim()?.takeIf { it.isNotBlank() }
            ?: ("pkg_" + UUID.randomUUID().toString().replace("-", "").take(16))
        val payload = mapOf(
            "nameAr" to cleanNameAr,
            "nameEn" to nameEn.trim().ifBlank { cleanNameAr }.take(100),
            "descriptionAr" to descriptionAr.trim().take(600),
            "descriptionEn" to descriptionAr.trim().take(600),
            "pricePoints" to pricePoints.coerceIn(1L, 100_000_000L),
            "features" to features.map { it.trim().take(180) }.filter { it.isNotBlank() }.take(30),
            "services" to services.map { it.trim().take(180) }.filter { it.isNotBlank() }.take(30),
            "benefits" to benefits.map { it.trim().take(180) }.filter { it.isNotBlank() }.take(30),
            "isActive" to isActive,
            "sortOrder" to sortOrder.coerceIn(0L, 10_000L),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("channel_packages").document(resolvedId).set(payload).await()
        resolvedId
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "channel_packages", auth)
    }

    suspend fun adminDeleteChannelPackage(packageId: String): Result<Unit> = runCatching {
        requireUid()
        db.collection("channel_packages").document(packageId).delete().await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.DELETE, "channel_packages/$packageId", auth)
    }
}
