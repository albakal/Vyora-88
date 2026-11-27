package com.example.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@IgnoreExtraProperties
data class Agency(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String = "",
    val inviteCode: String = "",
    val status: String = STATUS_ACTIVE, // "active" | "paused"
    val managerUserId: String = "",
    val managerUsername: String = "",
    val managerDisplayName: String = "",
    val commissionPercent: Long = 10L,
    val bonusPercent: Long = 5L,
    val flatBonusPoints: Long = 500L,
    val minMonthlyHours: Long = 20L,
    val minActiveHosts: Long = 2L,
    val minMonthlyGiftPoints: Long = 2000L,
    val useCustomBonusRules: Boolean = false,
    val membersCount: Long = 0L,
    val totalLiveSeconds: Long = 0L,
    val monthKey: String = "",
    val monthLiveSeconds: Long = 0L,
    val monthGiftPoints: Long = 0L,
    val totalGiftPoints: Long = 0L,
    val totalCommissionPoints: Long = 0L,
    val totalBonusPoints: Long = 0L,
    val totalEarnedPoints: Long = 0L,
    val availableBalancePoints: Long = 0L,
    val pendingPayoutPoints: Long = 0L,
    val totalPaidOutPoints: Long = 0L,
    val lastGiftStreamId: String = "",
    val lastGiftId: String = "",
    val lastBonusMonthKey: String = "",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isActive(): Boolean = status == STATUS_ACTIVE

    fun effectiveMinMonthlyHours(global: AdminSettings): Long =
        (if (useCustomBonusRules) minMonthlyHours else global.agencyMinMonthlyHours).coerceIn(1L, 10000L)

    fun effectiveMinActiveHosts(global: AdminSettings): Long =
        (if (useCustomBonusRules) minActiveHosts else global.agencyMinActiveHosts).coerceIn(1L, 500L)

    fun effectiveMinMonthlyGiftPoints(global: AdminSettings): Long =
        (if (useCustomBonusRules) minMonthlyGiftPoints else global.agencyMinMonthlyGiftPoints).coerceIn(1L, 100_000_000L)

    fun effectiveBonusPercent(global: AdminSettings): Long =
        (if (useCustomBonusRules) bonusPercent else global.agencyDefaultBonusPercent).coerceIn(0L, 50L)

    fun effectiveFlatBonusPoints(global: AdminSettings): Long =
        (if (useCustomBonusRules) flatBonusPoints else global.agencyDefaultFlatBonusPoints).coerceIn(0L, 10_000_000L)

    fun monthLiveSecondsFor(targetMonthKey: String): Long =
        if (monthKey == targetMonthKey) monthLiveSeconds.coerceAtLeast(0L) else 0L

    fun monthGiftPointsFor(targetMonthKey: String): Long =
        if (monthKey == targetMonthKey) monthGiftPoints.coerceAtLeast(0L) else 0L

    companion object {
        const val STATUS_ACTIVE = "active"
        const val STATUS_PAUSED = "paused"
    }
}

@IgnoreExtraProperties
data class AgencyInviteCodeMap(
    @DocumentId val id: String = "",
    val code: String = "",
    val agencyId: String = "",
    val agencyName: String = "",
    val status: String = Agency.STATUS_ACTIVE,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class AgencyJoinRequest(
    @DocumentId val id: String = "",
    val agencyId: String = "",
    val agencyName: String = "",
    val inviteCode: String = "",
    val hostUserId: String = "",
    val hostUsername: String = "",
    val hostDisplayName: String = "",
    val hostAvatarUrl: String = "",
    val note: String = "",
    val status: String = STATUS_PENDING, // "pending" | "approved" | "rejected"
    val reviewedBy: String = "",
    val reviewNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        const val STATUS_PENDING = "pending"
        const val STATUS_APPROVED = "approved"
        const val STATUS_REJECTED = "rejected"
    }
}

@IgnoreExtraProperties
data class AgencyMember(
    @DocumentId val id: String = "",
    val agencyId: String = "",
    val agencyName: String = "",
    val hostUserId: String = "",
    val hostUsername: String = "",
    val hostDisplayName: String = "",
    val hostAvatarUrl: String = "",
    val status: String = STATUS_ACTIVE, // "active" | "removed"
    val liveSecondsTotal: Long = 0L,
    val liveSessionsCount: Long = 0L,
    val monthKey: String = "",
    val monthLiveSeconds: Long = 0L,
    val monthGiftPoints: Long = 0L,
    val totalGiftsCount: Long = 0L,
    val totalGiftPoints: Long = 0L,
    val hostEarningsPoints: Long = 0L,
    val agencyCommissionPoints: Long = 0L,
    val lastLiveAtMs: Long = 0L,
    val lastGiftStreamId: String = "",
    val lastGiftId: String = "",
    @ServerTimestamp val joinedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun monthLiveSecondsFor(targetMonthKey: String): Long =
        if (monthKey == targetMonthKey) monthLiveSeconds.coerceAtLeast(0L) else 0L

    fun monthGiftPointsFor(targetMonthKey: String): Long =
        if (monthKey == targetMonthKey) monthGiftPoints.coerceAtLeast(0L) else 0L

    companion object {
        const val STATUS_ACTIVE = "active"
        const val STATUS_REMOVED = "removed"
    }
}

@IgnoreExtraProperties
data class AgencyLedgerEntry(
    @DocumentId val id: String = "",
    val agencyId: String = "",
    val agencyName: String = "",
    val managerUserId: String = "",
    val type: String = TYPE_COMMISSION, // "commission" | "monthly_bonus" | "payout_debit"
    val monthKey: String = "",
    val hostUserId: String = "",
    val hostUsername: String = "",
    val senderId: String = "",
    val streamId: String = "",
    val giftId: String = "",
    val grossPoints: Long = 0L,
    val ratePercent: Long = 0L,
    val pointsAmount: Long = 0L,
    val amountUsd: Double = 0.0,
    val description: String = "",
    val status: String = "credited", // "credited" | "approved" | "pending" | "rejected"
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    companion object {
        const val TYPE_COMMISSION = "commission"
        const val TYPE_MONTHLY_BONUS = "monthly_bonus"
        const val TYPE_PAYOUT_DEBIT = "payout_debit"
    }
}

@IgnoreExtraProperties
data class AgencyPayoutRequest(
    @DocumentId val id: String = "",
    val agencyId: String = "",
    val agencyName: String = "",
    val managerUserId: String = "",
    val managerUsername: String = "",
    val pointsRequested: Long = 0L,
    val amountUsd: Double = 0.0,
    val method: String = METHOD_WALLET_TRANSFER, // "wallet_transfer" | "vodafone_cash" | "instapay" | "bank"
    val accountDetails: String = "",
    val status: String = STATUS_PENDING, // "pending" | "approved" | "rejected"
    val reviewedBy: String = "",
    val reviewNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        const val STATUS_PENDING = "pending"
        const val STATUS_APPROVED = "approved"
        const val STATUS_REJECTED = "rejected"
        const val METHOD_WALLET_TRANSFER = "wallet_transfer"
        const val METHOD_VODAFONE_CASH = "vodafone_cash"
        const val METHOD_INSTAPAY = "instapay"
        const val METHOD_BANK = "bank"
    }
}

@IgnoreExtraProperties
data class AgencyBonusClaim(
    @DocumentId val id: String = "",
    val agencyId: String = "",
    val monthKey: String = "",
    val activeHostsCount: Long = 0L,
    val totalLiveSeconds: Long = 0L,
    val totalGiftPoints: Long = 0L,
    val bonusPoints: Long = 0L,
    val bonusUsd: Double = 0.0,
    val awardedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class AgencyMonthlyBonusEvaluation(
    val monthKey: String,
    val activeHostsCount: Long,
    val requiredActiveHosts: Long,
    val monthLiveSeconds: Long,
    val requiredMonthlySeconds: Long,
    val monthGiftPoints: Long,
    val requiredMonthlyGiftPoints: Long,
    val bonusPercent: Long,
    val flatBonusPoints: Long,
    val calculatedBonusPoints: Long,
    val calculatedBonusUsd: Double,
    val isEligible: Boolean,
    val alreadyClaimed: Boolean
) {
    val hostsProgress: Float
        get() = if (requiredActiveHosts <= 0L) 1f
        else (activeHostsCount.toFloat() / requiredActiveHosts.toFloat()).coerceIn(0f, 1f)

    val hoursProgress: Float
        get() = if (requiredMonthlySeconds <= 0L) 1f
        else (monthLiveSeconds.toFloat() / requiredMonthlySeconds.toFloat()).coerceIn(0f, 1f)

    val giftPointsProgress: Float
        get() = if (requiredMonthlyGiftPoints <= 0L) 1f
        else (monthGiftPoints.toFloat() / requiredMonthlyGiftPoints.toFloat()).coerceIn(0f, 1f)
}

object AgencyCalculator {
    private const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    private fun round4(value: Double): Double =
        Math.round(value * 10000.0) / 10000.0

    fun currentMonthKey(nowMs: Long = System.currentTimeMillis()): String {
        val sdf = SimpleDateFormat("yyyy-MM", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("Africa/Cairo")
        }
        return sdf.format(Date(nowMs))
    }

    fun normalizeInviteCode(raw: String): String =
        raw.trim()
            .uppercase(Locale.US)
            .replace(Regex("[^A-Z0-9_-]"), "")
            .take(24)

    fun generateInviteCode(random: kotlin.random.Random = kotlin.random.Random.Default): String {
        val suffix = buildString(6) {
            repeat(6) {
                append(CODE_ALPHABET[random.nextInt(CODE_ALPHABET.length)])
            }
        }
        return "AG$suffix"
    }

    fun calculateCommissionPoints(grossGiftPoints: Long, commissionPercent: Long): Long {
        val safeGross = grossGiftPoints.coerceAtLeast(0L)
        val safePct = commissionPercent.coerceIn(0L, 50L)
        if (safeGross == 0L || safePct == 0L) return 0L
        return Math.round(safeGross * (safePct / 100.0)).coerceAtLeast(0L)
    }

    fun calculateUsd(points: Long, pointValueUsd: Double): Double {
        val safePts = points.coerceAtLeast(0L)
        val safePointUsd = pointValueUsd.coerceIn(0.0001, 1.0)
        return round4(safePts * safePointUsd)
    }

    fun evaluateMonthlyBonus(
        agency: Agency,
        members: List<AgencyMember>,
        settings: AdminSettings,
        monthKey: String = currentMonthKey()
    ): AgencyMonthlyBonusEvaluation {
        val activeMembers = members.filter { it.status == AgencyMember.STATUS_ACTIVE }
        val activeHostsWithStream = activeMembers.count {
            it.monthLiveSecondsFor(monthKey) > 0L || it.monthGiftPointsFor(monthKey) > 0L || it.liveSessionsCount > 0L
        }.toLong()
        val effectiveHostsCount = maxOf(activeHostsWithStream, agency.membersCount.coerceAtMost(activeMembers.size.toLong()))

        val membersLiveSeconds = activeMembers.sumOf { it.monthLiveSecondsFor(monthKey) }
        val totalMonthLiveSeconds = maxOf(membersLiveSeconds, agency.monthLiveSecondsFor(monthKey))

        val membersGiftPoints = activeMembers.sumOf { it.monthGiftPointsFor(monthKey) }
        val totalMonthGiftPoints = maxOf(membersGiftPoints, agency.monthGiftPointsFor(monthKey))

        val reqHosts = agency.effectiveMinActiveHosts(settings)
        val reqHours = agency.effectiveMinMonthlyHours(settings)
        val reqSeconds = reqHours * 3600L
        val reqGiftPoints = agency.effectiveMinMonthlyGiftPoints(settings)

        val bonusPct = agency.effectiveBonusPercent(settings)
        val flatPts = agency.effectiveFlatBonusPoints(settings)
        val pctBonusPts = Math.round(totalMonthGiftPoints * (bonusPct / 100.0)).coerceAtLeast(0L)
        val totalBonusPts = (pctBonusPts + flatPts).coerceAtLeast(0L)
        val bonusUsd = calculateUsd(totalBonusPts, settings.pointValueUsd)

        val alreadyClaimed = agency.lastBonusMonthKey == monthKey
        val eligible = settings.agencyBonusEnabled &&
            agency.isActive() &&
            !alreadyClaimed &&
            effectiveHostsCount >= reqHosts &&
            totalMonthLiveSeconds >= reqSeconds &&
            totalMonthGiftPoints >= reqGiftPoints &&
            totalBonusPts > 0L

        return AgencyMonthlyBonusEvaluation(
            monthKey = monthKey,
            activeHostsCount = effectiveHostsCount,
            requiredActiveHosts = reqHosts,
            monthLiveSeconds = totalMonthLiveSeconds,
            requiredMonthlySeconds = reqSeconds,
            monthGiftPoints = totalMonthGiftPoints,
            requiredMonthlyGiftPoints = reqGiftPoints,
            bonusPercent = bonusPct,
            flatBonusPoints = flatPts,
            calculatedBonusPoints = totalBonusPts,
            calculatedBonusUsd = bonusUsd,
            isEligible = eligible,
            alreadyClaimed = alreadyClaimed
        )
    }

    fun formatDurationHoursMinutes(totalSeconds: Long, isArabic: Boolean): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val hours = safe / 3600L
        val minutes = (safe % 3600L) / 60L
        val secs = safe % 60L
        return if (isArabic) {
            when {
                hours > 0L -> "${hours}س ${minutes}د"
                minutes > 0L -> "${minutes}د ${secs}ث"
                else -> "${secs}ث"
            }
        } else {
            when {
                hours > 0L -> "${hours}h ${minutes}m"
                minutes > 0L -> "${minutes}m ${secs}s"
                else -> "${secs}s"
            }
        }
    }
}
