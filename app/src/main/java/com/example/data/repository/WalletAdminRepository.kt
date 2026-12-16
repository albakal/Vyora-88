package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.AdCampaign
import com.example.data.model.AdminAccessState
import com.example.data.model.AdminRole
import com.example.data.model.AdminSettings
import com.example.data.model.AppRevenueEntry
import com.example.data.model.AppVersionComparator
import com.example.data.model.BackupStorageHealthSnapshot
import com.example.data.model.CloudStoragePool
import com.example.data.model.GiftCatalogEntry
import com.example.data.model.LiveGiftCatalog
import com.example.data.model.LiveStream
import com.example.data.model.ModerationReport
import com.example.data.model.ModeratorSpecialty
import com.example.data.model.StorageOperationLog
import com.example.data.model.TopUpRequest
import com.example.data.model.UserProfile
import com.example.data.model.VideoPost
import com.example.data.model.Wallet
import com.example.data.model.WalletTransaction
import com.example.data.model.WithdrawalRequest
import com.example.data.remote.FirestoreErrorHandler
import com.example.data.remote.OperationType
import com.example.data.remote.StorageOperationEvent
import com.example.live.SupabaseLiveClient
import com.example.util.StorageCredentialCipher
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class InsufficientWalletBalanceException(
    val requiredPoints: Long,
    val availablePoints: Long
) : IllegalStateException("Insufficient wallet balance: need $requiredPoints pts, have $availablePoints pts")

class WalletAdminRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val appContext: Context? = null
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id)),
        auth = FirebaseAuth.getInstance(),
        appContext = context.applicationContext
    )

    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User must be signed in.")

    fun observeWallet(userId: String): Flow<Wallet?> =
        db.collection("wallets").document(userId)
            .snapshots()
            .map { snap ->
                if (!snap.exists()) null
                else snap.toObject(Wallet::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.GET, "wallets/$userId", auth)
                emit(null)
            }

    fun observeTransactions(userId: String): Flow<List<WalletTransaction>> =
        db.collection("wallets").document(userId).collection("transactions")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(WalletTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "wallets/$userId/transactions", auth)
                emit(emptyList())
            }

    fun observeMyWithdrawals(userId: String): Flow<List<WithdrawalRequest>> =
        db.collection("withdrawals")
            .whereEqualTo("userId", userId)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(WithdrawalRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "withdrawals", auth)
                emit(emptyList())
            }

    fun observeAdminSettings(): Flow<AdminSettings> =
        db.collection("admin_settings").document("global")
            .snapshots()
            .map { snap ->
                if (!snap.exists()) AdminSettings(id = "global")
                else snap.toObject(AdminSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: AdminSettings(id = "global")
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.GET, "admin_settings/global", auth)
                emit(AdminSettings(id = "global"))
            }

    suspend fun checkAdminAccess(uid: String, email: String?): AdminAccessState {
        val verified = auth.currentUser?.isEmailVerified == true
        val isPrimaryAdmin = verified && (
            email.equals("mahmoudomran324@gmail.com", ignoreCase = true) ||
                email.equals("omranyehya210@gmail.com", ignoreCase = true)
            )
        if (isPrimaryAdmin) {
            return AdminAccessState(
                hasAccess = true,
                isSuperAdmin = true,
                role = "super_admin",
                permissions = ModeratorSpecialty.entries.toSet()
            )
        }

        val roleDoc = runCatching {
            db.collection("admins").document(uid).get().await()
        }.getOrNull() ?: return AdminAccessState()

        if (!roleDoc.exists()) return AdminAccessState()
        val parsed = roleDoc.toObject(AdminRole::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val normalizedRole = parsed?.role?.trim()?.lowercase().orEmpty()
        val isSuper = normalizedRole == "super_admin" || normalizedRole == "admin"
        val resolvedSpecs = if (isSuper) {
            ModeratorSpecialty.entries.toSet()
        } else {
            val mapped = ModeratorSpecialty.fromKeys(parsed?.permissions.orEmpty())
            mapped.ifEmpty { setOf(ModeratorSpecialty.REPORTS) }
        }
        return AdminAccessState(
            hasAccess = true,
            isSuperAdmin = isSuper,
            role = parsed?.role?.ifBlank { "moderator" } ?: "moderator",
            permissions = resolvedSpecs
        )
    }

    suspend fun checkIsAdmin(uid: String, email: String?): Boolean =
        checkAdminAccess(uid, email).hasAccess

    suspend fun submitReport(
        targetType: String,
        targetId: String,
        reason: String,
        details: String,
        videoId: String = "",
        targetUserId: String = "",
        targetUsername: String = "",
        commentText: String = ""
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        val reportId = UUID.randomUUID().toString().replace("-", "")
        val payload = mutableMapOf<String, Any>(
            "reporterId" to uid,
            "targetType" to targetType.trim().take(40),
            "targetId" to targetId.trim().take(128),
            "reason" to reason.trim().take(150),
            "details" to details.trim().take(1000),
            "status" to "pending",
            "reviewedBy" to "",
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        videoId.trim().take(128).takeIf { it.isNotEmpty() }?.let { payload["videoId"] = it }
        targetUserId.trim().take(128).takeIf { it.isNotEmpty() }?.let { payload["targetUserId"] = it }
        targetUsername.trim().take(50).takeIf { it.isNotEmpty() }?.let { payload["targetUsername"] = it }
        commentText.trim().take(500).takeIf { it.isNotEmpty() }?.let { payload["commentText"] = it }
        db.collection("reports").document(reportId).set(payload).await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.CREATE, "reports", auth)
    }

    fun observeAllUsersAdmin(): Flow<List<UserProfile>> =
        db.collection("profiles")
            .limit(100)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.let { u -> if (u.userId.isBlank() && u.id.isNotBlank()) u.copy(userId = u.id) else u }
                }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "profiles", auth)
                emit(emptyList())
            }

    fun observeAllVideosAdmin(): Flow<List<VideoPost>> =
        db.collection("videos")
            .limit(100)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(VideoPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "videos", auth)
                emit(emptyList())
            }

    fun observeReportsAdmin(): Flow<List<ModerationReport>> =
        db.collection("reports")
            .limit(100)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(ModerationReport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "reports", auth)
                emit(emptyList())
            }

    fun observeWithdrawalsAdmin(): Flow<List<WithdrawalRequest>> =
        db.collection("withdrawals")
            .limit(100)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(WithdrawalRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "withdrawals", auth)
                emit(emptyList())
            }

    fun observeAdmins(): Flow<List<AdminRole>> =
        db.collection("admins")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(AdminRole::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "admins", auth)
                emit(emptyList())
            }

    fun observeLiveStreamsAdmin(): Flow<List<LiveStream>> =
        db.collection("live_streams")
            .limit(50)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(LiveStream::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.copy(id = doc.id)
                }.sortedByDescending { it.startedAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "live_streams", auth)
                emit(emptyList())
            }

    suspend fun setUserBanned(targetUid: String, banned: Boolean): Result<Unit> = runCatching {
        requireUid()
        db.collection("profiles").document(targetUid)
            .update(
                mapOf(
                    "isBanned" to banned,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "profiles/$targetUid", auth)
    }

    suspend fun setUserVerified(targetUid: String, verified: Boolean): Result<Unit> = runCatching {
        requireUid()
        db.collection("profiles").document(targetUid)
            .update(
                mapOf(
                    "isVerified" to verified,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "profiles/$targetUid", auth)
    }

    suspend fun removeVideoAdminAndSnapshot(videoId: String): Result<VideoPost?> = runCatching {
        val adminUid = requireUid()
        VideoRepository.cascadeDeleteVideoDocument(
            db = db,
            videoId = videoId.trim(),
            actorUid = adminUid
        )
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.DELETE, "videos/$videoId", auth)
    }

    suspend fun removeVideoAdmin(videoId: String): Result<Unit> =
        removeVideoAdminAndSnapshot(videoId).map { }

    suspend fun updateReportStatus(reportId: String, status: String): Result<Unit> = runCatching {
        val adminUid = requireUid()
        val resolvedStatus = when (status.trim().lowercase()) {
            "approved", "reviewed" -> "approved"
            else -> "dismissed"
        }
        db.collection("reports").document(reportId)
            .update(
                mapOf(
                    "status" to resolvedStatus,
                    "reviewedBy" to adminUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "reports/$reportId", auth)
    }

    suspend fun fetchReportedComment(
        videoId: String,
        commentId: String
    ): com.example.data.model.VideoComment? = runCatching {
        requireUid()
        val cleanVid = videoId.trim()
        val cleanCid = commentId.trim()
        if (cleanVid.isEmpty() || cleanCid.isEmpty()) return@runCatching null
        val snap = db.collection("videos").document(cleanVid)
            .collection("comments").document(cleanCid)
            .get()
            .await()
        if (!snap.exists()) null
        else snap.toObject(com.example.data.model.VideoComment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    }.getOrNull()

    suspend fun deleteReportedCommentAndApprove(
        report: ModerationReport,
        resolvedVideoId: String
    ): Result<Boolean> = runCatching {
        val adminUid = requireUid()
        val cleanVid = resolvedVideoId.trim()
        val cleanCid = report.targetId.trim()
        var deletedComment = false

        if (cleanVid.isNotEmpty() && cleanCid.isNotEmpty()) {
            val videoRef = db.collection("videos").document(cleanVid)
            val commentRef = videoRef.collection("comments").document(cleanCid)
            deletedComment = db.runTransaction { tx ->
                val cSnap = tx.get(commentRef)
                val vSnap = tx.get(videoRef)
                if (!cSnap.exists()) return@runTransaction false
                tx.delete(commentRef)
                if (vSnap.exists()) {
                    val curCount = (vSnap.getLong("commentsCount") ?: 0L).coerceAtLeast(0L)
                    if (curCount > 0L) {
                        tx.update(
                            videoRef,
                            mapOf(
                                "commentsCount" to curCount - 1L,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
                true
            }.await()
        }

        if (report.id.isNotBlank() && report.status == "pending") {
            db.collection("reports").document(report.id)
                .update(
                    mapOf(
                        "status" to "approved",
                        "reviewedBy" to adminUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
        }
        deletedComment
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.DELETE, "reports/${report.id}", auth)
    }

    private fun buildSettingsMap(
        settings: AdminSettings,
        adminUid: String
    ): Map<String, Any> = mapOf(
        "pointValueUsd" to settings.pointValueUsd.coerceIn(0.0001, 1.0),
        "usdToEgpRate" to settings.usdToEgpRate.coerceIn(1.0, 5000.0),
        "minWithdrawalUsd" to settings.minWithdrawalUsd.coerceAtLeast(1.0),
        "hostGiftSharePercent" to settings.hostGiftSharePercent.coerceIn(0L, 100L),
        "verificationFeePoints" to settings.verificationFeePoints.coerceIn(1L, 1_000_000L),
        "rewardsEnabled" to settings.rewardsEnabled,
        "maxVideoDurationSec" to settings.maxVideoDurationSec.coerceIn(15L, 300L),
        "watchWheelEnabled" to settings.watchWheelEnabled,
        "watchWheelCycleSec" to settings.watchWheelCycleSec.coerceIn(10L, 180L),
        "watchWheelPointsPerCycle" to settings.watchWheelPointsPerCycle.coerceIn(1L, 500L),
        "watchWheelDailyCapCycles" to settings.watchWheelDailyCapCycles.coerceIn(1L, 500L),
        "r2SignerBaseUrl" to settings.r2SignerBaseUrl.trim().take(500),
        "storageBackend" to settings.storageBackend.take(40),
        "cloudinaryCloudName" to settings.cloudinaryCloudName.trim().take(120),
        "cloudinaryUploadPreset" to settings.cloudinaryUploadPreset.trim().take(120),
        "apkDownloadUrl" to settings.apkDownloadUrl.trim().take(500),
        "vodafoneCashNumber" to settings.vodafoneCashNumber.trim().take(40),
        "instaPayHandle" to settings.instaPayHandle.trim().take(120),
        "instaPayPaymentLink" to settings.instaPayPaymentLink.trim().take(500),
        "autoPaymentGatewayUrl" to settings.autoPaymentGatewayUrl.trim().take(500),
        "paymentGatewayProvider" to settings.paymentGatewayProvider.trim().ifBlank { "paymob" }.take(20),
        "paymentGatewayEnabled" to settings.paymentGatewayEnabled,
        "paymentGatewayWorkerBaseUrl" to settings.paymentGatewayWorkerBaseUrl.trim().trimEnd('/').take(500),
        "gatewayMerchantId" to settings.gatewayMerchantId.trim().take(120),
        "gatewayPublicKey" to settings.gatewayPublicKey.trim().take(300),
        "gatewayCardIntegrationId" to settings.gatewayCardIntegrationId.trim().take(80),
        "gatewayWalletIntegrationId" to settings.gatewayWalletIntegrationId.trim().take(80),
        "gatewaySettlementAccount" to settings.gatewaySettlementAccount.trim().take(200),
        "gatewaySettlementWallet" to settings.gatewaySettlementWallet.trim().take(120),
        "gatewaySecretsConfigured" to settings.gatewaySecretsConfigured,
        "supportEnabled" to settings.supportEnabled,
        "supportAiAutoReplyEnabled" to settings.supportAiAutoReplyEnabled,
        "supportWelcomeMessage" to settings.supportWelcomeMessage.trim().take(400),
        "whatsappHandoffEnabled" to settings.whatsappHandoffEnabled,
        "whatsappMaskLabel" to settings.whatsappMaskLabel.trim().take(80),
        "whatsappProtectedRouteToken" to settings.whatsappProtectedRouteToken.trim().take(300),
        "whatsappWorkerConfigured" to settings.whatsappWorkerConfigured,
        "adsEnabled" to settings.adsEnabled,
        "interstitialAdPricePoints" to settings.interstitialAdPricePoints.coerceIn(1L, 100_000L),
        "bannerAdPricePoints" to settings.bannerAdPricePoints.coerceIn(1L, 100_000L),
        "bannerImpressionCostPoints" to settings.bannerImpressionCostPoints.coerceIn(1L, 1000L),
        "interstitialImpressionCostPoints" to settings.interstitialImpressionCostPoints.coerceIn(1L, 1000L),
        "interstitialCooldownSec" to settings.interstitialCooldownSec.coerceIn(5L, 3600L),
        "interstitialMaxPerDayPerUser" to settings.interstitialMaxPerDayPerUser.coerceIn(1L, 50L),
        "interstitialMinVideosGap" to settings.interstitialMinVideosGap.coerceIn(1L, 50L),
        "interstitialMaxVideosGap" to settings.interstitialMaxVideosGap.coerceIn(settings.interstitialMinVideosGap.coerceIn(1L, 50L), 100L),
        "autoFailoverEnabled" to settings.autoFailoverEnabled,
        "agencyBonusEnabled" to settings.agencyBonusEnabled,
        "agencyMinMonthlyHours" to settings.agencyMinMonthlyHours.coerceIn(1L, 10_000L),
        "agencyMinActiveHosts" to settings.agencyMinActiveHosts.coerceIn(1L, 500L),
        "agencyMinMonthlyGiftPoints" to settings.agencyMinMonthlyGiftPoints.coerceIn(1L, 100_000_000L),
        "agencyDefaultBonusPercent" to settings.agencyDefaultBonusPercent.coerceIn(0L, 50L),
        "agencyDefaultFlatBonusPoints" to settings.agencyDefaultFlatBonusPoints.coerceIn(0L, 10_000_000L),
        "activeThemeId" to settings.activeThemeId.trim().lowercase().ifBlank { AdminSettings.DEFAULT_THEME_ID }.take(40),
        "channelPurchaseEnabled" to settings.channelPurchaseEnabled,
        "defaultChannelPricePoints" to settings.defaultChannelPricePoints.coerceIn(1L, 10_000_000L),
        "channelPrice6MonthsPoints" to settings.channelPrice6MonthsPoints.coerceIn(1L, 10_000_000L),
        "channelPrice12MonthsPoints" to settings.channelPrice12MonthsPoints.coerceIn(1L, 10_000_000L),
        "defaultChannelFeatures" to settings.defaultChannelFeatures.map { it.trim().take(180) }.filter { it.isNotBlank() }.take(30),
        "appUpdatePromptEnabled" to settings.appUpdatePromptEnabled,
        "appUpdateForceMandatory" to settings.appUpdateForceMandatory,
        "appUpdateMessage" to settings.appUpdateMessage.trim().take(500),
        "appLatestVersion" to AppVersionComparator.normalize(settings.appLatestVersion).take(32),
        "appMinSupportedVersion" to AppVersionComparator.normalize(settings.appMinSupportedVersion).take(32),
        "appUpdateUpdatedAtMs" to settings.appUpdateUpdatedAtMs.coerceAtLeast(0L),
        "quranRadioEnabled" to settings.quranRadioEnabled,
        "quranRadioTitle" to settings.quranRadioTitle.trim().ifBlank { com.example.data.model.QuranRadioDefaults.DEFAULT_TITLE_AR }.take(120),
        "quranRadioStreamUrl" to settings.quranRadioStreamUrl.trim().take(1000).let { url ->
            if (url.startsWith("https://")) url else com.example.data.model.QuranRadioDefaults.DEFAULT_STREAM_URL
        },
        "channelPaymentNotes" to settings.channelPaymentNotes.trim().take(1000),
        "channelAdMinSharePercent" to settings.channelAdMinSharePercent.coerceIn(0L, 100L),
        "channelAdMaxSharePercent" to settings.channelAdMaxSharePercent.coerceIn(settings.channelAdMinSharePercent.coerceIn(0L, 100L), 100L),
        "channelAdDefaultSharePercent" to settings.channelAdDefaultSharePercent.coerceIn(0L, 100L),
        "channelAdImpressionRewardPoints" to settings.channelAdImpressionRewardPoints.coerceIn(0L, 50L),
        "channelAdClickRewardPoints" to settings.channelAdClickRewardPoints.coerceIn(0L, 200L),
        "channelSubMinPricePoints" to settings.channelSubMinPricePoints.coerceIn(1L, 10_000_000L),
        "channelSubMaxPricePoints" to settings.channelSubMaxPricePoints.coerceIn(settings.channelSubMinPricePoints.coerceIn(1L, 10_000_000L), 10_000_000L),
        "channelSubPlatformPercent" to settings.channelSubPlatformPercent.coerceIn(0L, 90L),
        "globalNewsTickerEnabled" to settings.globalNewsTickerEnabled,
        "globalNewsTickerSpeed" to com.example.data.model.NewsTickerSpeed.fromKey(settings.globalNewsTickerSpeed).key,
        "contentSafetyFilterEnabled" to settings.contentSafetyFilterEnabled,
        "allowSwimwearMode" to settings.allowSwimwearMode,
        "chatMessageEditWindowMin" to settings.chatMessageEditWindowMin.coerceIn(5L, 30L),
        "updatedBy" to adminUid,
        "updatedAt" to FieldValue.serverTimestamp()
    )

    private suspend fun getCurrentGlobalSettings(): AdminSettings {
        val settingsRef = db.collection("admin_settings").document("global")
        return runCatching {
            settingsRef.get().await().toObject(AdminSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }.getOrNull() ?: AdminSettings(id = "global")
    }

    suspend fun saveAdminSettings(
        pointValueUsd: Double,
        minWithdrawalUsd: Double,
        rewardsEnabled: Boolean,
        maxVideoDurationSec: Long
    ): Result<Unit> = runCatching {
        val adminUid = requireUid()
        val current = getCurrentGlobalSettings()
        val updated = current.copy(
            pointValueUsd = pointValueUsd.coerceIn(0.0001, 1.0),
            minWithdrawalUsd = minWithdrawalUsd.coerceAtLeast(1.0),
            rewardsEnabled = rewardsEnabled,
            maxVideoDurationSec = maxVideoDurationSec.coerceIn(15L, 300L)
        )
        db.collection("admin_settings").document("global")
            .set(buildSettingsMap(updated, adminUid)).await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "admin_settings/global", auth)
    }

    suspend fun savePaymentSettings(
        vodafoneCashNumber: String,
        instaPayHandle: String,
        instaPayPaymentLink: String,
        autoPaymentGatewayUrl: String
    ): Result<Unit> = runCatching {
        val adminUid = requireUid()
        val cleanInstaLink = instaPayPaymentLink.trim().take(500)
        val cleanAutoUrl = autoPaymentGatewayUrl.trim().take(500)
        require(cleanInstaLink.isEmpty() || cleanInstaLink.startsWith("https://")) {
            "InstaPay link must start with https://"
        }
        require(cleanAutoUrl.isEmpty() || cleanAutoUrl.startsWith("https://")) {
            "Automated payment gateway URL must start with https://"
        }
        val current = getCurrentGlobalSettings()
        val updated = current.copy(
            vodafoneCashNumber = vodafoneCashNumber.trim().take(40),
            instaPayHandle = instaPayHandle.trim().take(120),
            instaPayPaymentLink = cleanInstaLink,
            autoPaymentGatewayUrl = cleanAutoUrl
        )
        db.collection("admin_settings").document("global")
            .set(buildSettingsMap(updated, adminUid)).await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "admin_settings/global", auth)
    }

    suspend fun saveEconomyAndPaymentSettings(
        pointValueUsd: Double,
        usdToEgpRate: Double,
        minWithdrawalUsd: Double,
        hostGiftSharePercent: Long,
        verificationFeePoints: Long = 500L,
        rewardsEnabled: Boolean,
        maxVideoDurationSec: Long,
        vodafoneCashNumber: String,
        instaPayHandle: String,
        instaPayPaymentLink: String,
        autoPaymentGatewayUrl: String
    ): Result<Unit> = runCatching {
        val adminUid = requireUid()
        val cleanInstaLink = instaPayPaymentLink.trim().take(500)
        val cleanAutoUrl = autoPaymentGatewayUrl.trim().take(500)
        require(cleanInstaLink.isEmpty() || cleanInstaLink.startsWith("https://")) {
            "InstaPay link must start with https://"
        }
        require(cleanAutoUrl.isEmpty() || cleanAutoUrl.startsWith("https://")) {
            "Automated payment gateway URL must start with https://"
        }
        val current = getCurrentGlobalSettings()
        val updated = current.copy(
            pointValueUsd = pointValueUsd.coerceIn(0.0001, 1.0),
            usdToEgpRate = usdToEgpRate.coerceIn(1.0, 5000.0),
            minWithdrawalUsd = minWithdrawalUsd.coerceAtLeast(1.0),
            hostGiftSharePercent = hostGiftSharePercent.coerceIn(0L, 100L),
            verificationFeePoints = verificationFeePoints.coerceIn(1L, 1_000_000L),
            rewardsEnabled = rewardsEnabled,
            maxVideoDurationSec = maxVideoDurationSec.coerceIn(15L, 300L),
            vodafoneCashNumber = vodafoneCashNumber.trim().take(40),
            instaPayHandle = instaPayHandle.trim().take(120),
            instaPayPaymentLink = cleanInstaLink,
            autoPaymentGatewayUrl = cleanAutoUrl
        )
        db.collection("admin_settings").document("global")
            .set(buildSettingsMap(updated, adminUid)).await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "admin_settings/global", auth)
    }

    suspend fun saveGatewayAndPaymentSettings(
        pointValueUsd: Double,
        usdToEgpRate: Double,
        minWithdrawalUsd: Double,
        hostGiftSharePercent: Long,
        verificationFeePoints: Long,
        rewardsEnabled: Boolean,
        maxVideoDurationSec: Long,
        vodafoneCashNumber: String,
        instaPayHandle: String,
        instaPayPaymentLink: String,
        autoPaymentGatewayUrl: String,
        paymentGatewayProvider: String,
        paymentGatewayEnabled: Boolean,
        paymentGatewayWorkerBaseUrl: String,
        gatewayMerchantId: String,
        gatewayPublicKey: String,
        gatewayCardIntegrationId: String,
        gatewayWalletIntegrationId: String,
        gatewaySettlementAccount: String,
        gatewaySettlementWallet: String,
        gatewaySecretsConfigured: Boolean? = null
    ): Result<Unit> = runCatching {
        val adminUid = requireUid()
        val cleanInstaLink = instaPayPaymentLink.trim().take(500)
        val cleanAutoUrl = autoPaymentGatewayUrl.trim().take(500)
        val cleanWorkerUrl = paymentGatewayWorkerBaseUrl.trim().trimEnd('/').take(500)
        val cleanProvider = paymentGatewayProvider.trim().lowercase().let {
            if (it in listOf("paymob", "kashier", "stripe")) it else "paymob"
        }
        require(cleanInstaLink.isEmpty() || cleanInstaLink.startsWith("https://")) {
            "InstaPay link must start with https://"
        }
        require(cleanAutoUrl.isEmpty() || cleanAutoUrl.startsWith("https://")) {
            "Automated payment gateway URL must start with https://"
        }
        require(cleanWorkerUrl.isEmpty() || cleanWorkerUrl.startsWith("https://")) {
            "Payment gateway Worker URL must start with https://"
        }
        val current = getCurrentGlobalSettings()
        val updated = current.copy(
            pointValueUsd = pointValueUsd.coerceIn(0.0001, 1.0),
            usdToEgpRate = usdToEgpRate.coerceIn(1.0, 5000.0),
            minWithdrawalUsd = minWithdrawalUsd.coerceAtLeast(1.0),
            hostGiftSharePercent = hostGiftSharePercent.coerceIn(0L, 100L),
            verificationFeePoints = verificationFeePoints.coerceIn(1L, 1_000_000L),
            rewardsEnabled = rewardsEnabled,
            maxVideoDurationSec = maxVideoDurationSec.coerceIn(15L, 300L),
            vodafoneCashNumber = vodafoneCashNumber.trim().take(40),
            instaPayHandle = instaPayHandle.trim().take(120),
            instaPayPaymentLink = cleanInstaLink,
            autoPaymentGatewayUrl = cleanAutoUrl,
            paymentGatewayProvider = cleanProvider,
            paymentGatewayEnabled = paymentGatewayEnabled,
            paymentGatewayWorkerBaseUrl = cleanWorkerUrl,
            gatewayMerchantId = gatewayMerchantId.trim().take(120),
            gatewayPublicKey = gatewayPublicKey.trim().take(300),
            gatewayCardIntegrationId = gatewayCardIntegrationId.trim().take(80),
            gatewayWalletIntegrationId = gatewayWalletIntegrationId.trim().take(80),
            gatewaySettlementAccount = gatewaySettlementAccount.trim().take(200),
            gatewaySettlementWallet = gatewaySettlementWallet.trim().take(120),
            gatewaySecretsConfigured = gatewaySecretsConfigured ?: current.gatewaySecretsConfigured
        )
        db.collection("admin_settings").document("global")
            .set(buildSettingsMap(updated, adminUid)).await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "admin_settings/global", auth)
    }

    suspend fun saveAgencyBonusSettings(
        bonusEnabled: Boolean,
        minMonthlyHours: Long,
        minActiveHosts: Long,
        minMonthlyGiftPoints: Long,
        defaultBonusPercent: Long,
        defaultFlatBonusPoints: Long
    ): Result<Unit> = runCatching {
        val adminUid = requireUid()
        val settingsRef = db.collection("admin_settings").document("global")
        val snap = settingsRef.get().await()
        val cleanHours = minMonthlyHours.coerceIn(1L, 10_000L)
        val cleanHosts = minActiveHosts.coerceIn(1L, 500L)
        val cleanGifts = minMonthlyGiftPoints.coerceIn(1L, 100_000_000L)
        val cleanPct = defaultBonusPercent.coerceIn(0L, 50L)
        val cleanFlat = defaultFlatBonusPoints.coerceIn(0L, 10_000_000L)
        if (snap.exists()) {
            settingsRef.update(
                mapOf(
                    "agencyBonusEnabled" to bonusEnabled,
                    "agencyMinMonthlyHours" to cleanHours,
                    "agencyMinActiveHosts" to cleanHosts,
                    "agencyMinMonthlyGiftPoints" to cleanGifts,
                    "agencyDefaultBonusPercent" to cleanPct,
                    "agencyDefaultFlatBonusPoints" to cleanFlat,
                    "updatedBy" to adminUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            val updated = AdminSettings(
                id = "global",
                agencyBonusEnabled = bonusEnabled,
                agencyMinMonthlyHours = cleanHours,
                agencyMinActiveHosts = cleanHosts,
                agencyMinMonthlyGiftPoints = cleanGifts,
                agencyDefaultBonusPercent = cleanPct,
                agencyDefaultFlatBonusPoints = cleanFlat
            )
            settingsRef.set(buildSettingsMap(updated, adminUid)).await()
        }
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "admin_settings/global", auth)
    }

    suspend fun updateActiveTheme(themeId: String): Result<Unit> = runCatching {
        val adminUid = requireUid()
        val cleanThemeId = themeId.trim().lowercase()
            .replace(Regex("[^a-z0-9_]"), "")
            .take(40)
            .ifBlank { AdminSettings.DEFAULT_THEME_ID }
        val settingsRef = db.collection("admin_settings").document("global")
        val snap = settingsRef.get().await()
        if (snap.exists()) {
            settingsRef.update(
                mapOf(
                    "activeThemeId" to cleanThemeId,
                    "updatedBy" to adminUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            val updated = AdminSettings(id = "global", activeThemeId = cleanThemeId)
            settingsRef.set(buildSettingsMap(updated, adminUid)).await()
        }
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "admin_settings/global", auth)
    }

    suspend fun purchaseAccountVerification(): Result<Long> = runCatching {
        val uid = requireUid()
        val settingsRef = db.collection("admin_settings").document("global")
        val walletRef = db.collection("wallets").document(uid)
        val profileRef = db.collection("profiles").document(uid)
        val txRef = walletRef.collection("transactions")
            .document("verify_" + UUID.randomUUID().toString().replace("-", "").take(18))

        db.runTransaction { tx ->
            val settingsSnap = tx.get(settingsRef)
            val profileSnap = tx.get(profileRef)
            val walletSnap = tx.get(walletRef)

            require(profileSnap.exists()) { "User profile not found" }
            val alreadyVerified = profileSnap.getBoolean("isVerified") ?: false
            check(!alreadyVerified) { "ACCOUNT_ALREADY_VERIFIED" }

            val feePoints = (settingsSnap.getLong("verificationFeePoints") ?: 500L)
                .coerceIn(1L, 1_000_000L)
            val pointValueUsd = (settingsSnap.getDouble("pointValueUsd") ?: 0.01)
                .coerceIn(0.0001, 1.0)

            val curPoints = (walletSnap.getLong("points") ?: 0L).coerceAtLeast(0L)
            val curUsd = (walletSnap.getDouble("balanceUsd") ?: 0.0).coerceAtLeast(0.0)
            if (!walletSnap.exists() || curPoints < feePoints) {
                throw InsufficientWalletBalanceException(requiredPoints = feePoints, availablePoints = curPoints)
            }

            val feeUsd = Math.round(feePoints * pointValueUsd * 10000.0) / 10000.0
            val nextPoints = curPoints - feePoints
            val nextUsd = Math.round((curUsd - feeUsd).coerceAtLeast(0.0) * 10000.0) / 10000.0

            tx.update(
                walletRef,
                mapOf(
                    "points" to nextPoints,
                    "balanceUsd" to nextUsd,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            tx.update(
                profileRef,
                mapOf(
                    "isVerified" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            tx.set(
                txRef,
                mapOf(
                    "userId" to uid,
                    "type" to "account_verification",
                    "pointsDelta" to -feePoints,
                    "amountDelta" to -feeUsd,
                    "description" to "توثيق الحساب بالشارة الزرقاء (-$feePoints نقطة)".take(300),
                    "status" to "completed",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            feePoints
        }.await()
    }.onFailure { err ->
        if (err is CancellationException) throw err
        if (err !is InsufficientWalletBalanceException && err.message != "ACCOUNT_ALREADY_VERIFIED") {
            FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "profiles/${auth.currentUser?.uid}", auth)
        }
    }

    suspend fun updateWatchWheelSettings(
        enabled: Boolean,
        cycleSec: Long,
        pointsPerCycle: Long,
        dailyCapCycles: Long
    ): Result<Unit> = runCatching {
        val adminUid = requireUid()
        val current = getCurrentGlobalSettings()
        val updated = current.copy(
            watchWheelEnabled = enabled,
            watchWheelCycleSec = cycleSec.coerceIn(10L, 180L),
            watchWheelPointsPerCycle = pointsPerCycle.coerceIn(1L, 500L),
            watchWheelDailyCapCycles = dailyCapCycles.coerceIn(1L, 500L)
        )
        db.collection("admin_settings").document("global")
            .set(buildSettingsMap(updated, adminUid)).await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "admin_settings/global", auth)
    }

    suspend fun updateContentSafetyFilterSettings(
        enabled: Boolean,
        allowSwimwear: Boolean = true
    ): Result<Unit> = runCatching {
        val adminUid = requireUid()
        val settingsRef = db.collection("admin_settings").document("global")
        val snap = settingsRef.get().await()
        if (snap.exists()) {
            settingsRef.update(
                mapOf(
                    "contentSafetyFilterEnabled" to enabled,
                    "allowSwimwearMode" to allowSwimwear,
                    "updatedBy" to adminUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            val updated = AdminSettings(
                id = "global",
                contentSafetyFilterEnabled = enabled,
                allowSwimwearMode = allowSwimwear
            )
            settingsRef.set(buildSettingsMap(updated, adminUid)).await()
        }
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "admin_settings/global", auth)
    }

    suspend fun updateR2SignerBaseUrl(rawUrl: String): Result<Unit> = runCatching {
        val adminUid = requireUid()
        val normalized = rawUrl.trim().trimEnd('/').take(500)
        require(normalized.isEmpty() || normalized.startsWith("https://")) {
            "Signer Worker URL must start with https://"
        }
        val current = getCurrentGlobalSettings()
        val updated = current.copy(
            r2SignerBaseUrl = normalized,
            storageBackend = if (normalized.isNotBlank()) "worker_s3" else current.storageBackend
        )
        db.collection("admin_settings").document("global")
            .set(buildSettingsMap(updated, adminUid)).await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "admin_settings/global", auth)
    }

    suspend fun updateCloudinaryConfig(
        rawCloudName: String,
        rawUploadPreset: String
    ): Result<Unit> = runCatching {
        val adminUid = requireUid()
        val cleanCloud = rawCloudName.trim().take(120)
        val cleanPreset = rawUploadPreset.trim().take(120)
        require(cleanCloud.matches(Regex("^[a-zA-Z0-9_\\-]*$"))) {
            "Cloud Name may contain letters, digits, _ and - only"
        }
        require(cleanPreset.matches(Regex("^[a-zA-Z0-9_\\-]*$"))) {
            "Upload Preset may contain letters, digits, _ and - only"
        }
        require(cleanCloud.isNotEmpty() && cleanPreset.isNotEmpty()) {
            "Enter both Cloudinary Cloud Name and Unsigned Upload Preset"
        }
        val current = getCurrentGlobalSettings()
        val updated = current.copy(
            storageBackend = "cloudinary",
            cloudinaryCloudName = cleanCloud,
            cloudinaryUploadPreset = cleanPreset
        )
        db.collection("admin_settings").document("global")
            .set(buildSettingsMap(updated, adminUid)).await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "admin_settings/global", auth)
    }

    suspend fun updateApkDownloadUrl(
        rawUrl: String,
        latestVersion: String = "",
        minSupportedVersion: String = "",
        promptEnabled: Boolean = true,
        updateMessage: String = "",
        forceMandatory: Boolean = false
    ): Result<Unit> = runCatching {
        val adminUid = requireUid()
        val normalized = com.example.data.model.AppUpdateUrlComparator.normalizeUrl(rawUrl).take(500)
        require(normalized.isEmpty() || normalized.startsWith("https://")) {
            "APK download URL must start with https://"
        }
        val cleanVersion = AppVersionComparator.normalize(latestVersion).take(32)
        val cleanMinVersion = AppVersionComparator.normalize(minSupportedVersion).take(32)
        val current = getCurrentGlobalSettings()
        val updated = current.copy(
            apkDownloadUrl = normalized,
            appLatestVersion = cleanVersion,
            appMinSupportedVersion = cleanMinVersion,
            appUpdatePromptEnabled = promptEnabled,
            appUpdateForceMandatory = forceMandatory,
            appUpdateMessage = updateMessage.trim().take(500),
            appUpdateUpdatedAtMs = System.currentTimeMillis()
        )
        db.collection("admin_settings").document("global")
            .set(buildSettingsMap(updated, adminUid)).await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "admin_settings/global", auth)
    }

    fun observeGiftCatalog(includeInactive: Boolean = false): Flow<List<GiftCatalogEntry>> {
        val query = if (includeInactive) {
            db.collection("gift_catalog")
        } else {
            db.collection("gift_catalog").whereEqualTo("isActive", true)
        }
        return query.snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(GiftCatalogEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedWith(compareBy<GiftCatalogEntry> { it.sortOrder }.thenBy { it.pointsCost })
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "gift_catalog", auth)
                emit(emptyList())
            }
    }

    suspend fun saveGiftCatalogEntry(
        giftId: String,
        nameAr: String,
        nameEn: String,
        emoji: String,
        pointsCost: Long,
        accentHex: Long = 0xFFEC4899L,
        sortOrder: Long = 1L,
        isActive: Boolean = true
    ): Result<Unit> = runCatching {
        val adminUid = requireUid()
        val cleanId = giftId.trim().lowercase().replace(Regex("[^a-z0-9_]"), "_")
            .ifBlank { "gift_" + UUID.randomUUID().toString().replace("-", "").take(10) }
        val cleanAr = nameAr.trim().take(80)
        val cleanEn = nameEn.trim().ifBlank { cleanAr }.take(80)
        require(cleanAr.isNotEmpty() && emoji.trim().isNotEmpty()) {
            "Gift name and emoji are required"
        }
        db.collection("gift_catalog").document(cleanId).set(
            mapOf(
                "nameAr" to cleanAr,
                "nameEn" to cleanEn,
                "emoji" to emoji.trim().take(20),
                "pointsCost" to pointsCost.coerceIn(1L, 100000L),
                "accentHex" to accentHex,
                "sortOrder" to sortOrder.coerceIn(0L, 10000L),
                "isActive" to isActive,
                "updatedBy" to adminUid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "gift_catalog/$giftId", auth)
    }

    suspend fun deleteGiftCatalogEntry(giftId: String): Result<Unit> = runCatching {
        requireUid()
        db.collection("gift_catalog").document(giftId).delete().await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.DELETE, "gift_catalog/$giftId", auth)
    }

    suspend fun seedDefaultGiftCatalog(): Result<Unit> = runCatching {
        val adminUid = requireUid()
        for (item in LiveGiftCatalog.items) {
            db.collection("gift_catalog").document(item.id).set(
                mapOf(
                    "nameAr" to item.nameAr,
                    "nameEn" to item.nameEn,
                    "emoji" to item.emoji,
                    "pointsCost" to item.pointsCost,
                    "accentHex" to item.accentHex,
                    "sortOrder" to item.sortOrder,
                    "isActive" to true,
                    "updatedBy" to adminUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        Unit
    }

    fun observeMyTopUpRequests(userId: String): Flow<List<TopUpRequest>> =
        db.collection("topup_requests")
            .whereEqualTo("userId", userId)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(TopUpRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "topup_requests", auth)
                emit(emptyList())
            }

    fun observeTopUpRequestsAdmin(): Flow<List<TopUpRequest>> =
        db.collection("topup_requests")
            .limit(100)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(TopUpRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "topup_requests", auth)
                emit(emptyList())
            }

    suspend fun submitTopUpRequest(
        username: String,
        method: String,
        amountEgp: Double,
        amountUsd: Double,
        pointsRequested: Long,
        senderReference: String
    ): Result<String> = runCatching {
        val uid = requireUid()
        val safeMethod = if (method in listOf("vodafone_cash", "instapay", "auto_gateway")) method else "vodafone_cash"
        val cleanRef = senderReference.trim().take(150)
        require(amountEgp > 0.0 && amountUsd > 0.0 && pointsRequested >= 1L) {
            "Enter a valid top-up amount"
        }
        require(cleanRef.isNotEmpty()) {
            "Enter transfer reference or sender number"
        }
        val reqId = UUID.randomUUID().toString().replace("-", "")
        db.collection("topup_requests").document(reqId).set(
            mapOf(
                "userId" to uid,
                "username" to username.trim().take(60),
                "method" to safeMethod,
                "amountEgp" to Math.round(amountEgp * 100.0) / 100.0,
                "amountUsd" to Math.round(amountUsd * 100.0) / 100.0,
                "pointsRequested" to pointsRequested.coerceIn(1L, 10_000_000L),
                "senderReference" to cleanRef,
                "status" to "pending",
                "reviewedBy" to "",
                "reviewNote" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        reqId
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.CREATE, "topup_requests", auth)
    }

    suspend fun adminReviewTopUpRequest(
        requestId: String,
        approve: Boolean,
        note: String = ""
    ): Result<Unit> = runCatching {
        val adminUid = requireUid()
        val reqRef = db.collection("topup_requests").document(requestId)
        val reqSnap = reqRef.get().await()
        val reqObj = reqSnap.toObject(TopUpRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: throw IllegalStateException("Top-up request not found")
        require(reqObj.status == "pending") { "Top-up request already processed" }

        val targetUid = reqObj.userId
        val walletRef = db.collection("wallets").document(targetUid)
        val txRef = walletRef.collection("transactions").document("topup_$requestId")
        val nextStatus = if (approve) "approved" else "rejected"

        db.runTransaction { tx ->
            val freshReq = tx.get(reqRef)
            require(freshReq.exists() && freshReq.getString("status") == "pending") {
                "Top-up request already processed"
            }
            val walletSnap = if (approve) tx.get(walletRef) else null

            tx.update(
                reqRef,
                mapOf(
                    "status" to nextStatus,
                    "reviewedBy" to adminUid,
                    "reviewNote" to note.trim().take(300),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            if (approve) {
                val curPts = (walletSnap?.getLong("points") ?: 0L).coerceAtLeast(0L)
                val curUsd = (walletSnap?.getDouble("balanceUsd") ?: 0.0).coerceAtLeast(0.0)
                val curTotalEarned = (walletSnap?.getDouble("totalEarnedUsd") ?: 0.0).coerceAtLeast(0.0)
                val newPts = curPts + reqObj.pointsRequested
                val newUsd = Math.round((curUsd + reqObj.amountUsd) * 10000.0) / 10000.0

                if (walletSnap != null && walletSnap.exists()) {
                    tx.update(
                        walletRef,
                        mapOf(
                            "points" to newPts,
                            "balanceUsd" to newUsd,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    tx.set(
                        walletRef,
                        mapOf(
                            "userId" to targetUid,
                            "points" to newPts,
                            "balanceUsd" to newUsd,
                            "totalEarnedUsd" to curTotalEarned,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                tx.set(
                    txRef,
                    mapOf(
                        "userId" to targetUid,
                        "type" to "wallet_topup",
                        "pointsDelta" to reqObj.pointsRequested,
                        "amountDelta" to reqObj.amountUsd,
                        "description" to "شحن المحفظة (${reqObj.method}) • ${reqObj.amountEgp} EGP".take(300),
                        "status" to "completed",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }.await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "topup_requests/$requestId", auth)
    }

    fun observeAppRevenueAdmin(): Flow<List<AppRevenueEntry>> =
        db.collection("app_revenue")
            .limit(100)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(AppRevenueEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "app_revenue", auth)
                emit(emptyList())
            }

    suspend fun assignAdminRole(
        targetUid: String,
        email: String,
        role: String,
        username: String = "",
        displayName: String = "",
        permissions: List<String> = emptyList()
    ): Result<Unit> = runCatching {
        val adminUid = requireUid()
        val cleanUid = targetUid.trim()
        require(cleanUid.isNotEmpty()) { "Target User UID is required" }
        val normalizedRole = if (role.trim().lowercase() == "super_admin") "super_admin" else "moderator"
        val resolvedPermissions = if (normalizedRole == "super_admin") {
            ModeratorSpecialty.entries.map { it.key }
        } else {
            permissions
                .mapNotNull { ModeratorSpecialty.fromKey(it)?.key }
                .distinct()
                .ifEmpty { throw IllegalArgumentException("Select at least one moderator specialty") }
        }
        val docRef = db.collection("admins").document(cleanUid)
        val existingSnap = runCatching { docRef.get().await() }.getOrNull()
        val payload = hashMapOf<String, Any>(
            "userId" to cleanUid,
            "email" to email.trim().take(200),
            "username" to username.trim().take(50),
            "displayName" to displayName.trim().take(80),
            "role" to normalizedRole,
            "permissions" to resolvedPermissions,
            "assignedBy" to adminUid,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val existingCreated = existingSnap?.getTimestamp("createdAt")
        if (existingCreated != null) {
            payload["createdAt"] = existingCreated
        } else {
            payload["createdAt"] = FieldValue.serverTimestamp()
        }
        docRef.set(payload).await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "admins/$targetUid", auth)
    }

    suspend fun removeAdminRole(targetUid: String): Result<Unit> = runCatching {
        requireUid()
        db.collection("admins").document(targetUid).delete().await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.DELETE, "admins/$targetUid", auth)
    }

    suspend fun saveSupportSettings(
        supportEnabled: Boolean,
        supportAiAutoReplyEnabled: Boolean,
        supportWelcomeMessage: String,
        whatsappHandoffEnabled: Boolean? = null,
        whatsappMaskLabel: String? = null,
        whatsappProtectedRouteToken: String? = null,
        whatsappWorkerConfigured: Boolean? = null
    ): Result<Unit> = runCatching {
        val adminUid = requireUid()
        val current = getCurrentGlobalSettings()
        val updated = current.copy(
            supportEnabled = supportEnabled,
            supportAiAutoReplyEnabled = supportAiAutoReplyEnabled,
            supportWelcomeMessage = supportWelcomeMessage.trim().take(400),
            whatsappHandoffEnabled = whatsappHandoffEnabled ?: current.whatsappHandoffEnabled,
            whatsappMaskLabel = (whatsappMaskLabel ?: current.whatsappMaskLabel).trim().take(80),
            whatsappProtectedRouteToken = (whatsappProtectedRouteToken ?: current.whatsappProtectedRouteToken).trim().take(300),
            whatsappWorkerConfigured = whatsappWorkerConfigured ?: current.whatsappWorkerConfigured
        )
        db.collection("admin_settings").document("global")
            .set(buildSettingsMap(updated, adminUid)).await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "admin_settings/global", auth)
    }

    suspend fun saveAdSettings(
        adsEnabled: Boolean,
        interstitialAdPricePoints: Long,
        bannerAdPricePoints: Long,
        bannerImpressionCostPoints: Long,
        interstitialImpressionCostPoints: Long,
        interstitialCooldownSec: Long,
        interstitialMaxPerDayPerUser: Long = 5L,
        interstitialMinVideosGap: Long = 3L,
        interstitialMaxVideosGap: Long = 6L
    ): Result<Unit> = runCatching {
        val adminUid = requireUid()
        val current = getCurrentGlobalSettings()
        val safeMinGap = interstitialMinVideosGap.coerceIn(1L, 50L)
        val safeMaxGap = interstitialMaxVideosGap.coerceIn(safeMinGap, 100L)
        val updated = current.copy(
            adsEnabled = adsEnabled,
            interstitialAdPricePoints = interstitialAdPricePoints.coerceIn(1L, 100_000L),
            bannerAdPricePoints = bannerAdPricePoints.coerceIn(1L, 100_000L),
            bannerImpressionCostPoints = bannerImpressionCostPoints.coerceIn(1L, 1000L),
            interstitialImpressionCostPoints = interstitialImpressionCostPoints.coerceIn(1L, 1000L),
            interstitialCooldownSec = interstitialCooldownSec.coerceIn(5L, 3600L),
            interstitialMaxPerDayPerUser = interstitialMaxPerDayPerUser.coerceIn(1L, 50L),
            interstitialMinVideosGap = safeMinGap,
            interstitialMaxVideosGap = safeMaxGap
        )
        db.collection("admin_settings").document("global")
            .set(buildSettingsMap(updated, adminUid)).await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "admin_settings/global", auth)
    }

    fun observeStoragePools(): Flow<List<CloudStoragePool>> =
        db.collection("storage_pools")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(CloudStoragePool::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedWith(compareBy<CloudStoragePool> { it.priority }.thenBy { it.label })
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "storage_pools", auth)
                emit(emptyList())
            }

    suspend fun saveAutoFailoverEnabled(enabled: Boolean): Result<Unit> = runCatching {
        val adminUid = requireUid()
        val current = getCurrentGlobalSettings()
        val updated = current.copy(autoFailoverEnabled = enabled)
        db.collection("admin_settings").document("global")
            .set(buildSettingsMap(updated, adminUid)).await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "admin_settings/global", auth)
    }

    suspend fun saveStoragePool(
        poolId: String = "",
        label: String,
        provider: String,
        cloudName: String = "",
        uploadPreset: String = "",
        endpointUrl: String = "",
        anonKey: String = "",
        bucketName: String = "vyora-media",
        capacityGb: Double = 25.0,
        priority: Int = 1,
        status: String = "active",
        alertThresholdPercent: Int = 85,
        serviceUrl: String = "",
        securityKey: String = "",
        encryptedServiceUrl: String = "",
        encryptedApiKey: String = "",
        maskedServiceUrl: String = "",
        maskedApiKey: String = "",
        credentialMode: String = ""
    ): Result<String> = runCatching {
        requireUid()
        val cleanProvider = when (provider.trim().lowercase()) {
            "supabase" -> "supabase"
            "worker_s3" -> "worker_s3"
            "vyora_backup" -> "vyora_backup"
            else -> "cloudinary"
        }
        val cleanLabel = label.trim().take(80).ifBlank {
            when (cleanProvider) {
                "supabase" -> "Supabase Free 1GB"
                "worker_s3" -> "Worker S3 10GB"
                "vyora_backup" -> "VYORA Cloud Storage (Backup)"
                else -> "Cloudinary Free 25GB"
            }
        }
        val cleanCloud = cloudName.trim().take(120)
        val cleanPreset = uploadPreset.trim().take(120)
        val cleanEndpoint = endpointUrl.trim().trimEnd('/').take(500)
        val cleanKey = anonKey.trim().take(500)
        val cleanBucket = bucketName.trim().take(120).ifBlank { "vyora-media" }

        val resolvedId = poolId.trim().takeIf { it.isNotEmpty() }
            ?: ("pool_" + UUID.randomUUID().toString().replace("-", "").take(14))

        val docRef = db.collection("storage_pools").document(resolvedId)
        val existingSnap = runCatching { docRef.get().await() }.getOrNull()
        val existingUsed = (existingSnap?.getLong("usedBytes") ?: 0L).coerceAtLeast(0L)
        val existingFiles = (existingSnap?.getLong("filesCount") ?: 0L).coerceAtLeast(0L)
        val existingCreated = existingSnap?.getTimestamp("createdAt")
        val existingHealthStatus = existingSnap?.getString("lastHealthStatus").orEmpty()
        val existingHealthError = existingSnap?.getString("lastHealthError").orEmpty()
        val existingHealthCheckAtMs = existingSnap?.getLong("lastHealthCheckAtMs") ?: 0L
        val existingRemoteUsed = existingSnap?.getLong("remoteUsedBytes") ?: -1L
        val existingRemoteCap = existingSnap?.getLong("remoteCapacityBytes") ?: -1L
        val existingRemoteFiles = existingSnap?.getLong("remoteFilesCount") ?: -1L
        val existingEncServiceUrl = existingSnap?.getString("encryptedServiceUrl").orEmpty()
        val existingEncApiKey = existingSnap?.getString("encryptedApiKey").orEmpty()
        val existingMaskedServiceUrl = existingSnap?.getString("maskedServiceUrl").orEmpty()
        val existingMaskedApiKey = existingSnap?.getString("maskedApiKey").orEmpty()

        var finalEncServiceUrl = ""
        var finalEncApiKey = ""
        var finalMaskedServiceUrl = ""
        var finalMaskedApiKey = ""
        var finalCredentialsEncrypted = false
        var finalCredentialMode = ""
        var finalEndpointUrl = cleanEndpoint

        when (cleanProvider) {
            "cloudinary" -> require(cleanCloud.isNotEmpty() && cleanPreset.isNotEmpty()) {
                "Cloudinary Cloud Name and Upload Preset are required"
            }
            "supabase" -> {
                require(cleanEndpoint.startsWith("https://")) { "Supabase Project URL must start with https://" }
                require(cleanKey.isNotEmpty() && cleanBucket.isNotEmpty()) {
                    "Supabase Anon Key and Bucket Name are required"
                }
            }
            "worker_s3" -> require(cleanEndpoint.startsWith("https://")) {
                "Endpoint / Worker Proxy URL must start with https://"
            }
            "vyora_backup" -> {
                val cleanServiceInput = serviceUrl.trim()
                val cleanSecurityInput = securityKey.trim()

                finalEncServiceUrl = when {
                    encryptedServiceUrl.isNotBlank() -> encryptedServiceUrl.trim()
                    cleanServiceInput.isNotEmpty() -> {
                        val validUrl = StorageCredentialCipher.normalizeAndValidateServiceUrl(cleanServiceInput)
                        StorageCredentialCipher.encrypt(validUrl, resolvedId, context = appContext)
                    }
                    else -> existingEncServiceUrl
                }
                finalMaskedServiceUrl = when {
                    maskedServiceUrl.isNotBlank() -> maskedServiceUrl.trim()
                    cleanServiceInput.isNotEmpty() -> StorageCredentialCipher.maskServiceUrl(cleanServiceInput)
                    else -> existingMaskedServiceUrl
                }

                finalEncApiKey = when {
                    encryptedApiKey.isNotBlank() -> encryptedApiKey.trim()
                    cleanSecurityInput.isNotEmpty() -> {
                        require(cleanSecurityInput.length in 4..512) {
                            "Security Key must be between 4 and 512 characters"
                        }
                        StorageCredentialCipher.encrypt(cleanSecurityInput, resolvedId, context = appContext)
                    }
                    else -> existingEncApiKey
                }
                finalMaskedApiKey = when {
                    maskedApiKey.isNotBlank() -> maskedApiKey.trim()
                    cleanSecurityInput.isNotEmpty() -> StorageCredentialCipher.maskApiKey(cleanSecurityInput)
                    else -> existingMaskedApiKey
                }

                finalCredentialsEncrypted = finalEncServiceUrl.isNotBlank() && finalEncApiKey.isNotBlank()
                if (!finalCredentialsEncrypted) {
                    require(cleanEndpoint.startsWith("https://")) {
                        "Provide Service URL & Security Key, or a valid Worker Proxy URL starting with https://"
                    }
                    finalCredentialMode = "legacy_env"
                } else {
                    if (cleanEndpoint.isNotEmpty()) {
                        require(cleanEndpoint.startsWith("https://")) {
                            "Worker Proxy URL must start with https://"
                        }
                    }
                    finalCredentialMode = when {
                        credentialMode.isNotBlank() -> credentialMode.trim()
                        cleanEndpoint.startsWith("https://") -> "worker_proxy"
                        else -> "direct_encrypted"
                    }
                    if (finalCredentialMode == "direct_encrypted") {
                        finalEndpointUrl = ""
                    }
                }
            }
        }

        val capacityBytes = (capacityGb.coerceIn(0.1, 10_000.0) * 1_000_000_000.0).toLong()
        val safePriority = priority.coerceIn(1, 100)
        val safeThreshold = alertThresholdPercent.coerceIn(10, 100)
        val safeStatus = if (status in listOf("active", "full", "disabled")) status else "active"

        val payload = hashMapOf<String, Any>(
            "label" to cleanLabel,
            "provider" to cleanProvider,
            "cloudName" to cleanCloud,
            "uploadPreset" to cleanPreset,
            "endpointUrl" to finalEndpointUrl,
            "anonKey" to cleanKey,
            "bucketName" to cleanBucket,
            "encryptedServiceUrl" to finalEncServiceUrl,
            "encryptedApiKey" to finalEncApiKey,
            "maskedServiceUrl" to finalMaskedServiceUrl,
            "maskedApiKey" to finalMaskedApiKey,
            "credentialsEncrypted" to finalCredentialsEncrypted,
            "credentialMode" to finalCredentialMode,
            "usedBytes" to existingUsed,
            "capacityBytes" to capacityBytes,
            "filesCount" to existingFiles,
            "status" to safeStatus,
            "priority" to safePriority,
            "alertThresholdPercent" to safeThreshold,
            "lastHealthStatus" to existingHealthStatus,
            "lastHealthError" to existingHealthError,
            "lastHealthCheckAtMs" to existingHealthCheckAtMs,
            "remoteUsedBytes" to existingRemoteUsed,
            "remoteCapacityBytes" to existingRemoteCap,
            "remoteFilesCount" to existingRemoteFiles,
            "updatedAt" to FieldValue.serverTimestamp(),
            "createdAt" to (existingCreated ?: FieldValue.serverTimestamp())
        )
        docRef.set(payload).await()
        resolvedId
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "storage_pools", auth)
    }

    suspend fun updateStoragePoolPriorityAndThreshold(
        poolId: String,
        priority: Int,
        alertThresholdPercent: Int
    ): Result<Unit> = runCatching {
        requireUid()
        db.collection("storage_pools").document(poolId)
            .update(
                mapOf(
                    "priority" to priority.coerceIn(1, 100),
                    "alertThresholdPercent" to alertThresholdPercent.coerceIn(10, 100),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "storage_pools/$poolId", auth)
    }

    suspend fun updateStoragePoolHealthStats(
        poolId: String,
        snapshot: BackupStorageHealthSnapshot
    ): Result<Unit> = runCatching {
        requireUid()
        val updates = hashMapOf<String, Any>(
            "lastHealthStatus" to if (snapshot.reachable) {
                val cap = snapshot.capacityBytes
                val used = snapshot.usedBytes
                if (cap != null && cap > 0L && used != null && used >= (cap * 85L) / 100L) {
                    "threshold_warning"
                } else {
                    "healthy"
                }
            } else {
                if (snapshot.httpStatus > 0) "error" else "unreachable"
            },
            "lastHealthError" to snapshot.error.take(300),
            "lastHealthCheckAtMs" to snapshot.checkedAtMs,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (snapshot.reachable) {
            snapshot.usedBytes?.let { updates["remoteUsedBytes"] = it }
            snapshot.capacityBytes?.let { updates["remoteCapacityBytes"] = it }
            snapshot.filesCount?.let { updates["remoteFilesCount"] = it.toLong() }
        }
        db.collection("storage_pools").document(poolId).update(updates).await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "storage_pools/$poolId", auth)
    }

    suspend fun appendStorageOperationLog(event: StorageOperationEvent): Result<String> = runCatching {
        val uid = auth.currentUser?.uid ?: return@runCatching ""
        val logId = "slog_" + UUID.randomUUID().toString().replace("-", "").take(20)
        val model = StorageOperationLog(
            id = logId,
            actorUid = uid,
            eventType = event.eventType,
            severity = event.severity.ifBlank { "info" },
            poolId = event.poolId,
            poolLabel = event.poolLabel,
            provider = event.provider,
            targetPoolId = event.targetPoolId,
            targetProvider = event.targetProvider,
            category = event.category,
            visibility = event.visibility,
            fileId = event.fileId,
            sessionId = event.sessionId,
            objectKey = event.objectKey,
            mediaUrl = event.mediaUrl,
            fileSizeBytes = event.fileSizeBytes,
            httpCode = event.httpCode,
            message = event.message,
            createdAtMs = System.currentTimeMillis()
        )
        val map = model.toFirestoreMap().apply {
            put("createdAt", FieldValue.serverTimestamp())
        }
        db.collection("storage_operation_logs").document(logId).set(map).await()
        logId
    }.onFailure { err ->
        if (err is CancellationException) throw err
    }

    fun observeStorageOperationLogs(isAdmin: Boolean, actorUid: String): Flow<List<StorageOperationLog>> {
        val cleanUid = actorUid.trim()
        if (!isAdmin && cleanUid.isEmpty()) return kotlinx.coroutines.flow.flowOf(emptyList())
        val query = if (isAdmin) {
            db.collection("storage_operation_logs").limit(60)
        } else {
            db.collection("storage_operation_logs").whereEqualTo("actorUid", cleanUid).limit(30)
        }
        return query.snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(StorageOperationLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAtMs }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "storage_operation_logs", auth)
                emit(emptyList())
            }
    }

    suspend fun toggleStoragePoolStatus(poolId: String, nextStatus: String): Result<Unit> = runCatching {
        requireUid()
        val safeStatus = if (nextStatus in listOf("active", "full", "disabled")) nextStatus else "active"
        db.collection("storage_pools").document(poolId)
            .update(
                mapOf(
                    "status" to safeStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "storage_pools/$poolId", auth)
    }

    suspend fun deleteStoragePool(poolId: String): Result<Unit> = runCatching {
        requireUid()
        db.collection("storage_pools").document(poolId).delete().await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.DELETE, "storage_pools/$poolId", auth)
    }

    suspend fun reportPoolUploadOutcome(
        poolId: String,
        bytesAdded: Long,
        markFull: Boolean
    ): Result<Unit> = runCatching {
        requireUid()
        if (poolId.isBlank() || poolId.startsWith("virtual_")) return@runCatching
        val poolRef = db.collection("storage_pools").document(poolId)
        db.runTransaction { tx ->
            val snap = tx.get(poolRef)
            if (!snap.exists()) return@runTransaction
            val curUsed = (snap.getLong("usedBytes") ?: 0L).coerceAtLeast(0L)
            val curFiles = (snap.getLong("filesCount") ?: 0L).coerceAtLeast(0L)
            val capacity = (snap.getLong("capacityBytes") ?: 0L).coerceAtLeast(0L)
            val curStatus = snap.getString("status") ?: "active"
            val nextUsed = curUsed + bytesAdded.coerceAtLeast(0L)
            val nextFiles = if (bytesAdded > 0L) curFiles + 1L else curFiles
            val autoFull = markFull || (capacity > 0L && nextUsed >= capacity)
            val nextStatus = if (autoFull) "full" else curStatus
            tx.update(
                poolRef,
                mapOf(
                    "usedBytes" to nextUsed,
                    "filesCount" to nextFiles,
                    "status" to nextStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
    }

    suspend fun reportPoolStorageReclaimed(
        poolId: String,
        bytesFreed: Long,
        filesFreed: Long = 1L
    ): Result<Unit> = runCatching {
        requireUid()
        if (poolId.isBlank() || poolId.startsWith("virtual_")) return@runCatching
        val poolRef = db.collection("storage_pools").document(poolId)
        db.runTransaction { tx ->
            val snap = tx.get(poolRef)
            if (!snap.exists()) return@runTransaction
            val curUsed = (snap.getLong("usedBytes") ?: 0L).coerceAtLeast(0L)
            val curFiles = (snap.getLong("filesCount") ?: 0L).coerceAtLeast(0L)
            val capacity = (snap.getLong("capacityBytes") ?: 0L).coerceAtLeast(0L)
            val curStatus = snap.getString("status") ?: "active"
            val nextUsed = (curUsed - bytesFreed.coerceAtLeast(0L)).coerceAtLeast(0L)
            val nextFiles = (curFiles - filesFreed.coerceAtLeast(0L)).coerceAtLeast(0L)
            val nextStatus = if (curStatus == "full" && (capacity <= 0L || nextUsed < (capacity * 0.95).toLong())) {
                "active"
            } else {
                curStatus
            }
            tx.update(
                poolRef,
                mapOf(
                    "usedBytes" to nextUsed,
                    "filesCount" to nextFiles,
                    "status" to nextStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
    }

    fun observeActiveAds(): Flow<List<AdCampaign>> =
        db.collection("ad_campaigns")
            .whereEqualTo("status", "active")
            .limit(40)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(AdCampaign::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "ad_campaigns", auth)
                emit(emptyList())
            }

    fun observeMyAds(userId: String): Flow<List<AdCampaign>> =
        db.collection("ad_campaigns")
            .whereEqualTo("userId", userId)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(AdCampaign::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "ad_campaigns", auth)
                emit(emptyList())
            }

    fun observeAllAdsAdmin(): Flow<List<AdCampaign>> =
        db.collection("ad_campaigns")
            .limit(100)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(AdCampaign::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "ad_campaigns", auth)
                emit(emptyList())
            }

    suspend fun createAdCampaignWithWalletDebit(
        username: String,
        title: String,
        details: String,
        mediaType: String,
        mediaUrl: String,
        templateId: String,
        adType: String,
        ctaUrl: String,
        budgetMode: String,
        durationDays: Long,
        costPerImpression: Long,
        pointsCost: Long,
        pointValueUsd: Double
    ): Result<String> = runCatching {
        val uid = requireUid()
        val cleanTitle = title.trim().take(120)
        val cleanDetails = details.trim().take(500)
        val cleanCta = AdCampaign.normalizeCtaUrl(ctaUrl)
        val safeMediaType = when (mediaType) {
            "video" -> "video"
            "image" -> "image"
            else -> "template_image"
        }
        val safeAdType = if (adType == "interstitial") "interstitial" else "banner"
        val safeBudgetMode = if (budgetMode == "until_balance_depleted") "until_balance_depleted" else "fixed_duration"
        val safeCpi = costPerImpression.coerceIn(1L, 1000L)
        val safeCost = pointsCost.coerceIn(1L, 1_000_000L)
        val safeDurationDays = if (safeBudgetMode == "fixed_duration") durationDays.coerceIn(1L, 365L) else 0L
        val expiresAtMs = if (safeBudgetMode == "fixed_duration") {
            System.currentTimeMillis() + safeDurationDays * 86_400_000L
        } else 0L
        val initialRemaining = if (safeBudgetMode == "until_balance_depleted") safeCost else 0L

        require(cleanTitle.isNotEmpty() && cleanDetails.isNotEmpty()) {
            "Ad title and details are required"
        }
        require(ctaUrl.isBlank() || cleanCta.isNotEmpty()) {
            "Destination link must be a valid http(s) URL"
        }
        if (safeMediaType == "video" || safeMediaType == "image") {
            require(mediaUrl.trim().startsWith("https://")) {
                "Ad media URL is missing"
            }
        }
        if (safeBudgetMode == "until_balance_depleted") {
            require(safeCost >= safeCpi) {
                "Initial ad budget must cover at least 1 impression ($safeCpi pts)"
            }
        }

        val amountUsd = Math.round(safeCost * pointValueUsd.coerceIn(0.0001, 1.0) * 10000.0) / 10000.0
        val adId = "ad_" + UUID.randomUUID().toString().replace("-", "").take(20)
        val adRef = db.collection("ad_campaigns").document(adId)
        val walletRef = db.collection("wallets").document(uid)
        val txRef = walletRef.collection("transactions").document("tx_$adId")

        db.runTransaction { tx ->
            val walletSnap = tx.get(walletRef)
            val currentPoints = if (walletSnap.exists()) {
                (walletSnap.getLong("points") ?: 0L).coerceAtLeast(0L)
            } else 0L

            if (!walletSnap.exists() || currentPoints < safeCost) {
                throw InsufficientWalletBalanceException(
                    requiredPoints = safeCost,
                    availablePoints = currentPoints
                )
            }

            val curBalanceUsd = (walletSnap.getDouble("balanceUsd") ?: 0.0).coerceAtLeast(0.0)
            val nextPoints = currentPoints - safeCost
            val nextUsd = (Math.round((curBalanceUsd - amountUsd).coerceAtLeast(0.0) * 10000.0) / 10000.0)
                .coerceAtMost(curBalanceUsd)

            tx.update(
                walletRef,
                mapOf(
                    "points" to nextPoints,
                    "balanceUsd" to nextUsd,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            tx.set(
                adRef,
                mapOf(
                    "userId" to uid,
                    "username" to username.ifBlank { "creator_${uid.take(6)}" }.take(50),
                    "title" to cleanTitle,
                    "details" to cleanDetails,
                    "mediaType" to safeMediaType,
                    "mediaUrl" to mediaUrl.trim().take(2000),
                    "templateId" to templateId.trim().take(80),
                    "adType" to safeAdType,
                    "ctaUrl" to cleanCta,
                    "budgetMode" to safeBudgetMode,
                    "durationDays" to safeDurationDays,
                    "expiresAtMs" to expiresAtMs,
                    "pointsRemaining" to initialRemaining,
                    "pointsSpentTotal" to 0L,
                    "costPerImpression" to safeCpi,
                    "pointsCost" to safeCost,
                    "amountUsd" to amountUsd,
                    "status" to "active",
                    "impressionsCount" to 0L,
                    "clicksCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            tx.set(
                txRef,
                mapOf(
                    "userId" to uid,
                    "type" to "ad_spend",
                    "pointsDelta" to -safeCost,
                    "amountDelta" to -amountUsd,
                    "description" to "إعلان ممول (${if (safeAdType == "interstitial") "بيني" else "ثابت"}): $cleanTitle".take(300),
                    "status" to "completed",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()

        adId
    }.onFailure { err ->
        if (err is CancellationException) throw err
        if (err !is InsufficientWalletBalanceException) {
            FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "ad_campaigns", auth)
        }
    }

    suspend fun adminCreateAdCampaign(
        username: String,
        title: String,
        details: String,
        mediaType: String,
        mediaUrl: String,
        templateId: String,
        adType: String,
        ctaUrl: String,
        budgetMode: String,
        durationDays: Long,
        pointsRemaining: Long,
        costPerImpression: Long,
        pointValueUsd: Double
    ): Result<String> = runCatching {
        val adminUid = requireUid()
        val cleanTitle = title.trim().take(120)
        val cleanDetails = details.trim().take(500)
        val cleanCta = AdCampaign.normalizeCtaUrl(ctaUrl)
        val safeMediaType = when (mediaType) {
            "video" -> "video"
            "image" -> "image"
            else -> "template_image"
        }
        val safeAdType = if (adType == "interstitial") "interstitial" else "banner"
        val safeBudgetMode = if (budgetMode == "until_balance_depleted") "until_balance_depleted" else "fixed_duration"
        val safeCpi = costPerImpression.coerceIn(1L, 1000L)
        val safeDurationDays = if (safeBudgetMode == "fixed_duration") durationDays.coerceIn(1L, 365L) else 0L
        val expiresAtMs = if (safeBudgetMode == "fixed_duration") {
            System.currentTimeMillis() + safeDurationDays * 86_400_000L
        } else 0L
        val safeRemaining = if (safeBudgetMode == "until_balance_depleted") {
            pointsRemaining.coerceIn(safeCpi, 1_000_000L)
        } else 0L

        require(cleanTitle.isNotEmpty() && cleanDetails.isNotEmpty()) {
            "Ad title and details are required"
        }
        require(ctaUrl.isBlank() || cleanCta.isNotEmpty()) {
            "Destination link must be a valid http(s) URL"
        }
        if (safeMediaType == "video" || safeMediaType == "image") {
            require(mediaUrl.trim().startsWith("https://")) {
                "Ad media URL is missing"
            }
        }

        val adId = "ad_adm_" + UUID.randomUUID().toString().replace("-", "").take(16)
        val amountUsd = Math.round(safeRemaining * pointValueUsd.coerceIn(0.0001, 1.0) * 10000.0) / 10000.0
        db.collection("ad_campaigns").document(adId).set(
            mapOf(
                "userId" to adminUid,
                "username" to username.ifBlank { "vyora_admin" }.take(50),
                "title" to cleanTitle,
                "details" to cleanDetails,
                "mediaType" to safeMediaType,
                "mediaUrl" to mediaUrl.trim().take(2000),
                "templateId" to templateId.trim().take(80),
                "adType" to safeAdType,
                "ctaUrl" to cleanCta,
                "budgetMode" to safeBudgetMode,
                "durationDays" to safeDurationDays,
                "expiresAtMs" to expiresAtMs,
                "pointsRemaining" to safeRemaining,
                "pointsSpentTotal" to 0L,
                "costPerImpression" to safeCpi,
                "pointsCost" to safeRemaining,
                "amountUsd" to amountUsd,
                "status" to "active",
                "impressionsCount" to 0L,
                "clicksCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        adId
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "ad_campaigns", auth)
    }

    suspend fun updateUserAdCampaign(
        adId: String,
        title: String,
        details: String,
        mediaType: String,
        mediaUrl: String,
        templateId: String,
        adType: String,
        ctaUrl: String,
        budgetMode: String,
        durationDays: Long,
        expiresAtMs: Long,
        status: String
    ): Result<Unit> = runCatching {
        requireUid()
        val cleanTitle = title.trim().take(120)
        val cleanDetails = details.trim().take(500)
        val cleanCta = AdCampaign.normalizeCtaUrl(ctaUrl)
        val safeMediaType = when (mediaType) {
            "video" -> "video"
            "image" -> "image"
            else -> "template_image"
        }
        val safeAdType = if (adType == "interstitial") "interstitial" else "banner"
        val safeBudgetMode = if (budgetMode == "until_balance_depleted") "until_balance_depleted" else "fixed_duration"
        val safeStatus = if (status in listOf("active", "paused", "depleted")) status else "paused"
        require(cleanTitle.isNotEmpty() && cleanDetails.isNotEmpty()) {
            "Ad title and details are required"
        }
        require(ctaUrl.isBlank() || cleanCta.isNotEmpty()) {
            "Destination link must be a valid http(s) URL"
        }
        if (safeMediaType == "video" || safeMediaType == "image") {
            require(mediaUrl.trim().startsWith("https://")) {
                "Ad media URL is missing"
            }
        }
        db.collection("ad_campaigns").document(adId).update(
            mapOf(
                "title" to cleanTitle,
                "details" to cleanDetails,
                "mediaType" to safeMediaType,
                "mediaUrl" to mediaUrl.trim().take(2000),
                "templateId" to templateId.trim().take(80),
                "adType" to safeAdType,
                "ctaUrl" to cleanCta,
                "budgetMode" to safeBudgetMode,
                "durationDays" to durationDays.coerceIn(0L, 365L),
                "expiresAtMs" to expiresAtMs.coerceAtLeast(0L),
                "status" to safeStatus,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "ad_campaigns/$adId", auth)
    }

    suspend fun topUpAdBudgetFromWallet(
        adId: String,
        additionalPoints: Long,
        pointValueUsd: Double
    ): Result<Unit> = runCatching {
        val uid = requireUid()
        val safeAdd = additionalPoints.coerceIn(1L, 500_000L)
        val addUsd = Math.round(safeAdd * pointValueUsd.coerceIn(0.0001, 1.0) * 10000.0) / 10000.0
        val adRef = db.collection("ad_campaigns").document(adId)
        val walletRef = db.collection("wallets").document(uid)
        val txRef = walletRef.collection("transactions").document(
            "tx_topup_${adId}_${UUID.randomUUID().toString().replace("-", "").take(8)}"
        )

        db.runTransaction { tx ->
            val walletSnap = tx.get(walletRef)
            val adSnap = tx.get(adRef)
            val currentPoints = if (walletSnap.exists()) {
                (walletSnap.getLong("points") ?: 0L).coerceAtLeast(0L)
            } else 0L

            if (!walletSnap.exists() || currentPoints < safeAdd) {
                throw InsufficientWalletBalanceException(
                    requiredPoints = safeAdd,
                    availablePoints = currentPoints
                )
            }
            require(adSnap.exists()) { "Ad campaign does not exist" }

            val curBalanceUsd = (walletSnap.getDouble("balanceUsd") ?: 0.0).coerceAtLeast(0.0)
            val nextPoints = currentPoints - safeAdd
            val nextUsd = (Math.round((curBalanceUsd - addUsd).coerceAtLeast(0.0) * 10000.0) / 10000.0)
                .coerceAtMost(curBalanceUsd)

            val curRemaining = (adSnap.getLong("pointsRemaining") ?: 0L).coerceAtLeast(0L)
            val curCost = (adSnap.getLong("pointsCost") ?: 0L).coerceAtLeast(0L)
            val curAdUsd = (adSnap.getDouble("amountUsd") ?: 0.0).coerceAtLeast(0.0)
            val curStatus = adSnap.getString("status") ?: "active"
            val nextAdStatus = if (curStatus == "depleted" || curStatus == "active") "active" else "paused"
            val adTitle = adSnap.getString("title").orEmpty()

            tx.update(
                walletRef,
                mapOf(
                    "points" to nextPoints,
                    "balanceUsd" to nextUsd,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            tx.update(
                adRef,
                mapOf(
                    "pointsRemaining" to (curRemaining + safeAdd),
                    "pointsCost" to (curCost + safeAdd),
                    "amountUsd" to (Math.round((curAdUsd + addUsd) * 10000.0) / 10000.0),
                    "status" to nextAdStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            tx.set(
                txRef,
                mapOf(
                    "userId" to uid,
                    "type" to "ad_spend",
                    "pointsDelta" to -safeAdd,
                    "amountDelta" to -addUsd,
                    "description" to "تزويد رصيد إعلان: $adTitle (+$safeAdd نقطة)".take(300),
                    "status" to "completed",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        if (err !is InsufficientWalletBalanceException) {
            FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "ad_campaigns/$adId", auth)
        }
    }

    suspend fun adminUpdateAdCampaignFull(
        adId: String,
        title: String,
        details: String,
        mediaType: String,
        mediaUrl: String,
        templateId: String,
        adType: String,
        ctaUrl: String,
        budgetMode: String,
        durationDays: Long,
        expiresAtMs: Long,
        pointsRemaining: Long,
        costPerImpression: Long,
        pointsCost: Long,
        status: String,
        pointValueUsd: Double
    ): Result<Unit> = runCatching {
        requireUid()
        val cleanTitle = title.trim().take(120)
        val cleanDetails = details.trim().take(500)
        val cleanCta = AdCampaign.normalizeCtaUrl(ctaUrl)
        val safeMediaType = when (mediaType) {
            "video" -> "video"
            "image" -> "image"
            else -> "template_image"
        }
        val safeAdType = if (adType == "interstitial") "interstitial" else "banner"
        val safeBudgetMode = if (budgetMode == "until_balance_depleted") "until_balance_depleted" else "fixed_duration"
        val safeStatus = if (status in listOf("active", "paused", "depleted", "rejected")) status else "paused"
        val safeCost = pointsCost.coerceIn(0L, 1_000_000L)
        val amountUsd = Math.round(safeCost * pointValueUsd.coerceIn(0.0001, 1.0) * 10000.0) / 10000.0

        require(cleanTitle.isNotEmpty() && cleanDetails.isNotEmpty()) {
            "Ad title and details are required"
        }
        require(ctaUrl.isBlank() || cleanCta.isNotEmpty()) {
            "Destination link must be a valid http(s) URL"
        }

        db.collection("ad_campaigns").document(adId).update(
            mapOf(
                "title" to cleanTitle,
                "details" to cleanDetails,
                "mediaType" to safeMediaType,
                "mediaUrl" to mediaUrl.trim().take(2000),
                "templateId" to templateId.trim().take(80),
                "adType" to safeAdType,
                "ctaUrl" to cleanCta,
                "budgetMode" to safeBudgetMode,
                "durationDays" to durationDays.coerceIn(0L, 365L),
                "expiresAtMs" to expiresAtMs.coerceAtLeast(0L),
                "pointsRemaining" to pointsRemaining.coerceIn(0L, 1_000_000L),
                "costPerImpression" to costPerImpression.coerceIn(1L, 1000L),
                "pointsCost" to safeCost,
                "amountUsd" to amountUsd,
                "status" to safeStatus,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "ad_campaigns/$adId", auth)
    }

    suspend fun deleteAdCampaignAndSnapshot(adId: String): Result<AdCampaign?> = runCatching {
        requireUid()
        val ref = db.collection("ad_campaigns").document(adId.trim())
        val existing = runCatching { ref.get().await() }.getOrNull()
            ?.toObject(AdCampaign::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        ref.delete().await()
        existing
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.DELETE, "ad_campaigns/$adId", auth)
    }

    suspend fun deleteAdCampaign(adId: String): Result<Unit> =
        deleteAdCampaignAndSnapshot(adId).map { }

    suspend fun updateAdStatus(adId: String, nextStatus: String): Result<Unit> = runCatching {
        requireUid()
        val safeStatus = if (nextStatus in listOf("active", "paused", "depleted", "rejected")) nextStatus else "paused"
        db.collection("ad_campaigns").document(adId)
            .update(
                mapOf(
                    "status" to safeStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "ad_campaigns/$adId", auth)
    }

    suspend fun recordAdMetric(adId: String, isClick: Boolean): Result<Unit> = runCatching {
        requireUid()
        val adRef = db.collection("ad_campaigns").document(adId)
        db.runTransaction { tx ->
            val snap = tx.get(adRef)
            if (!snap.exists() || snap.getString("status") != "active") return@runTransaction
            if (isClick) {
                val cur = (snap.getLong("clicksCount") ?: 0L).coerceAtLeast(0L)
                tx.update(
                    adRef,
                    mapOf(
                        "clicksCount" to (cur + 1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                val mode = snap.getString("budgetMode") ?: "fixed_duration"
                val curImp = (snap.getLong("impressionsCount") ?: 0L).coerceAtLeast(0L)
                if (mode == "until_balance_depleted") {
                    val cpi = (snap.getLong("costPerImpression") ?: 1L).coerceAtLeast(1L)
                    val rem = (snap.getLong("pointsRemaining") ?: 0L).coerceAtLeast(0L)
                    val spent = (snap.getLong("pointsSpentTotal") ?: 0L).coerceAtLeast(0L)
                    if (rem >= cpi) {
                        val nextRem = rem - cpi
                        val nextStatus = if (nextRem >= cpi) "active" else "depleted"
                        tx.update(
                            adRef,
                            mapOf(
                                "impressionsCount" to (curImp + 1L),
                                "pointsRemaining" to nextRem,
                                "pointsSpentTotal" to (spent + cpi),
                                "status" to nextStatus,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                } else {
                    val expiresAtMs = snap.getLong("expiresAtMs") ?: 0L
                    if (expiresAtMs <= 0L || System.currentTimeMillis() <= expiresAtMs) {
                        tx.update(
                            adRef,
                            mapOf(
                                "impressionsCount" to (curImp + 1L),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
            }
        }.await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
    }

    suspend fun saveChannelAdminSettings(
        channelPurchaseEnabled: Boolean,
        defaultChannelPricePoints: Long,
        defaultChannelFeatures: List<String>,
        quranRadioEnabled: Boolean,
        quranRadioTitle: String,
        quranRadioStreamUrl: String,
        channelPaymentNotes: String,
        channelPrice6MonthsPoints: Long? = null,
        channelPrice12MonthsPoints: Long? = null,
        channelAdMinSharePercent: Long? = null,
        channelAdMaxSharePercent: Long? = null,
        channelAdDefaultSharePercent: Long? = null,
        channelAdImpressionRewardPoints: Long? = null,
        channelAdClickRewardPoints: Long? = null,
        channelSubMinPricePoints: Long? = null,
        channelSubMaxPricePoints: Long? = null,
        channelSubPlatformPercent: Long? = null,
        globalNewsTickerEnabled: Boolean? = null,
        globalNewsTickerSpeed: String? = null
    ): Result<Unit> = runCatching {
        val adminUid = requireUid()
        val current = getCurrentGlobalSettings()
        val resolvedTitle = quranRadioTitle.trim()
            .ifBlank { com.example.data.model.QuranRadioDefaults.DEFAULT_TITLE_AR }
            .take(120)
        val resolvedStreamUrl = quranRadioStreamUrl.trim().let { raw ->
            if (raw.startsWith("https://")) raw.take(1000)
            else com.example.data.model.QuranRadioDefaults.DEFAULT_STREAM_URL
        }
        val minAdShare = (channelAdMinSharePercent ?: current.channelAdMinSharePercent).coerceIn(0L, 100L)
        val maxAdShare = (channelAdMaxSharePercent ?: current.channelAdMaxSharePercent).coerceIn(minAdShare, 100L)
        val defAdShare = (channelAdDefaultSharePercent ?: current.channelAdDefaultSharePercent).coerceIn(minAdShare, maxAdShare)
        val minSubPrice = (channelSubMinPricePoints ?: current.channelSubMinPricePoints).coerceIn(1L, 10_000_000L)
        val maxSubPrice = (channelSubMaxPricePoints ?: current.channelSubMaxPricePoints).coerceIn(minSubPrice, 10_000_000L)
        val safePrice6 = (channelPrice6MonthsPoints ?: defaultChannelPricePoints).coerceIn(1L, 10_000_000L)
        val safePrice12 = (channelPrice12MonthsPoints ?: current.channelPrice12MonthsPoints).coerceIn(1L, 10_000_000L)
        val updated = current.copy(
            channelPurchaseEnabled = channelPurchaseEnabled,
            defaultChannelPricePoints = safePrice6,
            channelPrice6MonthsPoints = safePrice6,
            channelPrice12MonthsPoints = safePrice12,
            defaultChannelFeatures = defaultChannelFeatures
                .map { it.trim().take(180) }
                .filter { it.isNotBlank() }
                .take(30),
            quranRadioEnabled = quranRadioEnabled,
            quranRadioTitle = resolvedTitle,
            quranRadioStreamUrl = resolvedStreamUrl,
            channelPaymentNotes = channelPaymentNotes.trim().take(1000),
            channelAdMinSharePercent = minAdShare,
            channelAdMaxSharePercent = maxAdShare,
            channelAdDefaultSharePercent = defAdShare,
            channelAdImpressionRewardPoints = (channelAdImpressionRewardPoints ?: current.channelAdImpressionRewardPoints).coerceIn(0L, 50L),
            channelAdClickRewardPoints = (channelAdClickRewardPoints ?: current.channelAdClickRewardPoints).coerceIn(0L, 200L),
            channelSubMinPricePoints = minSubPrice,
            channelSubMaxPricePoints = maxSubPrice,
            channelSubPlatformPercent = (channelSubPlatformPercent ?: current.channelSubPlatformPercent).coerceIn(0L, 90L),
            globalNewsTickerEnabled = globalNewsTickerEnabled ?: current.globalNewsTickerEnabled,
            globalNewsTickerSpeed = com.example.data.model.NewsTickerSpeed.fromKey(
                globalNewsTickerSpeed ?: current.globalNewsTickerSpeed
            ).key
        )
        db.collection("admin_settings").document("global")
            .set(buildSettingsMap(updated, adminUid)).await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "admin_settings/global", auth)
    }

    suspend fun adminUpdateChatMessageEditWindow(minutes: Long): Result<Unit> = runCatching {
        val adminUid = requireUid()
        val current = getCurrentGlobalSettings()
        val updated = current.copy(
            chatMessageEditWindowMin = minutes.coerceIn(5L, 30L)
        )
        db.collection("admin_settings").document("global")
            .set(buildSettingsMap(updated, adminUid)).await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "admin_settings/global", auth)
    }

    suspend fun seedDemoContent(
        selectedCategories: Set<String>,
        videosPerCategory: Int = 3,
        includeUsers: Boolean = true
    ): Result<com.example.data.remote.DemoSeedReport> =
        com.example.data.remote.DemoContentSeeder(db, auth).seedDemoData(
            selectedCategories = selectedCategories,
            videosPerCategory = videosPerCategory,
            includeUsers = includeUsers
        )

    suspend fun clearSeededDemoContent(): Result<com.example.data.remote.DemoClearReport> =
        com.example.data.remote.DemoContentSeeder(db, auth).clearSeededDemoData()
}
