package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.AdminSettings
import com.example.data.model.Agency
import com.example.data.model.AgencyBonusClaim
import com.example.data.model.AgencyCalculator
import com.example.data.model.AgencyInviteCodeMap
import com.example.data.model.AgencyJoinRequest
import com.example.data.model.AgencyLedgerEntry
import com.example.data.model.AgencyMember
import com.example.data.model.AgencyPayoutRequest
import com.example.data.model.UserProfile
import com.example.data.remote.FirestoreErrorHandler
import com.example.data.remote.OperationType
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
import java.util.Locale
import java.util.UUID

class AgencyRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id)),
        auth = FirebaseAuth.getInstance()
    )

    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User must be signed in.")

    // --- Live Streams / Observation ---

    fun observeAllAgenciesAdmin(): Flow<List<Agency>> =
        db.collection("agencies")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(Agency::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "agencies", auth)
                emit(emptyList())
            }

    fun observeManagedAgencies(managerUserId: String): Flow<List<Agency>> =
        db.collection("agencies")
            .whereEqualTo("managerUserId", managerUserId)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(Agency::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "agencies", auth)
                emit(emptyList())
            }

    fun observeMyAgencyMembership(hostUserId: String): Flow<AgencyMember?> =
        db.collection("agency_members").document(hostUserId)
            .snapshots()
            .map { snap ->
                if (!snap.exists()) null
                else snap.toObject(AgencyMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?.takeIf { it.status == AgencyMember.STATUS_ACTIVE }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.GET, "agency_members/$hostUserId", auth)
                emit(null)
            }

    fun observeAllMembersAdmin(): Flow<List<AgencyMember>> =
        db.collection("agency_members")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(AgencyMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.totalGiftPoints }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "agency_members", auth)
                emit(emptyList())
            }

    fun observeManagedMembers(managerUserId: String): Flow<List<AgencyMember>> =
        db.collection("agency_members")
            .whereEqualTo("managerUserId", managerUserId)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(AgencyMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.filter { it.status == AgencyMember.STATUS_ACTIVE }
                    .sortedByDescending { it.totalGiftPoints }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "agency_members", auth)
                emit(emptyList())
            }

    fun observeAllJoinRequestsAdmin(): Flow<List<AgencyJoinRequest>> =
        db.collection("agency_join_requests")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(AgencyJoinRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "agency_join_requests", auth)
                emit(emptyList())
            }

    fun observeManagedJoinRequests(managerUserId: String): Flow<List<AgencyJoinRequest>> =
        db.collection("agency_join_requests")
            .whereEqualTo("managerUserId", managerUserId)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(AgencyJoinRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "agency_join_requests", auth)
                emit(emptyList())
            }

    fun observeMyJoinRequests(hostUserId: String): Flow<List<AgencyJoinRequest>> =
        db.collection("agency_join_requests")
            .whereEqualTo("hostUserId", hostUserId)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(AgencyJoinRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "agency_join_requests", auth)
                emit(emptyList())
            }

    fun observeAllLedgerAdmin(): Flow<List<AgencyLedgerEntry>> =
        db.collection("agency_ledger")
            .limit(200)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(AgencyLedgerEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "agency_ledger", auth)
                emit(emptyList())
            }

    fun observeManagedLedger(managerUserId: String): Flow<List<AgencyLedgerEntry>> =
        db.collection("agency_ledger")
            .whereEqualTo("managerUserId", managerUserId)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(AgencyLedgerEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "agency_ledger", auth)
                emit(emptyList())
            }

    fun observeAllPayoutsAdmin(): Flow<List<AgencyPayoutRequest>> =
        db.collection("agency_payout_requests")
            .limit(150)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(AgencyPayoutRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "agency_payout_requests", auth)
                emit(emptyList())
            }

    fun observeManagedPayouts(managerUserId: String): Flow<List<AgencyPayoutRequest>> =
        db.collection("agency_payout_requests")
            .whereEqualTo("managerUserId", managerUserId)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(AgencyPayoutRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.LIST, "agency_payout_requests", auth)
                emit(emptyList())
            }

    // --- Admin Actions ---

    suspend fun createOrUpdateAgency(
        existingAgencyId: String?,
        name: String,
        description: String,
        manager: UserProfile,
        commissionPercent: Long,
        useCustomBonusRules: Boolean,
        bonusPercent: Long,
        flatBonusPoints: Long,
        minMonthlyHours: Long,
        minActiveHosts: Long,
        minMonthlyGiftPoints: Long,
        customInviteCode: String? = null
    ): Result<Agency> = runCatching {
        val adminUid = requireUid()
        val cleanName = name.trim().take(100)
        require(cleanName.isNotEmpty()) { "Agency name is required" }
        val managerUid = manager.resolvedUserId()
        require(managerUid.isNotBlank()) { "Agency manager is required" }

        val safeCommission = commissionPercent.coerceIn(0L, 50L)
        val safeBonusPct = bonusPercent.coerceIn(0L, 50L)
        val safeFlatBonus = flatBonusPoints.coerceIn(0L, 10_000_000L)
        val safeMinHours = minMonthlyHours.coerceIn(1L, 10000L)
        val safeMinHosts = minActiveHosts.coerceIn(1L, 500L)
        val safeMinGiftPts = minMonthlyGiftPoints.coerceIn(1L, 100_000_000L)
        val cleanDesc = description.trim().take(500)
        val monthKey = AgencyCalculator.currentMonthKey()

        if (existingAgencyId.isNullOrBlank()) {
            val agencyId = "ag_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            var code = AgencyCalculator.normalizeInviteCode(customInviteCode.orEmpty())
                .takeIf { it.length >= 4 } ?: AgencyCalculator.generateInviteCode()
            // Ensure unique invite code if colliding
            repeat(4) {
                val snap = runCatching { db.collection("agency_codes").document(code).get().await() }.getOrNull()
                if (snap != null && snap.exists()) {
                    code = AgencyCalculator.generateInviteCode()
                }
            }

            val agencyRef = db.collection("agencies").document(agencyId)
            val codeRef = db.collection("agency_codes").document(code)
            val mgrProfileRef = db.collection("profiles").document(managerUid)

            db.runTransaction { tx ->
                val mgrSnap = tx.get(mgrProfileRef)
                val codeSnap = tx.get(codeRef)
                require(!codeSnap.exists()) { "INVITE_CODE_TAKEN" }

                tx.set(
                    agencyRef,
                    mapOf(
                        "name" to cleanName,
                        "description" to cleanDesc,
                        "inviteCode" to code,
                        "status" to Agency.STATUS_ACTIVE,
                        "managerUserId" to managerUid,
                        "managerUsername" to manager.username.ifBlank { "manager" }.take(50),
                        "managerDisplayName" to manager.displayName.ifBlank { manager.username }.take(80),
                        "commissionPercent" to safeCommission,
                        "bonusPercent" to safeBonusPct,
                        "flatBonusPoints" to safeFlatBonus,
                        "minMonthlyHours" to safeMinHours,
                        "minActiveHosts" to safeMinHosts,
                        "minMonthlyGiftPoints" to safeMinGiftPts,
                        "useCustomBonusRules" to useCustomBonusRules,
                        "membersCount" to 0L,
                        "totalLiveSeconds" to 0L,
                        "monthKey" to monthKey,
                        "monthLiveSeconds" to 0L,
                        "monthGiftPoints" to 0L,
                        "totalGiftPoints" to 0L,
                        "totalCommissionPoints" to 0L,
                        "totalBonusPoints" to 0L,
                        "totalEarnedPoints" to 0L,
                        "availableBalancePoints" to 0L,
                        "pendingPayoutPoints" to 0L,
                        "totalPaidOutPoints" to 0L,
                        "lastGiftStreamId" to "",
                        "lastGiftId" to "",
                        "lastBonusMonthKey" to "",
                        "createdBy" to adminUid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    codeRef,
                    mapOf(
                        "code" to code,
                        "agencyId" to agencyId,
                        "agencyName" to cleanName,
                        "status" to Agency.STATUS_ACTIVE,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (mgrSnap.exists()) {
                    tx.update(
                        mgrProfileRef,
                        mapOf(
                            "agencyId" to agencyId,
                            "agencyName" to cleanName,
                            "agencyRole" to "manager",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()

            Agency(
                id = agencyId,
                name = cleanName,
                description = cleanDesc,
                inviteCode = code,
                status = Agency.STATUS_ACTIVE,
                managerUserId = managerUid,
                managerUsername = manager.username,
                managerDisplayName = manager.displayName,
                commissionPercent = safeCommission,
                bonusPercent = safeBonusPct,
                flatBonusPoints = safeFlatBonus,
                minMonthlyHours = safeMinHours,
                minActiveHosts = safeMinHosts,
                minMonthlyGiftPoints = safeMinGiftPts,
                useCustomBonusRules = useCustomBonusRules,
                monthKey = monthKey,
                createdBy = adminUid
            )
        } else {
            val agencyRef = db.collection("agencies").document(existingAgencyId)
            val snap = agencyRef.get().await()
            val current = snap.toObject(Agency::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: throw IllegalStateException("Agency not found")
            val nextCode = AgencyCalculator.normalizeInviteCode(customInviteCode.orEmpty())
                .takeIf { it.length >= 4 } ?: current.inviteCode

            val oldCodeRef = db.collection("agency_codes").document(current.inviteCode)
            val newCodeRef = db.collection("agency_codes").document(nextCode)
            val mgrProfileRef = db.collection("profiles").document(managerUid)

            db.runTransaction { tx ->
                val agSnap = tx.get(agencyRef)
                val mgrSnap = tx.get(mgrProfileRef)
                val newCodeSnap = if (nextCode != current.inviteCode) tx.get(newCodeRef) else null
                require(agSnap.exists()) { "Agency not found" }
                if (newCodeSnap != null && newCodeSnap.exists()) {
                    throw IllegalStateException("INVITE_CODE_TAKEN")
                }

                tx.update(
                    agencyRef,
                    mapOf(
                        "name" to cleanName,
                        "description" to cleanDesc,
                        "inviteCode" to nextCode,
                        "managerUserId" to managerUid,
                        "managerUsername" to manager.username.ifBlank { "manager" }.take(50),
                        "managerDisplayName" to manager.displayName.ifBlank { manager.username }.take(80),
                        "commissionPercent" to safeCommission,
                        "bonusPercent" to safeBonusPct,
                        "flatBonusPoints" to safeFlatBonus,
                        "minMonthlyHours" to safeMinHours,
                        "minActiveHosts" to safeMinHosts,
                        "minMonthlyGiftPoints" to safeMinGiftPts,
                        "useCustomBonusRules" to useCustomBonusRules,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (nextCode != current.inviteCode && current.inviteCode.isNotBlank()) {
                    tx.delete(oldCodeRef)
                }
                tx.set(
                    newCodeRef,
                    mapOf(
                        "code" to nextCode,
                        "agencyId" to existingAgencyId,
                        "agencyName" to cleanName,
                        "status" to current.status,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (mgrSnap.exists()) {
                    tx.update(
                        mgrProfileRef,
                        mapOf(
                            "agencyId" to existingAgencyId,
                            "agencyName" to cleanName,
                            "agencyRole" to "manager",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()

            // Sync managerUserId / agencyName on existing members & requests if changed
            if (managerUid != current.managerUserId || cleanName != current.name) {
                runCatching {
                    val membersSnap = db.collection("agency_members").whereEqualTo("agencyId", existingAgencyId).get().await()
                    val reqsSnap = db.collection("agency_join_requests").whereEqualTo("agencyId", existingAgencyId).get().await()
                    val batch = db.batch()
                    membersSnap.documents.forEach { doc ->
                        batch.update(doc.reference, mapOf("managerUserId" to managerUid, "agencyName" to cleanName, "updatedAt" to FieldValue.serverTimestamp()))
                    }
                    reqsSnap.documents.forEach { doc ->
                        batch.update(doc.reference, mapOf("managerUserId" to managerUid, "agencyName" to cleanName, "updatedAt" to FieldValue.serverTimestamp()))
                    }
                    batch.commit().await()
                }
            }

            current.copy(
                name = cleanName,
                description = cleanDesc,
                inviteCode = nextCode,
                managerUserId = managerUid,
                managerUsername = manager.username,
                managerDisplayName = manager.displayName,
                commissionPercent = safeCommission,
                bonusPercent = safeBonusPct,
                flatBonusPoints = safeFlatBonus,
                minMonthlyHours = safeMinHours,
                minActiveHosts = safeMinHosts,
                minMonthlyGiftPoints = safeMinGiftPts,
                useCustomBonusRules = useCustomBonusRules
            )
        }
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "agencies", auth)
    }

    suspend fun toggleAgencyStatus(agency: Agency): Result<String> = runCatching {
        requireUid()
        val nextStatus = if (agency.status == Agency.STATUS_ACTIVE) Agency.STATUS_PAUSED else Agency.STATUS_ACTIVE
        val agencyRef = db.collection("agencies").document(agency.id)
        val codeRef = db.collection("agency_codes").document(agency.inviteCode)

        db.runTransaction { tx ->
            val agSnap = tx.get(agencyRef)
            val codeSnap = if (agency.inviteCode.isNotBlank()) tx.get(codeRef) else null
            require(agSnap.exists()) { "Agency not found" }
            tx.update(agencyRef, mapOf("status" to nextStatus, "updatedAt" to FieldValue.serverTimestamp()))
            if (codeSnap != null && codeSnap.exists()) {
                tx.update(codeRef, mapOf("status" to nextStatus, "updatedAt" to FieldValue.serverTimestamp()))
            }
        }.await()
        nextStatus
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "agencies/${agency.id}", auth)
    }

    suspend fun regenerateInviteCode(agency: Agency): Result<String> = runCatching {
        requireUid()
        var newCode = AgencyCalculator.generateInviteCode()
        repeat(4) {
            val snap = runCatching { db.collection("agency_codes").document(newCode).get().await() }.getOrNull()
            if (snap != null && snap.exists()) newCode = AgencyCalculator.generateInviteCode()
        }
        val agencyRef = db.collection("agencies").document(agency.id)
        val oldCodeRef = db.collection("agency_codes").document(agency.inviteCode)
        val newCodeRef = db.collection("agency_codes").document(newCode)

        db.runTransaction { tx ->
            val agSnap = tx.get(agencyRef)
            val newCodeSnap = tx.get(newCodeRef)
            require(agSnap.exists()) { "Agency not found" }
            require(!newCodeSnap.exists()) { "Code collision, retry" }
            if (agency.inviteCode.isNotBlank()) tx.delete(oldCodeRef)
            tx.set(
                newCodeRef,
                mapOf(
                    "code" to newCode,
                    "agencyId" to agency.id,
                    "agencyName" to agency.name.take(100),
                    "status" to agency.status,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            tx.update(agencyRef, mapOf("inviteCode" to newCode, "updatedAt" to FieldValue.serverTimestamp()))
        }.await()
        newCode
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "agencies/${agency.id}", auth)
    }

    // --- Broadcaster Code Lookup & Join Request ---

    suspend fun lookupAgencyByCode(rawCode: String): Result<Agency?> = runCatching {
        requireUid()
        val cleanCode = AgencyCalculator.normalizeInviteCode(rawCode)
        require(cleanCode.length >= 4) { "INVALID_CODE" }
        val codeSnap = db.collection("agency_codes").document(cleanCode).get().await()
        if (!codeSnap.exists()) return@runCatching null
        val codeMap = codeSnap.toObject(AgencyInviteCodeMap::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: return@runCatching null
        val agencySnap = db.collection("agencies").document(codeMap.agencyId).get().await()
        if (!agencySnap.exists()) return@runCatching null
        agencySnap.toObject(Agency::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.GET, "agency_codes", auth)
    }

    suspend fun submitJoinRequest(
        hostProfile: UserProfile,
        rawCode: String,
        note: String
    ): Result<AgencyJoinRequest> = runCatching {
        val uid = requireUid()
        val cleanCode = AgencyCalculator.normalizeInviteCode(rawCode)
        require(cleanCode.length >= 4) { "INVALID_CODE" }

        val existingMemberSnap = runCatching { db.collection("agency_members").document(uid).get().await() }.getOrNull()
        val existingMember = existingMemberSnap?.toObject(AgencyMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        if (existingMember != null && existingMember.status == AgencyMember.STATUS_ACTIVE) {
            throw IllegalStateException("ALREADY_IN_AGENCY")
        }

        val codeSnap = db.collection("agency_codes").document(cleanCode).get().await()
        require(codeSnap.exists()) { "AGENCY_NOT_FOUND" }
        val codeMap = codeSnap.toObject(AgencyInviteCodeMap::class.java) ?: throw IllegalStateException("AGENCY_NOT_FOUND")
        val agencySnap = db.collection("agencies").document(codeMap.agencyId).get().await()
        val agency = agencySnap.toObject(Agency::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: throw IllegalStateException("AGENCY_NOT_FOUND")
        require(agency.isActive()) { "AGENCY_PAUSED" }
        require(agency.managerUserId != uid) { "MANAGER_CANNOT_JOIN_AS_HOST" }

        val reqId = "${agency.id}_$uid"
        val reqRef = db.collection("agency_join_requests").document(reqId)
        val cleanNote = note.trim().take(400)

        db.runTransaction { tx ->
            val oldReqSnap = tx.get(reqRef)
            if (oldReqSnap.exists()) {
                val oldStatus = oldReqSnap.getString("status").orEmpty()
                when (oldStatus) {
                    AgencyJoinRequest.STATUS_PENDING -> throw IllegalStateException("REQUEST_ALREADY_PENDING")
                    AgencyJoinRequest.STATUS_APPROVED -> throw IllegalStateException("ALREADY_IN_AGENCY")
                    else -> {
                        tx.update(
                            reqRef,
                            mapOf(
                                "status" to AgencyJoinRequest.STATUS_PENDING,
                                "note" to cleanNote,
                                "reviewedBy" to "",
                                "reviewNote" to "",
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
            } else {
                tx.set(
                    reqRef,
                    mapOf(
                        "agencyId" to agency.id,
                        "agencyName" to agency.name.take(100),
                        "inviteCode" to agency.inviteCode,
                        "managerUserId" to agency.managerUserId,
                        "hostUserId" to uid,
                        "hostUsername" to hostProfile.username.ifBlank { "host_${uid.take(5)}" }.take(50),
                        "hostDisplayName" to hostProfile.displayName.ifBlank { hostProfile.username }.take(80),
                        "hostAvatarUrl" to hostProfile.avatarUrl.take(2000),
                        "note" to cleanNote,
                        "status" to AgencyJoinRequest.STATUS_PENDING,
                        "reviewedBy" to "",
                        "reviewNote" to "",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }.await()

        AgencyJoinRequest(
            id = reqId,
            agencyId = agency.id,
            agencyName = agency.name,
            inviteCode = agency.inviteCode,
            hostUserId = uid,
            hostUsername = hostProfile.username,
            hostDisplayName = hostProfile.displayName,
            hostAvatarUrl = hostProfile.avatarUrl,
            note = cleanNote,
            status = AgencyJoinRequest.STATUS_PENDING
        )
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "agency_join_requests", auth)
    }

    suspend fun reviewJoinRequest(
        request: AgencyJoinRequest,
        approve: Boolean,
        reviewNote: String = ""
    ): Result<Unit> = runCatching {
        val adminUid = requireUid()
        val reqRef = db.collection("agency_join_requests").document(request.id)
        val agencyRef = db.collection("agencies").document(request.agencyId)
        val memberRef = db.collection("agency_members").document(request.hostUserId)
        val hostProfileRef = db.collection("profiles").document(request.hostUserId)
        val cleanReviewNote = reviewNote.trim().take(400)
        val monthKey = AgencyCalculator.currentMonthKey()

        db.runTransaction { tx ->
            val reqSnap = tx.get(reqRef)
            val agSnap = tx.get(agencyRef)
            val memSnap = tx.get(memberRef)
            val profSnap = tx.get(hostProfileRef)

            require(reqSnap.exists() && reqSnap.getString("status") == AgencyJoinRequest.STATUS_PENDING) {
                "Join request is no longer pending"
            }

            if (approve) {
                require(agSnap.exists()) { "Agency not found" }
                val existingStatus = memSnap.getString("status").orEmpty()
                val existingAgency = memSnap.getString("agencyId").orEmpty()
                if (memSnap.exists() && existingStatus == AgencyMember.STATUS_ACTIVE && existingAgency != request.agencyId) {
                    throw IllegalStateException("HOST_ALREADY_IN_OTHER_AGENCY")
                }

                val mgrUid = agSnap.getString("managerUserId").orEmpty()
                val agName = agSnap.getString("name").orEmpty().ifBlank { request.agencyName }
                val curMembers = (agSnap.getLong("membersCount") ?: 0L).coerceAtLeast(0L)
                val shouldIncrementMembers = !memSnap.exists() || existingStatus != AgencyMember.STATUS_ACTIVE || existingAgency != request.agencyId

                tx.update(
                    reqRef,
                    mapOf(
                        "status" to AgencyJoinRequest.STATUS_APPROVED,
                        "reviewedBy" to adminUid,
                        "reviewNote" to cleanReviewNote,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (memSnap.exists() && existingAgency == request.agencyId) {
                    tx.update(
                        memberRef,
                        mapOf(
                            "agencyName" to agName.take(100),
                            "managerUserId" to mgrUid,
                            "status" to AgencyMember.STATUS_ACTIVE,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    tx.set(
                        memberRef,
                        mapOf(
                            "agencyId" to request.agencyId,
                            "agencyName" to agName.take(100),
                            "managerUserId" to mgrUid,
                            "hostUserId" to request.hostUserId,
                            "hostUsername" to request.hostUsername.ifBlank { "host" }.take(50),
                            "hostDisplayName" to request.hostDisplayName.ifBlank { request.hostUsername }.take(80),
                            "hostAvatarUrl" to request.hostAvatarUrl.take(2000),
                            "status" to AgencyMember.STATUS_ACTIVE,
                            "liveSecondsTotal" to 0L,
                            "liveSessionsCount" to 0L,
                            "monthKey" to monthKey,
                            "monthLiveSeconds" to 0L,
                            "monthGiftPoints" to 0L,
                            "totalGiftsCount" to 0L,
                            "totalGiftPoints" to 0L,
                            "hostEarningsPoints" to 0L,
                            "agencyCommissionPoints" to 0L,
                            "lastLiveAtMs" to 0L,
                            "lastGiftStreamId" to "",
                            "lastGiftId" to "",
                            "joinedAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                if (shouldIncrementMembers) {
                    tx.update(
                        agencyRef,
                        mapOf(
                            "membersCount" to curMembers + 1L,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                if (profSnap.exists()) {
                    tx.update(
                        hostProfileRef,
                        mapOf(
                            "agencyId" to request.agencyId,
                            "agencyName" to agName.take(100),
                            "agencyRole" to "host",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            } else {
                tx.update(
                    reqRef,
                    mapOf(
                        "status" to AgencyJoinRequest.STATUS_REJECTED,
                        "reviewedBy" to adminUid,
                        "reviewNote" to cleanReviewNote,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }.await()

        // Notify host about decision
        runCatching {
            val notifId = UUID.randomUUID().toString().replace("-", "")
            db.collection("notifications").document(notifId).set(
                mapOf(
                    "recipientId" to request.hostUserId,
                    "actorId" to adminUid,
                    "actorUsername" to "VYORA",
                    "actorAvatarUrl" to "",
                    "type" to if (approve) "agency_approved" else "agency_rejected",
                    "targetId" to request.agencyId,
                    "message" to if (approve) {
                        "تمت الموافقة على انضمامك إلى وكالة ${request.agencyName} ✓"
                    } else {
                        "تم رفض طلب انضمامك إلى وكالة ${request.agencyName}"
                    }.take(400),
                    "isRead" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "agency_join_requests/${request.id}", auth)
    }

    suspend fun removeMemberFromAgency(member: AgencyMember): Result<Unit> = runCatching {
        requireUid()
        val memberRef = db.collection("agency_members").document(member.hostUserId)
        val agencyRef = db.collection("agencies").document(member.agencyId)
        val profileRef = db.collection("profiles").document(member.hostUserId)

        db.runTransaction { tx ->
            val memSnap = tx.get(memberRef)
            val agSnap = tx.get(agencyRef)
            val profSnap = tx.get(profileRef)

            if (memSnap.exists() && memSnap.getString("status") == AgencyMember.STATUS_ACTIVE) {
                tx.update(
                    memberRef,
                    mapOf(
                        "status" to AgencyMember.STATUS_REMOVED,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (agSnap.exists()) {
                    val cur = (agSnap.getLong("membersCount") ?: 0L).coerceAtLeast(0L)
                    tx.update(
                        agencyRef,
                        mapOf(
                            "membersCount" to (cur - 1L).coerceAtLeast(0L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            if (profSnap.exists()) {
                tx.update(
                    profileRef,
                    mapOf(
                        "agencyId" to "",
                        "agencyName" to "",
                        "agencyRole" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }.await()
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "agency_members/${member.hostUserId}", auth)
    }

    // --- Live Duration & Monthly Bonuses ---

    suspend fun recordLiveSessionDurationForHost(
        hostUserId: String,
        durationSeconds: Long
    ) {
        val currentUid = auth.currentUser?.uid ?: return
        val safeSeconds = durationSeconds.coerceIn(1L, 86400L)
        if (hostUserId.isBlank()) return

        runCatching {
            val memberRef = db.collection("agency_members").document(hostUserId)
            val memSnapPre = memberRef.get().await()
            if (!memSnapPre.exists() || memSnapPre.getString("status") != AgencyMember.STATUS_ACTIVE) return@runCatching
            val agencyId = memSnapPre.getString("agencyId").orEmpty()
            if (agencyId.isBlank()) return@runCatching
            // Only the host themselves (matching security rule) or an admin can record duration
            if (currentUid != hostUserId) {
                val adminDoc = runCatching { db.collection("admins").document(currentUid).get().await() }.getOrNull()
                val email = auth.currentUser?.email.orEmpty().lowercase(Locale.US)
                val isPrimary = auth.currentUser?.isEmailVerified == true &&
                    (email == "mahmoudomran324@gmail.com" || email == "omranyehya210@gmail.com")
                if (!isPrimary && (adminDoc == null || !adminDoc.exists())) return@runCatching
            }

            val agencyRef = db.collection("agencies").document(agencyId)
            val monthKey = AgencyCalculator.currentMonthKey()
            val nowMs = System.currentTimeMillis()

            db.runTransaction { tx ->
                val memSnap = tx.get(memberRef)
                val agSnap = tx.get(agencyRef)
                if (!memSnap.exists() || memSnap.getString("status") != AgencyMember.STATUS_ACTIVE) return@runTransaction
                if (!agSnap.exists() || agSnap.getString("status") != Agency.STATUS_ACTIVE) return@runTransaction

                val curMemTotal = (memSnap.getLong("liveSecondsTotal") ?: 0L).coerceAtLeast(0L)
                val curMemSessions = (memSnap.getLong("liveSessionsCount") ?: 0L).coerceAtLeast(0L)
                val curMemMonthKey = memSnap.getString("monthKey").orEmpty()
                val curMemMonthSec = if (curMemMonthKey == monthKey) {
                    (memSnap.getLong("monthLiveSeconds") ?: 0L).coerceAtLeast(0L)
                } else 0L

                val curAgTotal = (agSnap.getLong("totalLiveSeconds") ?: 0L).coerceAtLeast(0L)
                val curAgMonthKey = agSnap.getString("monthKey").orEmpty()
                val curAgMonthSec = if (curAgMonthKey == monthKey) {
                    (agSnap.getLong("monthLiveSeconds") ?: 0L).coerceAtLeast(0L)
                } else 0L

                tx.update(
                    memberRef,
                    mapOf(
                        "liveSecondsTotal" to curMemTotal + safeSeconds,
                        "liveSessionsCount" to curMemSessions + 1L,
                        "monthKey" to monthKey,
                        "monthLiveSeconds" to curMemMonthSec + safeSeconds,
                        "lastLiveAtMs" to nowMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    agencyRef,
                    mapOf(
                        "totalLiveSeconds" to curAgTotal + safeSeconds,
                        "monthKey" to monthKey,
                        "monthLiveSeconds" to curAgMonthSec + safeSeconds,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
        }
    }

    suspend fun awardMonthlyBonus(
        agency: Agency,
        members: List<AgencyMember>,
        settings: AdminSettings,
        monthKey: String = AgencyCalculator.currentMonthKey()
    ): Result<AgencyBonusClaim> = runCatching {
        val adminUid = requireUid()
        val eval = AgencyCalculator.evaluateMonthlyBonus(agency, members, settings, monthKey)
        require(!eval.alreadyClaimed) { "BONUS_ALREADY_AWARDED" }
        require(eval.isEligible && eval.calculatedBonusPoints > 0L) { "BONUS_TARGET_NOT_MET" }

        val claimId = "${agency.id}_$monthKey"
        val claimRef = db.collection("agency_bonus_claims").document(claimId)
        val agencyRef = db.collection("agencies").document(agency.id)
        val ledgerId = "bonus_${agency.id}_$monthKey"
        val ledgerRef = db.collection("agency_ledger").document(ledgerId)

        db.runTransaction { tx ->
            val claimSnap = tx.get(claimRef)
            val agSnap = tx.get(agencyRef)
            require(!claimSnap.exists()) { "BONUS_ALREADY_AWARDED" }
            require(agSnap.exists() && agSnap.getString("status") == Agency.STATUS_ACTIVE) { "AGENCY_NOT_ACTIVE" }

            val curBonus = (agSnap.getLong("totalBonusPoints") ?: 0L).coerceAtLeast(0L)
            val curEarned = (agSnap.getLong("totalEarnedPoints") ?: 0L).coerceAtLeast(0L)
            val curAvail = (agSnap.getLong("availableBalancePoints") ?: 0L).coerceAtLeast(0L)

            tx.set(
                claimRef,
                mapOf(
                    "agencyId" to agency.id,
                    "managerUserId" to agency.managerUserId,
                    "monthKey" to monthKey,
                    "activeHostsCount" to eval.activeHostsCount,
                    "totalLiveSeconds" to eval.monthLiveSeconds,
                    "totalGiftPoints" to eval.monthGiftPoints,
                    "bonusPoints" to eval.calculatedBonusPoints,
                    "bonusUsd" to eval.calculatedBonusUsd,
                    "awardedBy" to adminUid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            tx.update(
                agencyRef,
                mapOf(
                    "totalBonusPoints" to curBonus + eval.calculatedBonusPoints,
                    "totalEarnedPoints" to curEarned + eval.calculatedBonusPoints,
                    "availableBalancePoints" to curAvail + eval.calculatedBonusPoints,
                    "lastBonusMonthKey" to monthKey,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            tx.set(
                ledgerRef,
                mapOf(
                    "agencyId" to agency.id,
                    "agencyName" to agency.name.take(100),
                    "managerUserId" to agency.managerUserId,
                    "type" to AgencyLedgerEntry.TYPE_MONTHLY_BONUS,
                    "monthKey" to monthKey,
                    "hostUserId" to "",
                    "hostUsername" to "",
                    "senderId" to "",
                    "streamId" to "",
                    "giftId" to "",
                    "grossPoints" to eval.monthGiftPoints,
                    "ratePercent" to eval.bonusPercent,
                    "pointsAmount" to eval.calculatedBonusPoints,
                    "amountUsd" to eval.calculatedBonusUsd,
                    "description" to "مكافأة الأهداف الشهرية ($monthKey) • ${eval.bonusPercent}% + ${eval.flatBonusPoints} نقطة",
                    "status" to "credited",
                    "createdBy" to adminUid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()

        AgencyBonusClaim(
            id = claimId,
            agencyId = agency.id,
            monthKey = monthKey,
            activeHostsCount = eval.activeHostsCount,
            totalLiveSeconds = eval.monthLiveSeconds,
            totalGiftPoints = eval.monthGiftPoints,
            bonusPoints = eval.calculatedBonusPoints,
            bonusUsd = eval.calculatedBonusUsd,
            awardedBy = adminUid
        )
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "agency_bonus_claims", auth)
    }

    // --- Manager Payout Requests & Admin Review ---

    suspend fun submitPayoutRequest(
        agency: Agency,
        pointsRequested: Long,
        method: String,
        accountDetails: String,
        pointValueUsd: Double
    ): Result<AgencyPayoutRequest> = runCatching {
        val uid = requireUid()
        require(agency.managerUserId == uid) { "Only agency manager can request payout" }
        require(agency.isActive()) { "AGENCY_PAUSED" }
        require(pointsRequested > 0L) { "INVALID_AMOUNT" }
        val cleanMethod = when (method.trim().lowercase(Locale.US)) {
            AgencyPayoutRequest.METHOD_VODAFONE_CASH -> AgencyPayoutRequest.METHOD_VODAFONE_CASH
            AgencyPayoutRequest.METHOD_INSTAPAY -> AgencyPayoutRequest.METHOD_INSTAPAY
            AgencyPayoutRequest.METHOD_BANK -> AgencyPayoutRequest.METHOD_BANK
            else -> AgencyPayoutRequest.METHOD_WALLET_TRANSFER
        }
        val resolvedAccount = if (cleanMethod == AgencyPayoutRequest.METHOD_WALLET_TRANSFER) {
            "VYORA Wallet (@${agency.managerUsername.ifBlank { uid.take(8) }})"
        } else {
            accountDetails.trim().take(240)
        }
        require(resolvedAccount.isNotEmpty()) { "Account details are required" }

        val amountUsd = AgencyCalculator.calculateUsd(pointsRequested, pointValueUsd)
        require(amountUsd > 0.0) { "INVALID_AMOUNT" }

        val payoutId = UUID.randomUUID().toString().replace("-", "")
        val payoutRef = db.collection("agency_payout_requests").document(payoutId)
        val agencyRef = db.collection("agencies").document(agency.id)

        db.runTransaction { tx ->
            val agSnap = tx.get(agencyRef)
            require(agSnap.exists() && agSnap.getString("status") == Agency.STATUS_ACTIVE) { "AGENCY_PAUSED" }
            val avail = (agSnap.getLong("availableBalancePoints") ?: 0L).coerceAtLeast(0L)
            val pending = (agSnap.getLong("pendingPayoutPoints") ?: 0L).coerceAtLeast(0L)
            require(avail >= pointsRequested) { "INSUFFICIENT_AGENCY_BALANCE" }

            tx.update(
                agencyRef,
                mapOf(
                    "availableBalancePoints" to avail - pointsRequested,
                    "pendingPayoutPoints" to pending + pointsRequested,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            tx.set(
                payoutRef,
                mapOf(
                    "agencyId" to agency.id,
                    "agencyName" to agency.name.take(100),
                    "managerUserId" to uid,
                    "managerUsername" to agency.managerUsername.ifBlank { "manager" }.take(50),
                    "pointsRequested" to pointsRequested,
                    "amountUsd" to amountUsd,
                    "method" to cleanMethod,
                    "accountDetails" to resolvedAccount,
                    "status" to AgencyPayoutRequest.STATUS_PENDING,
                    "reviewedBy" to "",
                    "reviewNote" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()

        AgencyPayoutRequest(
            id = payoutId,
            agencyId = agency.id,
            agencyName = agency.name,
            managerUserId = uid,
            managerUsername = agency.managerUsername,
            pointsRequested = pointsRequested,
            amountUsd = amountUsd,
            method = cleanMethod,
            accountDetails = resolvedAccount,
            status = AgencyPayoutRequest.STATUS_PENDING
        )
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.WRITE, "agency_payout_requests", auth)
    }

    suspend fun reviewPayoutRequest(
        payout: AgencyPayoutRequest,
        approve: Boolean,
        reviewNote: String = ""
    ): Result<Unit> = runCatching {
        val adminUid = requireUid()
        val payoutRef = db.collection("agency_payout_requests").document(payout.id)
        val agencyRef = db.collection("agencies").document(payout.agencyId)
        val managerWalletRef = db.collection("wallets").document(payout.managerUserId)
        val ledgerRef = db.collection("agency_ledger").document("payout_${payout.id}")
        val walletTxRef = managerWalletRef.collection("transactions").document(UUID.randomUUID().toString().replace("-", ""))
        val cleanNote = reviewNote.trim().take(400)

        db.runTransaction { tx ->
            val pSnap = tx.get(payoutRef)
            val agSnap = tx.get(agencyRef)
            val wSnap = if (approve && payout.method == AgencyPayoutRequest.METHOD_WALLET_TRANSFER) {
                tx.get(managerWalletRef)
            } else null

            require(pSnap.exists() && pSnap.getString("status") == AgencyPayoutRequest.STATUS_PENDING) {
                "Payout request is no longer pending"
            }
            require(agSnap.exists()) { "Agency not found" }

            val curAvail = (agSnap.getLong("availableBalancePoints") ?: 0L).coerceAtLeast(0L)
            val curPending = (agSnap.getLong("pendingPayoutPoints") ?: 0L).coerceAtLeast(0L)
            val curPaid = (agSnap.getLong("totalPaidOutPoints") ?: 0L).coerceAtLeast(0L)
            val pts = payout.pointsRequested

            if (approve) {
                tx.update(
                    payoutRef,
                    mapOf(
                        "status" to AgencyPayoutRequest.STATUS_APPROVED,
                        "reviewedBy" to adminUid,
                        "reviewNote" to cleanNote,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    agencyRef,
                    mapOf(
                        "pendingPayoutPoints" to (curPending - pts).coerceAtLeast(0L),
                        "totalPaidOutPoints" to curPaid + pts,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    ledgerRef,
                    mapOf(
                        "agencyId" to payout.agencyId,
                        "agencyName" to payout.agencyName.take(100),
                        "managerUserId" to payout.managerUserId,
                        "type" to AgencyLedgerEntry.TYPE_PAYOUT_DEBIT,
                        "monthKey" to AgencyCalculator.currentMonthKey(),
                        "hostUserId" to "",
                        "hostUsername" to "",
                        "senderId" to "",
                        "streamId" to "",
                        "giftId" to "",
                        "grossPoints" to pts,
                        "ratePercent" to 100L,
                        "pointsAmount" to -pts,
                        "amountUsd" to -payout.amountUsd,
                        "description" to "صرف مستحقات الوكالة (${payout.method}): ${payout.accountDetails}".take(400),
                        "status" to AgencyPayoutRequest.STATUS_APPROVED,
                        "createdBy" to adminUid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                if (payout.method == AgencyPayoutRequest.METHOD_WALLET_TRANSFER) {
                    if (wSnap != null && wSnap.exists()) {
                        val wPts = (wSnap.getLong("points") ?: 0L).coerceAtLeast(0L)
                        val wUsd = (wSnap.getDouble("balanceUsd") ?: 0.0).coerceAtLeast(0.0)
                        val wTot = (wSnap.getDouble("totalEarnedUsd") ?: 0.0).coerceAtLeast(0.0)
                        tx.update(
                            managerWalletRef,
                            mapOf(
                                "points" to wPts + pts,
                                "balanceUsd" to Math.round((wUsd + payout.amountUsd) * 10000.0) / 10000.0,
                                "totalEarnedUsd" to Math.round((wTot + payout.amountUsd) * 10000.0) / 10000.0,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        tx.set(
                            managerWalletRef,
                            mapOf(
                                "userId" to payout.managerUserId,
                                "points" to pts,
                                "balanceUsd" to payout.amountUsd,
                                "totalEarnedUsd" to payout.amountUsd,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    tx.set(
                        walletTxRef,
                        mapOf(
                            "userId" to payout.managerUserId,
                            "type" to "agency_payout",
                            "pointsDelta" to pts,
                            "amountDelta" to payout.amountUsd,
                            "description" to "صرف مستحقات وكالة ${payout.agencyName}".take(300),
                            "status" to "completed",
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            } else {
                // Reject -> refund escrowed points back to availableBalancePoints
                tx.update(
                    payoutRef,
                    mapOf(
                        "status" to AgencyPayoutRequest.STATUS_REJECTED,
                        "reviewedBy" to adminUid,
                        "reviewNote" to cleanNote,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    agencyRef,
                    mapOf(
                        "availableBalancePoints" to curAvail + pts,
                        "pendingPayoutPoints" to (curPending - pts).coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }.await()

        // Notify agency manager
        runCatching {
            val notifId = UUID.randomUUID().toString().replace("-", "")
            db.collection("notifications").document(notifId).set(
                mapOf(
                    "recipientId" to payout.managerUserId,
                    "actorId" to adminUid,
                    "actorUsername" to "VYORA",
                    "actorAvatarUrl" to "",
                    "type" to if (approve) "agency_payout_approved" else "agency_payout_rejected",
                    "targetId" to payout.agencyId,
                    "message" to if (approve) {
                        "تمت مراجعة وصرف مستحقات وكالة ${payout.agencyName} (${payout.pointsRequested} نقطة)"
                    } else {
                        "تم رفض طلب صرف وكالة ${payout.agencyName} وإعادة النقاط لرصيد الوكالة"
                    }.take(400),
                    "isRead" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        Unit
    }.onFailure { err ->
        if (err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err as Exception, OperationType.UPDATE, "agency_payout_requests/${payout.id}", auth)
    }
}
