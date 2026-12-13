package com.example.data.repository

import com.example.data.model.AdminSettings
import com.example.data.model.ChannelAd
import com.example.data.model.ChannelBroadcastMode
import com.example.data.model.ChannelCategory
import com.example.data.model.ChannelLedgerEntry
import com.example.data.model.ChannelLogoPosition
import com.example.data.model.ChannelLogoSize
import com.example.data.model.ChannelMovie
import com.example.data.model.ChannelMovieSourceType
import com.example.data.model.ChannelMovieStatus
import com.example.data.model.ChannelNewsItem
import com.example.data.model.ChannelPayoutRequest
import com.example.data.model.ChannelProducer
import com.example.data.model.ChannelContentDraft
import com.example.data.model.ChannelProgram
import com.example.data.model.ChannelProtectedStreamConfig
import com.example.data.model.ChannelRevenueCalculator
import com.example.data.model.ChannelSubscription
import com.example.data.model.ExternalStreamContentType
import com.example.data.model.NewsTickerSpeed
import com.example.data.model.QuranRadioDefaults
import com.example.data.model.StorageGovernancePolicy
import com.example.data.model.UserProfile
import com.example.data.model.VyoraChannel
import com.example.data.remote.FirestoreErrorHandler
import com.example.data.remote.OperationType
import com.example.data.remote.ServerClockSync
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID

class ChannelTvRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth
) {
    val clockSync: ServerClockSync = ServerClockSync(db, auth)

    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Authentication required")

    fun observeOwnerChannels(ownerUserId: String): Flow<List<VyoraChannel>> = callbackFlow {
        if (auth.currentUser == null || ownerUserId.isBlank()) {
            trySend(emptyList())
            awaitClose {}
            return@callbackFlow
        }
        val listener = db.collection("vyora_channels")
            .whereEqualTo("ownerUserId", ownerUserId)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    FirestoreErrorHandler.handleFirestoreError(err, OperationType.LIST, "vyora_channels", auth)
                    return@addSnapshotListener
                }
                val list = snap?.documents
                    ?.mapNotNull { doc ->
                        doc.toObject(VyoraChannel::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                    ?.sortedByDescending { it.createdAt?.seconds ?: 0L }
                    .orEmpty()
                trySend(list)
            }
        awaitClose { listener.remove() }
    }

    fun observeProducerChannelsForUser(userId: String): Flow<List<VyoraChannel>> = callbackFlow {
        if (auth.currentUser == null || userId.isBlank()) {
            trySend(emptyList())
            awaitClose {}
            return@callbackFlow
        }
        val listener = db.collection("vyora_channels")
            .whereArrayContains("producerUids", userId)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    if (err.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        trySend(emptyList())
                        return@addSnapshotListener
                    }
                    FirestoreErrorHandler.handleFirestoreError(err, OperationType.LIST, "vyora_channels", auth)
                    return@addSnapshotListener
                }
                val list = snap?.documents
                    ?.mapNotNull { doc ->
                        doc.toObject(VyoraChannel::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                    ?.sortedByDescending { it.createdAt?.seconds ?: 0L }
                    .orEmpty()
                trySend(list)
            }
        awaitClose { listener.remove() }
    }

    fun observeChannelProducers(channelId: String): Flow<List<ChannelProducer>> = callbackFlow {
        if (auth.currentUser == null || channelId.isBlank() || channelId == QuranRadioDefaults.QURAN_RADIO_CHANNEL_ID) {
            trySend(emptyList())
            awaitClose {}
            return@callbackFlow
        }
        val listener = db.collection("vyora_channels").document(channelId)
            .collection("producers")
            .limit(80)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    if (err.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        trySend(emptyList())
                        return@addSnapshotListener
                    }
                    FirestoreErrorHandler.handleFirestoreError(err, OperationType.LIST, "vyora_channels/$channelId/producers", auth)
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(ChannelProducer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }?.sortedBy { it.displayName.ifBlank { it.username }.lowercase() }.orEmpty()
                trySend(list)
            }
        awaitClose { listener.remove() }
    }

    fun observeChannelContentDrafts(channelId: String): Flow<List<ChannelContentDraft>> = callbackFlow {
        if (auth.currentUser == null || channelId.isBlank() || channelId == QuranRadioDefaults.QURAN_RADIO_CHANNEL_ID) {
            trySend(emptyList())
            awaitClose {}
            return@callbackFlow
        }
        val listener = db.collection("vyora_channels").document(channelId)
            .collection("content_drafts")
            .limit(60)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    if (err.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        trySend(emptyList())
                        return@addSnapshotListener
                    }
                    FirestoreErrorHandler.handleFirestoreError(err, OperationType.LIST, "vyora_channels/$channelId/content_drafts", auth)
                    return@addSnapshotListener
                }
                val nowMs = System.currentTimeMillis()
                val list = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(ChannelContentDraft::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }?.filter { !it.isExpired(nowMs) }
                    ?.sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                    .orEmpty()
                trySend(list)
            }
        awaitClose { listener.remove() }
    }

    fun observeProtectedStreamConfig(channelId: String): Flow<ChannelProtectedStreamConfig?> = callbackFlow {
        if (auth.currentUser == null || channelId.isBlank() || channelId == QuranRadioDefaults.QURAN_RADIO_CHANNEL_ID) {
            trySend(null)
            awaitClose {}
            return@callbackFlow
        }
        val listener = db.collection("vyora_channels").document(channelId)
            .collection("protected").document("stream_config")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    if (err.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        trySend(null)
                        return@addSnapshotListener
                    }
                    FirestoreErrorHandler.handleFirestoreError(err, OperationType.GET, "vyora_channels/$channelId/protected/stream_config", auth)
                    return@addSnapshotListener
                }
                val cfg = snap?.toObject(ChannelProtectedStreamConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                trySend(cfg)
            }
        awaitClose { listener.remove() }
    }

    fun observeChannelMovies(channelId: String): Flow<List<ChannelMovie>> = callbackFlow {
        if (auth.currentUser == null || channelId.isBlank() || channelId == QuranRadioDefaults.QURAN_RADIO_CHANNEL_ID) {
            trySend(emptyList())
            awaitClose {}
            return@callbackFlow
        }
        val listener = db.collection("vyora_channels").document(channelId)
            .collection("movies")
            .orderBy("scheduledStartAtMs", Query.Direction.ASCENDING)
            .limit(120)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    if (err.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        trySend(emptyList())
                        return@addSnapshotListener
                    }
                    FirestoreErrorHandler.handleFirestoreError(err, OperationType.LIST, "vyora_channels/$channelId/movies", auth)
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(ChannelMovie::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }?.sortedWith(
                    compareBy<ChannelMovie> { if (it.sortOrder > 0L) it.sortOrder else Long.MAX_VALUE }
                        .thenBy { it.scheduledStartAtMs }
                        .thenBy { it.id }
                ).orEmpty()
                trySend(list)
            }
        awaitClose { listener.remove() }
    }

    fun observeChannelAds(channelId: String, includeInactive: Boolean): Flow<List<ChannelAd>> = callbackFlow {
        if (auth.currentUser == null || channelId.isBlank() || channelId == QuranRadioDefaults.QURAN_RADIO_CHANNEL_ID) {
            trySend(emptyList())
            awaitClose {}
            return@callbackFlow
        }
        val col = db.collection("vyora_channels").document(channelId).collection("ads")
        val query = if (includeInactive) col else col.whereEqualTo("isActive", true)
        val listener = query.addSnapshotListener { snap, err ->
            if (err != null) {
                FirestoreErrorHandler.handleFirestoreError(err, OperationType.LIST, "vyora_channels/$channelId/ads", auth)
                return@addSnapshotListener
            }
            val list = snap?.documents?.mapNotNull {
                it.toObject(ChannelAd::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }?.sortedByDescending { it.createdAt?.seconds ?: 0L }.orEmpty()
            trySend(list)
        }
        awaitClose { listener.remove() }
    }

    fun observeGlobalNews(): Flow<List<ChannelNewsItem>> = observeNewsForChannel("global")

    fun observeChannelNews(channelId: String): Flow<List<ChannelNewsItem>> = observeNewsForChannel(channelId)

    private fun observeNewsForChannel(channelId: String): Flow<List<ChannelNewsItem>> = callbackFlow {
        if (auth.currentUser == null || channelId.isBlank()) {
            trySend(emptyList())
            awaitClose {}
            return@callbackFlow
        }
        val listener = db.collection("vyora_tv_news")
            .whereEqualTo("channelId", channelId)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    FirestoreErrorHandler.handleFirestoreError(err, OperationType.LIST, "vyora_tv_news", auth)
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(ChannelNewsItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }?.sortedByDescending { it.priority }.orEmpty()
                trySend(list)
            }
        awaitClose { listener.remove() }
    }

    fun observeMySubscription(channelId: String, userId: String): Flow<ChannelSubscription?> = callbackFlow {
        if (auth.currentUser == null || channelId.isBlank() || userId.isBlank() || channelId == QuranRadioDefaults.QURAN_RADIO_CHANNEL_ID) {
            trySend(null)
            awaitClose {}
            return@callbackFlow
        }
        val listener = db.collection("vyora_channels").document(channelId)
            .collection("subscriptions").document(userId)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    FirestoreErrorHandler.handleFirestoreError(err, OperationType.GET, "vyora_channels/$channelId/subscriptions/$userId", auth)
                    return@addSnapshotListener
                }
                val sub = snap?.toObject(ChannelSubscription::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                trySend(sub)
            }
        awaitClose { listener.remove() }
    }

    fun observeChannelSubscribers(channelId: String): Flow<List<ChannelSubscription>> = callbackFlow {
        if (auth.currentUser == null || channelId.isBlank() || channelId == QuranRadioDefaults.QURAN_RADIO_CHANNEL_ID) {
            trySend(emptyList())
            awaitClose {}
            return@callbackFlow
        }
        val listener = db.collection("vyora_channels").document(channelId)
            .collection("subscriptions")
            .limit(100)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    FirestoreErrorHandler.handleFirestoreError(err, OperationType.LIST, "vyora_channels/$channelId/subscriptions", auth)
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(ChannelSubscription::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }?.sortedByDescending { it.expiresAtMs }.orEmpty()
                trySend(list)
            }
        awaitClose { listener.remove() }
    }

    fun observeChannelLedger(channelId: String): Flow<List<ChannelLedgerEntry>> = callbackFlow {
        if (auth.currentUser == null || channelId.isBlank() || channelId == QuranRadioDefaults.QURAN_RADIO_CHANNEL_ID) {
            trySend(emptyList())
            awaitClose {}
            return@callbackFlow
        }
        val listener = db.collection("vyora_channels").document(channelId)
            .collection("ledger")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(80)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    FirestoreErrorHandler.handleFirestoreError(err, OperationType.LIST, "vyora_channels/$channelId/ledger", auth)
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(ChannelLedgerEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.orEmpty()
                trySend(list)
            }
        awaitClose { listener.remove() }
    }

    fun observeChannelPayoutRequests(channelId: String): Flow<List<ChannelPayoutRequest>> = callbackFlow {
        if (auth.currentUser == null || channelId.isBlank() || channelId == QuranRadioDefaults.QURAN_RADIO_CHANNEL_ID) {
            trySend(emptyList())
            awaitClose {}
            return@callbackFlow
        }
        val listener = db.collection("vyora_channels").document(channelId)
            .collection("payout_requests")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(40)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    FirestoreErrorHandler.handleFirestoreError(err, OperationType.LIST, "vyora_channels/$channelId/payout_requests", auth)
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(ChannelPayoutRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.orEmpty()
                trySend(list)
            }
        awaitClose { listener.remove() }
    }

    suspend fun fetchAllPendingPayoutRequestsAdmin(channelIds: List<String>): Result<List<ChannelPayoutRequest>> = runCatching {
        requireUid()
        val all = mutableListOf<ChannelPayoutRequest>()
        for (cid in channelIds.filter { it.isNotBlank() && it != QuranRadioDefaults.QURAN_RADIO_CHANNEL_ID }.take(40)) {
            val snap = db.collection("vyora_channels").document(cid)
                .collection("payout_requests")
                .limit(25)
                .get()
                .await()
            snap.documents.mapNotNullTo(all) {
                it.toObject(ChannelPayoutRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
        }
        all.sortedByDescending { it.createdAt?.seconds ?: 0L }
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "vyora_channels/*/payout_requests", auth)
    }

    // --- Owner Channel Branding & Settings ---

    suspend fun updateChannelLogo(
        channelId: String,
        logoUrl: String,
        logoPosition: String,
        logoSize: String
    ): Result<Unit> = runCatching {
        requireUid()
        require(channelId.isNotBlank() && channelId != QuranRadioDefaults.QURAN_RADIO_CHANNEL_ID)
        val cleanLogo = logoUrl.trim().take(2000)
        require(cleanLogo.isEmpty() || cleanLogo.startsWith("https://")) {
            "رابط الشعار يجب أن يبدأ بـ https://"
        }
        db.collection("vyora_channels").document(channelId)
            .update(
                mapOf(
                    "logoUrl" to cleanLogo,
                    "logoPosition" to ChannelLogoPosition.fromKey(logoPosition).key,
                    "logoSize" to ChannelLogoSize.fromKey(logoSize).key,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "vyora_channels/$channelId", auth)
    }

    suspend fun updateOwnerChannelTvConfig(
        channel: VyoraChannel,
        settings: AdminSettings,
        name: String,
        description: String,
        category: String,
        operatingHours: String,
        externalStreamEnabled: Boolean,
        externalStreamType: String,
        externalStreamLabel: String,
        streamUrl: String,
        backupStreamUrl: String,
        isEncrypted: Boolean,
        subscriptionPricePoints: Long,
        subscriptionDurationDays: Long,
        adRevenueSharePercent: Long,
        newsTickerEnabled: Boolean,
        newsTickerSpeed: String
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        require(!channel.isQuranRadio)
        val cleanName = name.trim().take(100)
        require(cleanName.isNotEmpty()) { "اسم القناة مطلوب" }
        val cleanUrl = streamUrl.trim().take(1000)
        val cleanBackup = backupStreamUrl.trim().take(1000)
        if (externalStreamEnabled || cleanUrl.isNotBlank()) {
            require(cleanUrl.startsWith("https://")) { "يرجى إدخال رابط بث مباشر يبدأ بـ https://" }
        }
        if (cleanBackup.isNotBlank()) {
            require(cleanBackup.startsWith("https://")) { "الرابط الاحتياطي يجب أن يبدأ بـ https://" }
        }

        val effectiveEncrypted = if (channel.canUseEncryption) isEncrypted else channel.isEncrypted
        val minSub = settings.channelSubMinPricePoints.coerceAtLeast(1L)
        val maxSub = settings.channelSubMaxPricePoints.coerceAtLeast(minSub)
        val cleanSubPrice = subscriptionPricePoints.coerceIn(minSub, maxSub)
        val cleanSubDays = subscriptionDurationDays.coerceIn(1L, 3650L)

        val minAdShare = settings.channelAdMinSharePercent.coerceIn(0L, 100L)
        val maxAdShare = settings.channelAdMaxSharePercent.coerceIn(minAdShare, 100L)
        val effectiveAdShare = if (channel.canRunAds) {
            adRevenueSharePercent.coerceIn(minAdShare, maxAdShare)
        } else {
            channel.adRevenueSharePercent
        }
        val effectiveTickerEnabled = if (channel.canManageNewsTicker && !channel.tickerBlockedByAdmin) {
            newsTickerEnabled
        } else {
            channel.newsTickerEnabled
        }

        val cleanCat = ChannelCategory.fromKey(category)
            .let { if (it == ChannelCategory.QURAN_RADIO) ChannelCategory.BROADCASTER else it }.key
        val cleanExtType = ExternalStreamContentType.fromKey(externalStreamType).let {
            if (externalStreamEnabled && it == ExternalStreamContentType.NONE) ExternalStreamContentType.LIVE_TV else it
        }.key

        val publicStreamUrl = if (effectiveEncrypted) "" else cleanUrl
        val chRef = db.collection("vyora_channels").document(channel.id)
        val protectedRef = chRef.collection("protected").document("stream_config")

        db.runBatch { batch ->
            batch.update(
                chRef,
                mapOf(
                    "name" to cleanName,
                    "description" to description.trim().take(1000),
                    "category" to cleanCat,
                    "operatingHours" to operatingHours.trim().take(200),
                    "externalStreamEnabled" to externalStreamEnabled,
                    "externalStreamType" to cleanExtType,
                    "externalStreamLabel" to externalStreamLabel.trim().take(120),
                    "streamUrl" to publicStreamUrl,
                    "isEncrypted" to effectiveEncrypted,
                    "subscriptionPricePoints" to cleanSubPrice,
                    "subscriptionDurationDays" to cleanSubDays,
                    "adRevenueSharePercent" to effectiveAdShare,
                    "newsTickerEnabled" to effectiveTickerEnabled,
                    "newsTickerSpeed" to NewsTickerSpeed.fromKey(newsTickerSpeed).key,
                    "isLive" to (externalStreamEnabled || channel.activeLiveStreamId.isNotBlank() || channel.isPlayingScheduledMovie),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                protectedRef,
                mapOf(
                    "channelId" to channel.id,
                    "streamUrl" to cleanUrl,
                    "backupStreamUrl" to cleanBackup,
                    "updatedBy" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "vyora_channels/${channel.id}", auth)
    }

    // --- Cinema, Series, Programs & Scheduled Live Streams ---

    suspend fun ensureVyoraNewsChannelDocument(): Result<Unit> = runCatching {
        requireUid()
        val ref = db.collection("vyora_channels").document(com.example.data.model.VyoraNewsDefaults.VYORA_NEWS_CHANNEL_ID)
        val snap = ref.get().await()
        if (!snap.exists()) {
            val payload = hashMapOf<String, Any>(
                "name" to com.example.data.model.VyoraNewsDefaults.DEFAULT_TITLE,
                "description" to "القناة الرسمية لـ VYORA TV: مكتبة الأفلام والمسلسلات المجانية المرخصة، البرامج الإخبارية، والبث المباشر المجدول.",
                "category" to ChannelCategory.NEWS_SPORT.key,
                "ownerUserId" to "",
                "ownerUsername" to "VYORA",
                "ownerDisplayName" to com.example.data.model.VyoraNewsDefaults.DEFAULT_TITLE,
                "avatarUrl" to "",
                "coverUrl" to "",
                "logoUrl" to "",
                "logoPosition" to "top_end",
                "logoSize" to "medium",
                "isQuranRadio" to false,
                "isFree" to true,
                "streamUrl" to "",
                "externalStreamEnabled" to false,
                "externalStreamType" to ExternalStreamContentType.NONE.key,
                "externalStreamLabel" to "",
                "broadcastMode" to ChannelBroadcastMode.AUTO_CINEMA.key,
                "currentMovieId" to "",
                "isPlayingScheduledMovie" to false,
                "isLive" to false,
                "activeLiveStreamId" to "",
                "viewerCount" to 0L,
                "operatingHours" to com.example.data.model.VyoraNewsDefaults.OPERATING_HOURS_24_7,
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
                "newsTickerSpeed" to NewsTickerSpeed.MEDIUM.key,
                "tickerBlockedByAdmin" to false,
                "canManageNewsTicker" to true,
                "canUseEncryption" to false,
                "canRunAds" to true,
                "canUploadMovies" to true,
                "isSuspendedByAdmin" to false,
                "suspensionReason" to "",
                "pinnedNotificationText" to "مرحباً بكم في VYORA NEWS — أفلام ومسلسلات مجانية وبرامج على مدار الساعة",
                "pinnedNotificationAtMs" to System.currentTimeMillis(),
                "packageId" to "",
                "pricePointsPaid" to 0L,
                "giftsCount" to 0L,
                "giftsPointsTotal" to 0L,
                "smartSlug" to "vyora-news",
                "smartLinkUrl" to com.example.util.ChannelShareLinkBuilder.buildChannelWebUrl(
                    channelId = com.example.data.model.VyoraNewsDefaults.VYORA_NEWS_CHANNEL_ID,
                    channelName = com.example.data.model.VyoraNewsDefaults.DEFAULT_TITLE,
                    category = ChannelCategory.NEWS_SPORT.key,
                    smartSlug = "vyora-news"
                ),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
        }
        Unit
    }

    suspend fun upsertChannelMovie(
        channel: VyoraChannel,
        existingMovieId: String?,
        title: String,
        description: String,
        posterUrl: String,
        mediaUrl: String,
        backupMediaUrl: String = "",
        mediaKind: String = "movie",
        sourceType: String,
        licenseAttribution: String,
        durationSec: Long,
        scheduledStartAtMs: Long,
        scheduledEndAtMs: Long = 0L,
        isAdminActor: Boolean = false,
        allowConflictOverride: Boolean = false,
        assetId: String = "",
        retainUntilMs: Long = 0L,
        sortOrder: Long = 0L
    ): Result<String> = runCatching {
        val uid = requireUid()
        require(!channel.isQuranRadio)
        val cleanTitle = title.trim().take(150)
        require(cleanTitle.isNotEmpty()) { "عنوان العرض مطلوب" }
        val resolvedType = ChannelMovieSourceType.fromKey(sourceType)
        val cleanType = resolvedType.key

        if (resolvedType.isCloudUploadType() && !isAdminActor && !channel.canUploadMovies) {
            throw IllegalStateException("صلاحية رفع الأفلام والفيديوهات مقيدة من الإدارة لهذه القناة")
        }

        val cleanMediaUrl = mediaUrl.trim().take(2000)
        if (resolvedType.requiresMediaUrl() || cleanMediaUrl.isNotBlank()) {
            require(cleanMediaUrl.startsWith("https://") && cleanMediaUrl.length >= 10) {
                "يرجى إدخال رابط بث أو فيديو صالح يبدأ بـ https://"
            }
        }
        val cleanBackup = backupMediaUrl.trim().take(2000)
        require(cleanBackup.isEmpty() || cleanBackup.startsWith("https://")) {
            "الرابط الاحتياطي يجب أن يبدأ بـ https://"
        }
        val cleanPoster = posterUrl.trim().take(2000)
        require(cleanPoster.isEmpty() || cleanPoster.startsWith("https://")) {
            "رابط البوستر يجب أن يبدأ بـ https://"
        }

        val safeStart = scheduledStartAtMs.coerceAtLeast(1_000L)
        val computedDurationSec = if (scheduledEndAtMs > safeStart) {
            ((scheduledEndAtMs - safeStart) / 1000L).coerceAtLeast(1L)
        } else {
            durationSec
        }
        require(ChannelRevenueCalculator.isValidShortVideoDuration(cleanType, computedDurationSec)) {
            if (cleanType == ChannelMovieSourceType.SHORT_VIDEO.key) {
                "الفيديو القصير يجب ألا تتجاوز مدته 20 دقيقة (1200 ثانية)"
            } else {
                "يرجى إدخال مدة صحيحة للعرض أو البث (من ثانية واحدة حتى 24 ساعة)"
            }
        }
        val safeEnd = if (scheduledEndAtMs > safeStart) scheduledEndAtMs else safeStart + (computedDurationSec * 1000L)

        if (channel.id == com.example.data.model.VyoraNewsDefaults.VYORA_NEWS_CHANNEL_ID && isAdminActor) {
            ensureVyoraNewsChannelDocument()
        }

        // Check schedule conflicts dynamically before saving
        val existingSnap = db.collection("vyora_channels").document(channel.id)
            .collection("movies")
            .limit(120)
            .get()
            .await()
        val existingItems = existingSnap.documents.mapNotNull {
            it.toObject(ChannelMovie::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
        val conflicts = ChannelRevenueCalculator.detectScheduleConflicts(
            candidateStartMs = safeStart,
            candidateEndMs = safeEnd,
            excludeItemId = existingMovieId,
            existingItems = existingItems
        )
        val effectiveOverride = isAdminActor && allowConflictOverride
        if (conflicts.isNotEmpty() && !effectiveOverride) {
            val first = conflicts.first()
            throw IllegalStateException(
                "تعارض في الجدول: يتداخل مع «${first.existingItem.title}» لمدة ${first.overlapMinutes} دقيقة"
            )
        }

        val movieId = existingMovieId?.takeIf { it.isNotBlank() }
            ?: ("mov_" + UUID.randomUUID().toString().replace("-", "").take(16))
        val resolvedSortOrder = if (sortOrder > 0L) {
            sortOrder
        } else {
            existingItems.firstOrNull { it.id == movieId }?.sortOrder?.takeIf { it > 0L }
                ?: ((existingItems.maxOfOrNull { it.sortOrder } ?: 0L) + 1L)
        }

        val payload = hashMapOf<String, Any>(
            "channelId" to channel.id,
            "ownerUserId" to channel.ownerUserId,
            "title" to cleanTitle,
            "description" to description.trim().take(1000),
            "posterUrl" to cleanPoster,
            "mediaUrl" to cleanMediaUrl,
            "backupMediaUrl" to cleanBackup,
            "mediaKind" to mediaKind.trim().ifBlank { "movie" }.take(40),
            "sourceType" to cleanType,
            "licenseAttribution" to licenseAttribution.trim().take(240),
            "durationSec" to computedDurationSec,
            "scheduledStartAtMs" to safeStart,
            "scheduledEndAtMs" to safeEnd,
            "status" to ChannelMovieStatus.SCHEDULED.key,
            "adminConflictOverride" to effectiveOverride,
            "assetId" to assetId.trim().take(128),
            "retainUntilMs" to retainUntilMs.coerceAtLeast(0L),
            "playbackVerifiedSuccess" to false,
            "playbackCompletedAtMs" to 0L,
            "playbackRetryCount" to 0L,
            "lastPlaybackError" to "",
            "sortOrder" to resolvedSortOrder,
            "createdBy" to uid,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val ref = db.collection("vyora_channels").document(channel.id)
            .collection("movies").document(movieId)
        if (existingMovieId.isNullOrBlank()) {
            payload["createdAt"] = FieldValue.serverTimestamp()
        }
        ref.set(payload).await()
        movieId
    }.onFailure { err ->
        if (err is CancellationException) throw err
        if (err !is IllegalStateException && err !is IllegalArgumentException) {
            FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "vyora_channels/${channel.id}/movies", auth)
        }
    }

    suspend fun reorderAndRescheduleChannelMovies(
        channel: VyoraChannel,
        orderedMovies: List<ChannelMovie>,
        bumperDurationSec: Long,
        recalculateSequentialTimes: Boolean,
        anchorStartAtMs: Long = System.currentTimeMillis()
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        require(!channel.isQuranRadio && channel.id.isNotBlank())
        val safeBumperSec = bumperDurationSec.coerceIn(3L, 60L)
        val chRef = db.collection("vyora_channels").document(channel.id)
        val moviesCol = chRef.collection("movies")

        val safeItems = orderedMovies.take(60)
        var cursorMs = anchorStartAtMs.coerceAtLeast(1_000L)
        val finalList = mutableListOf<ChannelMovie>()

        db.runBatch { batch ->
            safeItems.forEachIndexed { idx, mov ->
                val newOrder = (idx + 1).toLong()
                val rawDurSec = mov.effectiveDurationSec().coerceIn(30L, ChannelMovieSourceType.FEATURE_MOVIE_MAX_DURATION_SEC)
                val newStartMs = if (recalculateSequentialTimes || mov.scheduledStartAtMs <= 0L) {
                    cursorMs
                } else {
                    mov.scheduledStartAtMs
                }
                val newEndMs = if (recalculateSequentialTimes || mov.scheduledEndAtMs <= newStartMs) {
                    newStartMs + (rawDurSec * 1000L)
                } else {
                    mov.scheduledEndAtMs
                }
                if (recalculateSequentialTimes || mov.scheduledStartAtMs <= 0L) {
                    cursorMs = newEndMs + (safeBumperSec * 1000L)
                }
                val nextStatus = when {
                    mov.resolvedStatus() == ChannelMovieStatus.CANCELLED -> ChannelMovieStatus.CANCELLED.key
                    recalculateSequentialTimes && (
                        mov.resolvedStatus() == ChannelMovieStatus.COMPLETED ||
                            mov.resolvedStatus() == ChannelMovieStatus.STOPPED_FOR_LIVE
                        ) -> ChannelMovieStatus.SCHEDULED.key
                    else -> mov.status.ifBlank { ChannelMovieStatus.SCHEDULED.key }
                }

                val isSyntheticLegacyProgram = mov.id.startsWith("prog_") && mov.createdBy.isBlank()
                val docId = if (isSyntheticLegacyProgram) {
                    "mov_" + UUID.randomUUID().toString().replace("-", "").take(16)
                } else {
                    mov.id.ifBlank { "mov_" + UUID.randomUUID().toString().replace("-", "").take(16) }
                }
                val updated = mov.copy(
                    id = docId,
                    channelId = channel.id,
                    ownerUserId = channel.ownerUserId,
                    durationSec = rawDurSec,
                    scheduledStartAtMs = newStartMs,
                    scheduledEndAtMs = newEndMs,
                    status = nextStatus,
                    sortOrder = newOrder
                )
                finalList += updated

                if (isSyntheticLegacyProgram || mov.id.isBlank()) {
                    val fullPayload = hashMapOf<String, Any>(
                        "channelId" to channel.id,
                        "ownerUserId" to channel.ownerUserId,
                        "title" to updated.title.trim().take(150),
                        "description" to updated.description.trim().take(1000),
                        "posterUrl" to updated.posterUrl.trim().take(2000),
                        "mediaUrl" to updated.mediaUrl.trim().take(2000),
                        "backupMediaUrl" to updated.backupMediaUrl.trim().take(2000),
                        "mediaKind" to updated.mediaKind.ifBlank { "program" }.take(40),
                        "sourceType" to updated.sourceType.ifBlank { ChannelMovieSourceType.PROGRAM.key },
                        "licenseAttribution" to updated.licenseAttribution.trim().take(240),
                        "durationSec" to rawDurSec,
                        "scheduledStartAtMs" to newStartMs,
                        "scheduledEndAtMs" to newEndMs,
                        "status" to nextStatus,
                        "adminConflictOverride" to false,
                        "assetId" to updated.assetId,
                        "retainUntilMs" to updated.retainUntilMs,
                        "playbackVerifiedSuccess" to false,
                        "playbackCompletedAtMs" to 0L,
                        "playbackRetryCount" to 0L,
                        "lastPlaybackError" to "",
                        "sortOrder" to newOrder,
                        "createdBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    batch.set(moviesCol.document(docId), fullPayload)
                } else {
                    batch.update(
                        moviesCol.document(docId),
                        mapOf(
                            "title" to updated.title.trim().take(150),
                            "description" to updated.description.trim().take(1000),
                            "posterUrl" to updated.posterUrl.trim().take(2000),
                            "mediaUrl" to updated.mediaUrl.trim().take(2000),
                            "durationSec" to rawDurSec,
                            "scheduledStartAtMs" to newStartMs,
                            "scheduledEndAtMs" to newEndMs,
                            "status" to nextStatus,
                            "sortOrder" to newOrder,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            val summaryPrograms = finalList
                .filter { it.resolvedStatus() != ChannelMovieStatus.CANCELLED }
                .take(40)
                .mapIndexed { idx, mov ->
                    val timeFmt = java.text.SimpleDateFormat("HH:mm", java.util.Locale.US)
                    ChannelProgram(
                        id = mov.id,
                        title = mov.title,
                        scheduleDays = "يومياً",
                        startTime = timeFmt.format(java.util.Date(mov.scheduledStartAtMs)),
                        endTime = timeFmt.format(java.util.Date(mov.scheduledEndAtMs)),
                        description = mov.description,
                        posterUrl = mov.posterUrl,
                        startAtMs = mov.scheduledStartAtMs,
                        endAtMs = mov.scheduledEndAtMs,
                        durationMinutes = (mov.durationSec / 60L).coerceIn(1L, 1440L),
                        recurringDays = listOf("daily"),
                        sortOrder = idx,
                        isAutoEnabled = true
                    ).toFirestoreMap()
                }
            val firstUpcoming = finalList.firstOrNull { it.resolvedStatus() != ChannelMovieStatus.CANCELLED }
            val chUpdates = hashMapOf<String, Any>(
                "programs" to summaryPrograms,
                "bumperDurationSec" to safeBumperSec,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (firstUpcoming != null) {
                val timeFmt = java.text.SimpleDateFormat("HH:mm", java.util.Locale.US)
                chUpdates["upcomingStartAtLabel"] = timeFmt.format(java.util.Date(firstUpcoming.scheduledStartAtMs))
                chUpdates["upcomingBroadcastNote"] = firstUpcoming.title.trim().take(400)
            }
            batch.update(chRef, chUpdates)
        }.await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "vyora_channels/${channel.id}/movies", auth)
    }

    suspend fun cancelOrDeleteMovieAndSnapshot(
        channelId: String,
        movieId: String,
        deletePermanently: Boolean
    ): Result<ChannelMovie?> = runCatching {
        requireUid()
        val cleanCh = channelId.trim()
        val cleanMov = movieId.trim()
        val chRef = db.collection("vyora_channels").document(cleanCh)
        val movRef = chRef.collection("movies").document(cleanMov)
        val movieSnapshot = runCatching { movRef.get().await() }.getOrNull()
            ?.toObject(ChannelMovie::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

        if (deletePermanently) {
            val chSnap = runCatching { chRef.get().await() }.getOrNull()
            val channel = chSnap?.toObject(VyoraChannel::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            db.runBatch { batch ->
                batch.delete(movRef)
                if (channel != null) {
                    val remainingPrograms = channel.programs.filterNot { it.id == cleanMov }
                    val nextFirst = remainingPrograms.firstOrNull()
                    val updates = hashMapOf<String, Any>(
                        "programs" to remainingPrograms.map { it.toFirestoreMap() },
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (nextFirst != null) {
                        updates["upcomingStartAtLabel"] = nextFirst.startTime
                        updates["upcomingBroadcastNote"] = nextFirst.title.trim().take(400)
                    } else if (channel.programs.any { it.id == cleanMov }) {
                        updates["upcomingStartAtLabel"] = ""
                        updates["upcomingBroadcastNote"] = ""
                    }
                    batch.update(chRef, updates)
                }
            }.await()
        } else {
            movRef.update(
                mapOf(
                    "status" to ChannelMovieStatus.CANCELLED.key,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        movieSnapshot
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "vyora_channels/$channelId/movies/$movieId", auth)
    }

    suspend fun cancelOrDeleteMovie(channelId: String, movieId: String, deletePermanently: Boolean): Result<Unit> =
        cancelOrDeleteMovieAndSnapshot(channelId, movieId, deletePermanently).map { }

    suspend fun triggerInstantLiveOverride(channel: VyoraChannel, liveStreamId: String = ""): Result<Unit> = runCatching {
        requireUid()
        require(!channel.isQuranRadio)
        val chRef = db.collection("vyora_channels").document(channel.id)
        val activeMoviesSnap = runCatching {
            chRef.collection("movies")
                .whereIn("status", listOf(ChannelMovieStatus.SCHEDULED.key, ChannelMovieStatus.PLAYING.key))
                .get()
                .await()
        }.getOrNull()
        val nowMs = System.currentTimeMillis()
        db.runBatch { batch ->
            batch.update(
                chRef,
                mapOf(
                    "broadcastMode" to ChannelBroadcastMode.LIVE_OVERRIDE.key,
                    "isPlayingScheduledMovie" to false,
                    "currentMovieId" to "",
                    "isLive" to true,
                    "activeLiveStreamId" to liveStreamId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            activeMoviesSnap?.documents?.forEach { doc ->
                val start = doc.getLong("scheduledStartAtMs") ?: 0L
                val end = doc.getLong("scheduledEndAtMs") ?: 0L
                if (nowMs in start..end) {
                    batch.update(
                        doc.reference,
                        mapOf(
                            "status" to ChannelMovieStatus.STOPPED_FOR_LIVE.key,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
        }.await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "vyora_channels/${channel.id}", auth)
    }

    suspend fun resumeAutoCinemaMode(channel: VyoraChannel): Result<Unit> = runCatching {
        requireUid()
        require(!channel.isQuranRadio)
        db.collection("vyora_channels").document(channel.id)
            .update(
                mapOf(
                    "broadcastMode" to ChannelBroadcastMode.AUTO_CINEMA.key,
                    "activeLiveStreamId" to "",
                    "isLive" to channel.hasActiveExternalStream(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "vyora_channels/${channel.id}", auth)
    }

    // --- News Ticker ---

    suspend fun upsertNewsItem(
        channelId: String,
        existingId: String?,
        text: String,
        startAtMs: Long,
        endAtMs: Long,
        isActive: Boolean,
        priority: Long = 10L
    ): Result<String> = runCatching {
        val uid = requireUid()
        val cleanText = text.trim().take(300)
        require(cleanText.length >= 2) { "نص الخبر قصير جداً" }
        val newsId = existingId?.takeIf { it.isNotBlank() }
            ?: ("news_" + UUID.randomUUID().toString().replace("-", "").take(16))
        val payload = hashMapOf<String, Any>(
            "channelId" to channelId.trim(),
            "authorId" to uid,
            "text" to cleanText,
            "startAtMs" to startAtMs.coerceAtLeast(0L),
            "endAtMs" to endAtMs.coerceAtLeast(0L),
            "isActive" to isActive,
            "priority" to priority.coerceIn(1L, 100L),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (existingId.isNullOrBlank()) {
            payload["createdAt"] = FieldValue.serverTimestamp()
        }
        db.collection("vyora_tv_news").document(newsId).set(payload).await()
        newsId
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "vyora_tv_news", auth)
    }

    suspend fun deleteNewsItem(newsId: String): Result<Unit> = runCatching {
        requireUid()
        db.collection("vyora_tv_news").document(newsId).delete().await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.DELETE, "vyora_tv_news/$newsId", auth)
    }

    // --- Per-Channel Isolated Ads ---

    suspend fun upsertChannelAd(
        channel: VyoraChannel,
        existingAd: ChannelAd?,
        title: String,
        bodyText: String,
        mediaType: String,
        mediaUrl: String,
        placement: String,
        ctaUrl: String,
        startAtMs: Long,
        endAtMs: Long,
        displayDurationSec: Long,
        maxRepeats: Long,
        repeatIntervalSec: Long,
        isActive: Boolean,
        ownerSharePercent: Long
    ): Result<String> = runCatching {
        val uid = requireUid()
        require(!channel.isQuranRadio)
        val cleanTitle = title.trim().take(120)
        require(cleanTitle.isNotEmpty()) { "عنوان الإعلان مطلوب" }
        val cleanMediaUrl = mediaUrl.trim().take(2000)
        require(cleanMediaUrl.isEmpty() || cleanMediaUrl.startsWith("https://")) {
            "رابط وسائط الإعلان يجب أن يبدأ بـ https://"
        }
        val cleanCta = ctaUrl.trim().take(500)
        require(cleanCta.isEmpty() || cleanCta.startsWith("http://") || cleanCta.startsWith("https://")) {
            "رابط الإعلان يجب أن يبدأ بـ https://"
        }
        val adId = existingAd?.id?.takeIf { it.isNotBlank() }
            ?: ("ad_" + UUID.randomUUID().toString().replace("-", "").take(16))

        val payload = hashMapOf<String, Any>(
            "channelId" to channel.id,
            "ownerUserId" to (existingAd?.ownerUserId?.ifBlank { uid } ?: channel.ownerUserId.ifBlank { uid }),
            "title" to cleanTitle,
            "bodyText" to bodyText.trim().take(500),
            "mediaType" to mediaType,
            "mediaUrl" to cleanMediaUrl,
            "placement" to placement,
            "ctaUrl" to cleanCta,
            "startAtMs" to startAtMs.coerceAtLeast(0L),
            "endAtMs" to endAtMs.coerceAtLeast(0L),
            "displayDurationSec" to displayDurationSec.coerceIn(3L, 60L),
            "maxRepeats" to maxRepeats.coerceIn(1L, 50L),
            "repeatIntervalSec" to repeatIntervalSec.coerceIn(15L, 7200L),
            "isActive" to isActive,
            "impressionsCount" to (existingAd?.impressionsCount ?: 0L),
            "clicksCount" to (existingAd?.clicksCount ?: 0L),
            "earnedPoints" to (existingAd?.earnedPoints ?: 0L),
            "ownerSharePercent" to ownerSharePercent.coerceIn(0L, 100L),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (existingAd == null) {
            payload["createdAt"] = FieldValue.serverTimestamp()
        }
        db.collection("vyora_channels").document(channel.id)
            .collection("ads").document(adId)
            .set(payload)
            .await()
        adId
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "vyora_channels/${channel.id}/ads", auth)
    }

    suspend fun deleteChannelAdAndSnapshot(channelId: String, adId: String): Result<ChannelAd?> = runCatching {
        requireUid()
        val ref = db.collection("vyora_channels").document(channelId.trim())
            .collection("ads").document(adId.trim())
        val existing = runCatching { ref.get().await() }.getOrNull()
            ?.toObject(ChannelAd::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        ref.delete().await()
        existing
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.DELETE, "vyora_channels/$channelId/ads/$adId", auth)
    }

    suspend fun deleteChannelAd(channelId: String, adId: String): Result<Unit> =
        deleteChannelAdAndSnapshot(channelId, adId).map { }

    suspend fun recordChannelAdMetric(
        channelId: String,
        adId: String,
        isClick: Boolean,
        settings: AdminSettings
    ): Result<Unit> = runCatching {
        requireUid()
        if (channelId.isBlank() || adId.isBlank() || channelId == QuranRadioDefaults.QURAN_RADIO_CHANNEL_ID) return@runCatching
        val gross = (if (isClick) settings.channelAdClickRewardPoints else settings.channelAdImpressionRewardPoints)
            .coerceIn(0L, 50L)
        val chRef = db.collection("vyora_channels").document(channelId)
        val adRef = chRef.collection("ads").document(adId)
        val ledgerId = "adl_" + UUID.randomUUID().toString().replace("-", "").take(18)
        val ledgerRef = chRef.collection("ledger").document(ledgerId)

        db.runTransaction { tx ->
            val chSnap = tx.get(chRef)
            val adSnap = tx.get(adRef)
            if (!chSnap.exists() || !adSnap.exists()) return@runTransaction
            if (chSnap.getBoolean("isActive") != true || adSnap.getBoolean("isActive") != true) return@runTransaction
            val ownerId = chSnap.getString("ownerUserId").orEmpty()
            val adShare = adSnap.getLong("ownerSharePercent")
                ?: chSnap.getLong("adRevenueSharePercent")
                ?: settings.channelAdDefaultSharePercent
            val split = ChannelRevenueCalculator.splitRevenue(
                grossPoints = gross,
                ownerSharePercent = adShare,
                minSharePercent = settings.channelAdMinSharePercent,
                maxSharePercent = settings.channelAdMaxSharePercent
            )
            val curImpr = adSnap.getLong("impressionsCount") ?: 0L
            val curClk = adSnap.getLong("clicksCount") ?: 0L
            val curEarned = adSnap.getLong("earnedPoints") ?: 0L
            tx.update(
                adRef,
                mapOf(
                    "impressionsCount" to (curImpr + if (isClick) 0L else 1L),
                    "clicksCount" to (curClk + if (isClick) 1L else 0L),
                    "earnedPoints" to (curEarned + split.ownerPoints),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val chImpr = chSnap.getLong("totalAdImpressions") ?: 0L
            val chClk = chSnap.getLong("totalAdClicks") ?: 0L
            val chAdRev = chSnap.getLong("totalAdRevenuePoints") ?: 0L
            val chAvail = chSnap.getLong("availableEarningsPoints") ?: 0L
            tx.update(
                chRef,
                mapOf(
                    "totalAdImpressions" to (chImpr + if (isClick) 0L else 1L),
                    "totalAdClicks" to (chClk + if (isClick) 1L else 0L),
                    "totalAdRevenuePoints" to (chAdRev + split.ownerPoints),
                    "availableEarningsPoints" to (chAvail + split.ownerPoints),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (ownerId.isNotBlank() && gross > 0L) {
                tx.set(
                    ledgerRef,
                    mapOf(
                        "channelId" to channelId,
                        "ownerUserId" to ownerId,
                        "type" to "ad_revenue",
                        "grossPoints" to split.grossPoints,
                        "ownerSharePercent" to split.ownerSharePercent,
                        "ownerPoints" to split.ownerPoints,
                        "platformPoints" to split.platformPoints,
                        "description" to (if (isClick) "نقرة إعلان قناة" else "مشاهدة إعلان قناة"),
                        "referenceId" to adId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }.await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
    }

    // --- Encrypted Subscriptions & Revenue Accounting ---

    suspend fun subscribeToChannel(
        channel: VyoraChannel,
        subscriber: UserProfile,
        settings: AdminSettings,
        nowMs: Long
    ): Result<ChannelSubscription> = runCatching {
        val uid = requireUid()
        require(!channel.isQuranRadio) { "إذاعة القرآن الكريم مجانية بالكامل" }
        require(channel.ownerUserId != uid) { "لا يمكنك الاشتراك في قناتك" }
        val price = channel.subscriptionPricePoints.coerceAtLeast(1L)
        val durationDays = channel.subscriptionDurationDays.coerceIn(1L, 3650L)
        val ownerPercent = (100L - settings.channelSubPlatformPercent.coerceIn(0L, 100L)).coerceIn(0L, 100L)
        val split = ChannelRevenueCalculator.splitRevenue(price, ownerPercent)
        val safePointUsd = settings.pointValueUsd.coerceIn(0.0001, 1.0)
        val amountUsd = Math.round((price * safePointUsd) * 10000.0) / 10000.0
        val appAmountUsd = Math.round((split.platformPoints * safePointUsd) * 10000.0) / 10000.0

        val chRef = db.collection("vyora_channels").document(channel.id)
        val subRef = chRef.collection("subscriptions").document(uid)
        val walletRef = db.collection("wallets").document(uid)
        val txRef = walletRef.collection("transactions").document(UUID.randomUUID().toString().replace("-", ""))
        val entryId = "sub_" + UUID.randomUUID().toString().replace("-", "").take(18)
        val ledgerRef = chRef.collection("ledger").document(entryId)
        val appRevRef = db.collection("app_revenue").document(entryId)
        var resultingExpiresAtMs = nowMs + durationDays * 86_400_000L

        db.runTransaction { tx ->
            val walletSnap = tx.get(walletRef)
            val chSnap = tx.get(chRef)
            val existingSubSnap = tx.get(subRef)
            require(chSnap.exists() && chSnap.getBoolean("isActive") == true && chSnap.getBoolean("isSuspendedByAdmin") != true) {
                "القناة غير متاحة حالياً للاشتراك"
            }
            val curPts = (walletSnap.getLong("points") ?: 0L).coerceAtLeast(0L)
            val curUsd = (walletSnap.getDouble("balanceUsd") ?: 0.0).coerceAtLeast(0.0)
            if (!walletSnap.exists() || curPts < price) {
                throw IllegalStateException("INSUFFICIENT_BALANCE:$curPts:$price")
            }
            val existingExp = if (existingSubSnap.exists() && existingSubSnap.getBoolean("isActive") == true) {
                existingSubSnap.getLong("expiresAtMs")
            } else null
            val wasAlreadySub = existingSubSnap.exists()
            resultingExpiresAtMs = ChannelRevenueCalculator.computeSubscriptionExpiry(existingExp, durationDays, nowMs)

            tx.update(
                walletRef,
                mapOf(
                    "points" to (curPts - price).coerceAtLeast(0L),
                    "balanceUsd" to Math.round((curUsd - amountUsd).coerceAtLeast(0.0) * 10000.0) / 10000.0,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            tx.set(
                txRef,
                mapOf(
                    "userId" to uid,
                    "type" to "channel_subscription",
                    "pointsDelta" to -price,
                    "amountDelta" to -amountUsd,
                    "description" to "اشتراك قناة VYORA TV: ${channel.name}".take(300),
                    "channelId" to channel.id,
                    "status" to "completed",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            tx.set(
                subRef,
                mapOf(
                    "channelId" to channel.id,
                    "userId" to uid,
                    "username" to subscriber.username.ifBlank { "viewer_${uid.take(6)}" }.take(60),
                    "pricePointsPaid" to price,
                    "ownerPointsEarned" to split.ownerPoints,
                    "appPointsEarned" to split.platformPoints,
                    "startedAtMs" to nowMs,
                    "expiresAtMs" to resultingExpiresAtMs,
                    "isActive" to true,
                    "createdAt" to (existingSubSnap.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val curSubsCount = chSnap.getLong("totalSubscribersCount") ?: 0L
            val curSubRev = chSnap.getLong("totalSubscriptionRevenuePoints") ?: 0L
            val curAvail = chSnap.getLong("availableEarningsPoints") ?: 0L
            tx.update(
                chRef,
                mapOf(
                    "totalSubscribersCount" to (curSubsCount + if (wasAlreadySub) 0L else 1L),
                    "totalSubscriptionRevenuePoints" to (curSubRev + split.ownerPoints),
                    "availableEarningsPoints" to (curAvail + split.ownerPoints),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            tx.set(
                ledgerRef,
                mapOf(
                    "channelId" to channel.id,
                    "ownerUserId" to channel.ownerUserId,
                    "type" to "subscription_income",
                    "grossPoints" to price,
                    "ownerSharePercent" to split.ownerSharePercent,
                    "ownerPoints" to split.ownerPoints,
                    "platformPoints" to split.platformPoints,
                    "description" to "اشتراك @${subscriber.username.ifBlank { uid.take(6) }}".take(300),
                    "referenceId" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            tx.set(
                appRevRef,
                mapOf(
                    "giftId" to entryId,
                    "streamId" to "",
                    "channelId" to channel.id,
                    "senderId" to uid,
                    "hostId" to channel.ownerUserId,
                    "grossPoints" to price,
                    "hostPoints" to split.ownerPoints,
                    "appPointsEarned" to split.platformPoints,
                    "appSharePercent" to (100L - split.ownerSharePercent),
                    "amountUsd" to appAmountUsd,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()

        ChannelSubscription(
            id = uid,
            channelId = channel.id,
            userId = uid,
            username = subscriber.username,
            pricePointsPaid = price,
            ownerPointsEarned = split.ownerPoints,
            appPointsEarned = split.platformPoints,
            startedAtMs = nowMs,
            expiresAtMs = resultingExpiresAtMs,
            isActive = true
        )
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "vyora_channels/${channel.id}/subscriptions", auth)
    }

    suspend fun transferEarningsToWallet(
        channelId: String,
        points: Long,
        pointValueUsd: Double
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        require(points >= 1L) { "أدخل عدد نقاط صحيح" }
        val safePointUsd = pointValueUsd.coerceIn(0.0001, 1.0)
        val transferUsd = Math.round((points * safePointUsd) * 10000.0) / 10000.0
        val ledgerId = "tr_" + UUID.randomUUID().toString().replace("-", "").take(18)

        val chRef = db.collection("vyora_channels").document(channelId)
        val ledgerRef = chRef.collection("ledger").document(ledgerId)
        val walletRef = db.collection("wallets").document(uid)
        val walletTxRef = walletRef.collection("transactions").document(UUID.randomUUID().toString().replace("-", ""))

        db.runTransaction { tx ->
            val chSnap = tx.get(chRef)
            val walletSnap = tx.get(walletRef)
            val avail = chSnap.getLong("availableEarningsPoints") ?: 0L
            val withdrawn = chSnap.getLong("withdrawnEarningsPoints") ?: 0L
            require(avail >= points) { "رصيد أرباح القناة المتاح ($avail نقطة) غير كافٍ" }

            val curPts = walletSnap.getLong("points") ?: 0L
            val curUsd = walletSnap.getDouble("balanceUsd") ?: 0.0
            val curEarnedUsd = walletSnap.getDouble("totalEarnedUsd") ?: 0.0

            tx.update(
                chRef,
                mapOf(
                    "availableEarningsPoints" to (avail - points),
                    "withdrawnEarningsPoints" to (withdrawn + points),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            tx.set(
                ledgerRef,
                mapOf(
                    "channelId" to channelId,
                    "ownerUserId" to uid,
                    "type" to "payout_withdrawal",
                    "grossPoints" to points,
                    "ownerSharePercent" to 100L,
                    "ownerPoints" to points,
                    "platformPoints" to 0L,
                    "description" to "تحويل أرباح القناة إلى المحفظة الشخصية",
                    "referenceId" to ledgerId,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            if (walletSnap.exists()) {
                tx.update(
                    walletRef,
                    mapOf(
                        "points" to (curPts + points),
                        "balanceUsd" to Math.round((curUsd + transferUsd) * 10000.0) / 10000.0,
                        "totalEarnedUsd" to Math.round((curEarnedUsd + transferUsd) * 10000.0) / 10000.0,
                        "lastChannelPayoutChannelId" to channelId,
                        "lastChannelPayoutTxId" to ledgerId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                tx.set(
                    walletRef,
                    mapOf(
                        "userId" to uid,
                        "points" to points,
                        "balanceUsd" to transferUsd,
                        "totalEarnedUsd" to transferUsd,
                        "lastChannelPayoutChannelId" to channelId,
                        "lastChannelPayoutTxId" to ledgerId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            tx.set(
                walletTxRef,
                mapOf(
                    "userId" to uid,
                    "type" to "channel_earnings_transfer",
                    "pointsDelta" to points,
                    "amountDelta" to transferUsd,
                    "description" to "تحويل أرباح قناة VYORA TV إلى المحفظة",
                    "channelId" to channelId,
                    "giftId" to ledgerId,
                    "status" to "completed",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "vyora_channels/$channelId/ledger", auth)
    }

    suspend fun requestExternalPayout(
        channelId: String,
        points: Long,
        method: String,
        accountDetails: String,
        pointValueUsd: Double
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        require(points >= 1L) { "أدخل عدد نقاط صحيح" }
        val cleanDetails = accountDetails.trim().take(240)
        require(cleanDetails.isNotEmpty()) { "أدخل بيانات الحساب أو المحفظة" }
        val amountUsd = (Math.round((points * pointValueUsd.coerceIn(0.0001, 1.0)) * 100.0) / 100.0).coerceAtLeast(0.01)
        val reqId = "pay_" + UUID.randomUUID().toString().replace("-", "").take(18)

        val chRef = db.collection("vyora_channels").document(channelId)
        val reqRef = chRef.collection("payout_requests").document(reqId)

        db.runTransaction { tx ->
            val chSnap = tx.get(chRef)
            val avail = chSnap.getLong("availableEarningsPoints") ?: 0L
            val withdrawn = chSnap.getLong("withdrawnEarningsPoints") ?: 0L
            require(avail >= points) { "الرصيد المتاح ($avail نقطة) غير كافٍ" }
            tx.update(
                chRef,
                mapOf(
                    "availableEarningsPoints" to (avail - points),
                    "withdrawnEarningsPoints" to (withdrawn + points),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            tx.set(
                reqRef,
                mapOf(
                    "channelId" to channelId,
                    "ownerUserId" to uid,
                    "pointsRequested" to points,
                    "amountUsd" to amountUsd,
                    "method" to method,
                    "accountDetails" to cleanDetails,
                    "status" to "pending",
                    "reviewedBy" to "",
                    "reviewNote" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "vyora_channels/$channelId/payout_requests", auth)
    }

    suspend fun pinAndBroadcastChannelAlert(
        channel: VyoraChannel,
        actor: UserProfile,
        message: String
    ): Result<Unit> = runCatching {
        requireUid()
        require(!channel.isQuranRadio)
        val clean = message.trim().take(240)
        require(clean.isNotEmpty()) { "أدخل نص الإشعار" }
        db.collection("vyora_channels").document(channel.id)
            .update(
                mapOf(
                    "pinnedNotificationText" to clean,
                    "pinnedNotificationAtMs" to System.currentTimeMillis(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        NotificationRepository.fanOutToFollowers(
            db = db,
            actor = actor,
            type = "vyora_tv_channel",
            targetId = channel.id,
            message = "${channel.name}: $clean"
        )
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "vyora_channels/${channel.id}", auth)
    }

    // --- Admin Controls ---

    suspend fun adminUpdateChannelGovernance(
        channelId: String,
        canManageNewsTicker: Boolean,
        tickerBlockedByAdmin: Boolean,
        canUseEncryption: Boolean,
        canRunAds: Boolean,
        canUploadMovies: Boolean,
        isSuspendedByAdmin: Boolean,
        suspensionReason: String
    ): Result<Unit> = runCatching {
        requireUid()
        require(channelId != QuranRadioDefaults.QURAN_RADIO_CHANNEL_ID)
        db.collection("vyora_channels").document(channelId)
            .update(
                mapOf(
                    "canManageNewsTicker" to canManageNewsTicker,
                    "tickerBlockedByAdmin" to tickerBlockedByAdmin,
                    "canUseEncryption" to canUseEncryption,
                    "canRunAds" to canRunAds,
                    "canUploadMovies" to canUploadMovies,
                    "isSuspendedByAdmin" to isSuspendedByAdmin,
                    "suspensionReason" to suspensionReason.trim().take(240),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "vyora_channels/$channelId", auth)
    }

    suspend fun adminReviewChannelPayout(
        payout: ChannelPayoutRequest,
        approve: Boolean,
        reviewNote: String
    ): Result<Unit> = runCatching {
        val adminUid = requireUid()
        val reqRef = db.collection("vyora_channels").document(payout.channelId)
            .collection("payout_requests").document(payout.id)
        val chRef = db.collection("vyora_channels").document(payout.channelId)
        db.runTransaction { tx ->
            val snap = tx.get(reqRef)
            val chSnap = tx.get(chRef)
            require(snap.exists() && snap.getString("status") == "pending") { "الطلب تمت مراجعته مسبقاً" }
            tx.update(
                reqRef,
                mapOf(
                    "status" to if (approve) "approved" else "rejected",
                    "reviewedBy" to adminUid,
                    "reviewNote" to reviewNote.trim().take(240),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (!approve && chSnap.exists()) {
                val curAvail = chSnap.getLong("availableEarningsPoints") ?: 0L
                val curWithdrawn = chSnap.getLong("withdrawnEarningsPoints") ?: 0L
                tx.update(
                    chRef,
                    mapOf(
                        "availableEarningsPoints" to (curAvail + payout.pointsRequested),
                        "withdrawnEarningsPoints" to (curWithdrawn - payout.pointsRequested).coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }.await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "vyora_channels/${payout.channelId}/payout_requests/${payout.id}", auth)
    }

    // --- Channel Producers & Content Prep Studio (7-day drafts) ---

    suspend fun upsertChannelProducer(
        channel: VyoraChannel,
        targetUser: UserProfile,
        roleTitle: String,
        specialty: String,
        canAddPrograms: Boolean,
        canEditSchedule: Boolean,
        canStartLive: Boolean
    ): Result<Unit> = runCatching {
        val actorUid = requireUid()
        require(!channel.isQuranRadio)
        val cleanTargetUid = (targetUser.userId.ifBlank { targetUser.id }).trim()
        require(cleanTargetUid.isNotBlank() && cleanTargetUid != channel.ownerUserId) {
            "لا يمكن إضافة مالك القناة كمعد برامج"
        }
        val cleanRole = roleTitle.trim().take(80).ifBlank { "معد برامج" }
        val cleanSpec = specialty.trim().take(80)
        val chRef = db.collection("vyora_channels").document(channel.id)
        val prodRef = chRef.collection("producers").document(cleanTargetUid)
        val existingSnap = runCatching { prodRef.get().await() }.getOrNull()
        val hasPermissions = canAddPrograms || canEditSchedule || canStartLive

        val payload = hashMapOf<String, Any>(
            "userId" to cleanTargetUid,
            "channelId" to channel.id,
            "username" to targetUser.username.trim().take(80),
            "displayName" to targetUser.displayName.trim().ifBlank { targetUser.username }.take(100),
            "avatarUrl" to targetUser.avatarUrl.trim().take(2000),
            "roleTitle" to cleanRole,
            "specialty" to cleanSpec,
            "canAddPrograms" to canAddPrograms,
            "canEditSchedule" to canEditSchedule,
            "canStartLive" to canStartLive,
            "addedByUid" to actorUid,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (existingSnap == null || !existingSnap.exists()) {
            payload["createdAt"] = FieldValue.serverTimestamp()
        }

        val batch = db.batch()
        batch.set(prodRef, payload)
        batch.update(
            chRef,
            mapOf(
                "producerUids" to if (hasPermissions) FieldValue.arrayUnion(cleanTargetUid) else FieldValue.arrayRemove(cleanTargetUid),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "vyora_channels/${channel.id}/producers", auth)
    }

    suspend fun removeChannelProducer(channelId: String, targetUserId: String): Result<Unit> = runCatching {
        requireUid()
        val cleanCh = channelId.trim()
        val cleanUid = targetUserId.trim()
        require(cleanCh.isNotBlank() && cleanUid.isNotBlank())
        val chRef = db.collection("vyora_channels").document(cleanCh)
        val prodRef = chRef.collection("producers").document(cleanUid)
        val batch = db.batch()
        batch.delete(prodRef)
        batch.update(
            chRef,
            mapOf(
                "producerUids" to FieldValue.arrayRemove(cleanUid),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.DELETE, "vyora_channels/$channelId/producers/$targetUserId", auth)
    }

    suspend fun saveChannelContentDraft(
        channel: VyoraChannel,
        actor: UserProfile,
        title: String,
        draftType: String,
        mediaUrl: String,
        thumbnailUrl: String = "",
        audioUrl: String = "",
        audioTitle: String = "",
        photoUrls: List<String> = emptyList(),
        durationSec: Long = 30L,
        assetId: String = "",
        existingDraftId: String = ""
    ): Result<ChannelContentDraft> = runCatching {
        val uid = requireUid()
        require(!channel.isQuranRadio)
        val cleanTitle = title.trim().ifBlank { "مسودة ${channel.name}" }.take(140)
        val cleanMediaUrl = mediaUrl.trim().take(2000)
        require(cleanMediaUrl.startsWith("https://")) { "يجب رفع الملف السحابي قبل حفظ المسودة" }
        val nowMs = System.currentTimeMillis()
        val expiresAtMs = StorageGovernancePolicy.resolveContentDraftExpiresAtMs(nowMs)
        val draftId = existingDraftId.trim().takeIf { it.isNotBlank() }
            ?: ("cdft_" + UUID.randomUUID().toString().replace("-", "").take(18))

        val draft = ChannelContentDraft(
            id = draftId,
            channelId = channel.id,
            ownerUserId = channel.ownerUserId,
            createdByUid = uid,
            createdByName = actor.displayName.ifBlank { actor.username }.take(100),
            title = cleanTitle,
            draftType = draftType.trim().ifBlank { "video_montage" }.take(40),
            mediaUrl = cleanMediaUrl,
            thumbnailUrl = thumbnailUrl.trim().take(2000),
            audioUrl = audioUrl.trim().take(2000),
            audioTitle = audioTitle.trim().take(120),
            photoUrls = photoUrls.map { it.trim().take(2000) }.filter { it.startsWith("https://") }.take(20),
            durationSec = durationSec.coerceIn(3L, 7200L),
            retentionDays = 7L,
            expiresAtMs = expiresAtMs,
            assetId = assetId.trim().take(128),
            status = "saved"
        )
        val payload = HashMap<String, Any>(draft.toFirestoreMap()).apply {
            put("updatedAt", FieldValue.serverTimestamp())
            if (existingDraftId.isBlank()) {
                put("createdAt", FieldValue.serverTimestamp())
            }
        }
        db.collection("vyora_channels").document(channel.id)
            .collection("content_drafts").document(draftId)
            .set(payload)
            .await()
        draft
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "vyora_channels/${channel.id}/content_drafts", auth)
    }

    suspend fun deleteChannelContentDraftAndSnapshot(
        channelId: String,
        draftId: String
    ): Result<ChannelContentDraft?> = runCatching {
        requireUid()
        val ref = db.collection("vyora_channels").document(channelId.trim())
            .collection("content_drafts").document(draftId.trim())
        val existing = runCatching { ref.get().await() }.getOrNull()
            ?.toObject(ChannelContentDraft::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        ref.delete().await()
        existing
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.DELETE, "vyora_channels/$channelId/content_drafts/$draftId", auth)
    }
}
