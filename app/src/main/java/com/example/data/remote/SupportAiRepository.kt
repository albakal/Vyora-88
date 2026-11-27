package com.example.data.remote

import android.content.Context
import android.net.Uri
import android.util.Base64
import android.util.Log
import com.example.R
import com.example.data.model.AdminSettings
import com.example.data.model.SupportFaqEntry
import com.example.data.model.SupportMessage
import com.example.data.model.SupportTicket
import com.example.data.model.UserProfile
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

data class SupportActionOutcome(
    val ticketId: String,
    val aiReplyGenerated: Boolean = false,
    val matchedFaqId: String = "",
    val whatsappHandoffSuggested: Boolean = false,
    val aiError: String? = null
)

data class LibraryMatchResult(
    val matchedFaq: SupportFaqEntry? = null,
    val score: Double = 0.0,
    val whatsappHandoffSuggested: Boolean = false
)

object SupportLibraryDefaults {
    val items: List<SupportFaqEntry> = listOf(
        SupportFaqEntry(
            id = "faq_wallet_topup",
            category = "wallet",
            questionAr = "كيف أشحن رصيد المحفظة والنقاط؟",
            questionEn = "How do I top up my wallet points?",
            answerAr = "افتح قائمة الإعدادات (الترس) ← المحفظة والنقاط، ثم اختر الدفع الفوري عبر بوابة الدفع المعتمدة (بطاقة أو محفظة إلكترونية) ليتم التحقق التلقائي وإضافة النقاط فورياً عبر Webhook، أو حوّل عبر فودافون كاش / InstaPay مع كتابة مرجع التحويل.",
            answerEn = "Open Settings (gear icon) → Wallet & Points, then choose Instant Payment Gateway (Card or Mobile Wallet) for automatic Webhook verification and instant crediting, or transfer via Vodafone Cash / InstaPay with your reference.",
            keywords = listOf(
                "شحن", "اشحن", "رصيد", "محفظة", "المحفظة", "نقاط", "دفع", "بوابة", "فودافون", "انستاباي", "فيزا", "بطاقة", "ويب هوك",
                "topup", "top up", "wallet", "recharge", "points", "paymob", "stripe", "kashier", "vodafone", "instapay", "webhook"
            ),
            isActive = true,
            sortOrder = 1
        ),
        SupportFaqEntry(
            id = "faq_withdrawals",
            category = "wallet",
            questionAr = "ما هو الحد الأدنى للسحب ومتى تصل الأرباح؟",
            questionEn = "What is the minimum withdrawal and payout time?",
            answerAr = "يمكنك طلب السحب من صفحة المحفظة فور وصولك للحد الأدنى المحدد من الإدارة، عبر فودافون كاش أو InstaPay أو التحويل المتاح. تتم مراجعة طلبات السحب من الفريق المالي وإشعارك فور التنفيذ.",
            answerEn = "You can request a withdrawal from your Wallet once you meet the minimum threshold set by Admin. Finance moderators review and process requests via your selected method.",
            keywords = listOf(
                "سحب", "اسحب", "ارباح", "أرباح", "فلوس", "حوالة", "استلام", "حد ادنى", "رصيدي",
                "withdraw", "withdrawal", "payout", "cashout", "earnings", "minimum"
            ),
            isActive = true,
            sortOrder = 2
        ),
        SupportFaqEntry(
            id = "faq_live_multihost_gifts",
            category = "live",
            questionAr = "كيف أبدأ بثاً مباشراً مع استضافة 2 إلى 4 متحدثين واستلام الهدايا؟",
            questionEn = "How do multi-host live rooms (2-4 speakers) and gifts work?",
            answerAr = "اضغط على (+) ← بدء بث مباشر. يمكن للمشاهدين طلب الانضمام للمنصة وتنقسم الشاشة تلقائياً بين 2 إلى 4 مشاركين بعد موافقة المضيف. كما تُضاف نسبة المذيع من الهدايا مباشرة للمحفظة أثناء البث.",
            answerEn = "Tap (+) → Go LIVE. Viewers can request to join on stage and the screen automatically splits between 2 to 4 speakers upon host approval. Gift shares credit your wallet directly.",
            keywords = listOf(
                "بث", "مباشر", "لايف", "مضيف", "متحدثين", "شاشة", "هدية", "هدايا", "انضمام",
                "live", "stream", "cohost", "multi", "speakers", "gift", "gifts", "host"
            ),
            isActive = true,
            sortOrder = 3
        ),
        SupportFaqEntry(
            id = "faq_agencies",
            category = "agency",
            questionAr = "كيف أنضم إلى وكالة أو أتابع مستحقات وكالتي؟",
            questionEn = "How do I join an agency or track agency commissions?",
            answerAr = "من الإعدادات (الترس) ← نظام الوكالات والمذيعين، أدخل كود الدعوة المرسل من مدير الوكالة لإرسال طلب انضمام؛ ويتم تفعيل الربط بعد موافقة الإدارة. كما يظهر لمدير الوكالة كود الدعوة والساعات والعمولات والمكافآت الشهرية وسجل الصرف.",
            answerEn = "Open Settings → Agencies & Hosts and enter the agency invite code to send a join request (activated upon Admin approval). Agency managers can track broadcasters, live hours, commissions, monthly bonuses, and payout history.",
            keywords = listOf(
                "وكالة", "وكالات", "كود", "مذيع", "مذيعين", "عمولة", "مكافأة", "مكافآت", "مستحقات",
                "agency", "agencies", "invite", "commission", "bonus", "broadcaster"
            ),
            isActive = true,
            sortOrder = 4
        ),
        SupportFaqEntry(
            id = "faq_account_verify_badge",
            category = "account",
            questionAr = "كيف أوثق حسابي بالشارة الزرقاء؟",
            questionEn = "How do I verify my account with the Blue Badge?",
            answerAr = "افتح الإعدادات (الترس) ← الحساب ← توثيق الحساب. سينقلك التطبيق إلى المحفظة لسداد رسوم التوثيق المحددة من لوحة التحكم وتفعيل الشارة الزرقاء مباشرة.",
            answerEn = "Go to Settings → Account → Verify Account. You will be guided to Wallet to pay the admin-configured verification fee and unlock your Blue Badge immediately.",
            keywords = listOf(
                "توثيق", "شارة", "زرقاء", "علامة", "موثق", "رسوم",
                "verify", "verified", "badge", "blue"
            ),
            isActive = true,
            sortOrder = 5
        ),
        SupportFaqEntry(
            id = "faq_account_deactivate_delete",
            category = "account",
            questionAr = "كيف أعطل حسابي مؤقتاً أو أحذفه؟",
            questionEn = "How can I deactivate or delete my account?",
            answerAr = "من الإعدادات (الترس) ← الحساب: يمكنك اختيار (تعطيل الحساب) لإخفاء بياناتك وفيديوهاتك مؤقتاً لحين تسجيل الدخول مجدداً، أو (حذف الحساب) بعد كتابة السبب ليُعلّق الحساب 7 أيام قبل الحذف النهائي.",
            answerEn = "Open Settings → Account: choose Deactivate Account to hide your profile and videos until you sign in again, or Delete Account (after entering a reason) for a 7-day grace suspension before permanent deletion.",
            keywords = listOf(
                "تعطيل", "حذف", "اغلاق", "إغلاق", "تعليق", "7 ايام", "حسابي", "استرجاع",
                "deactivate", "delete", "suspend", "account", "disable"
            ),
            isActive = true,
            sortOrder = 6
        ),
        SupportFaqEntry(
            id = "faq_drafts_slideshow_upload",
            category = "studio",
            questionAr = "كيف أنشئ فيديو من الصور أو أحفظه في الدرافت (المسودات)؟",
            questionEn = "How do I create a video from photos or save drafts?",
            answerAr = "من تبويب الإضافة (+) يمكنك تصوير فيديو بفلاتر الوجه أو اختيار (صور إلى فيديو) لدمج صورك مع مؤثرات الانتقال والصوت، كما يمكنك الضغط على (حفظ في الدرافت) لتعديل الفيديو أو نشره في وقت لاحق.",
            answerEn = "Tap (+) to record with live face filters or choose Photos to Video to combine images with transitions and music. Tap Save to Drafts anytime to edit or publish later.",
            keywords = listOf(
                "درافت", "مسودة", "مسودات", "صور", "فيديو", "انتقال", "فلتر", "فلاتر", "رفع", "موسيقى",
                "draft", "drafts", "slideshow", "photos", "filter", "ar", "upload"
            ),
            isActive = true,
            sortOrder = 7
        ),
        SupportFaqEntry(
            id = "faq_watch_wheel_earn",
            category = "earn",
            questionAr = "كيف تعمل عجلة المشاهدة وبرنامج اربح معنا؟",
            questionEn = "How do Watch Wheel and Earn With Us work?",
            answerAr = "أثناء مشاهدة الفيديوهات في الرئيسية تكتمل عجلة الربح تلقائياً وتُضيف نقاطاً لمحفظتك. كما يمكنك دعوة الأصدقاء عبر رابطك في برنامج (اربح معنا) لمتابعة تقدمهم وكسب المكافآت.",
            answerEn = "While watching feed videos, the Watch Wheel fills automatically and adds points to your wallet. You can also invite friends using your Earn With Us referral link.",
            keywords = listOf(
                "عجلة", "مشاهدة", "اربح", "دعوة", "احالة", "إحالة", "اصدقاء", "أصدقاء",
                "wheel", "watch", "earn", "referral", "invite"
            ),
            isActive = true,
            sortOrder = 8
        )
    )
}

object SupportLibraryMatcher {
    private val diacriticsRegex = Regex("[\\u064B-\\u065F\\u0670]")
    private val nonWordRegex = Regex("[^\\p{L}\\p{Nd}\\s]+")
    private val whitespaceRegex = Regex("\\s+")

    private val stopWords = setOf(
        "في", "من", "على", "الى", "إلى", "عن", "مع", "هل", "ما", "كيف", "لماذا", "متى", "أين", "اين",
        "ان", "أن", "او", "أو", "هذا", "هذه", "ذلك", "هو", "هي", "انا", "أنا", "نحن", "تم", "كان", "بعد", "قبل",
        "the", "and", "for", "with", "how", "what", "when", "why", "can", "you", "your", "are", "is", "to", "in", "of", "my", "do", "i"
    )

    fun normalizeText(raw: String): String {
        val lower = raw.lowercase(Locale.ROOT)
        val noDiacritics = diacriticsRegex.replace(lower, "")
        val arabicNormalized = noDiacritics
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ى', 'ي')
            .replace('ة', 'ه')
            .replace('ؤ', 'و')
            .replace('ئ', 'ي')
            .replace('ـ', ' ')
        val cleaned = nonWordRegex.replace(arabicNormalized, " ")
        return whitespaceRegex.replace(cleaned, " ").trim()
    }

    fun tokenize(raw: String): Set<String> {
        val norm = normalizeText(raw)
        if (norm.isBlank()) return emptySet()
        return norm.split(' ')
            .map { it.trim() }
            .filter { it.length >= 2 && it !in stopWords }
            .toSet()
    }

    fun matchInquiry(
        query: String,
        faqs: List<SupportFaqEntry>,
        minConfidenceScore: Double = 0.28
    ): LibraryMatchResult {
        val activeFaqs = faqs.filter { it.isActive }
        val cleanQuery = normalizeText(query)
        val queryTokens = tokenize(query)
        if (cleanQuery.isBlank() || queryTokens.isEmpty() || activeFaqs.isEmpty()) {
            return LibraryMatchResult(matchedFaq = null, score = 0.0, whatsappHandoffSuggested = true)
        }

        var bestFaq: SupportFaqEntry? = null
        var bestScore = 0.0

        for (faq in activeFaqs) {
            val score = scoreFaq(cleanQuery, queryTokens, faq)
            if (score > bestScore) {
                bestScore = score
                bestFaq = faq
            }
        }

        return if (bestFaq != null && bestScore >= minConfidenceScore) {
            LibraryMatchResult(
                matchedFaq = bestFaq,
                score = bestScore,
                whatsappHandoffSuggested = false
            )
        } else {
            LibraryMatchResult(
                matchedFaq = null,
                score = bestScore,
                whatsappHandoffSuggested = true
            )
        }
    }

    private fun scoreFaq(
        normalizedQuery: String,
        queryTokens: Set<String>,
        faq: SupportFaqEntry
    ): Double {
        val normalizedQAr = normalizeText(faq.questionAr)
        val normalizedQEn = normalizeText(faq.questionEn)
        if (normalizedQAr.isNotBlank() && (normalizedQAr == normalizedQuery || normalizedQuery.contains(normalizedQAr))) {
            return 1.0
        }
        if (normalizedQEn.isNotBlank() && (normalizedQEn == normalizedQuery || normalizedQuery.contains(normalizedQEn))) {
            return 1.0
        }

        val normalizedKeywords = faq.keywords.map { normalizeText(it) }.filter { it.isNotBlank() }
        var keywordHits = 0
        for (kw in normalizedKeywords) {
            if (normalizedQuery.contains(kw) || kw in queryTokens) {
                keywordHits++
            } else {
                val kwTokens = tokenize(kw)
                if (kwTokens.isNotEmpty() && kwTokens.all { it in queryTokens }) {
                    keywordHits++
                }
            }
        }

        val questionTokens = tokenize("${faq.questionAr} ${faq.questionEn}")
        val answerTokens = tokenize("${faq.answerAr} ${faq.answerEn}")

        val qOverlap = queryTokens.count { qt ->
            qt in questionTokens || questionTokens.any { it.length >= 4 && qt.length >= 4 && (it.contains(qt) || qt.contains(it)) }
        }
        val aOverlap = queryTokens.count { qt -> qt in answerTokens }

        val keywordScore = if (keywordHits > 0) {
            (0.38 + (keywordHits - 1) * 0.16).coerceAtMost(0.85)
        } else 0.0

        val qRatio = if (queryTokens.isNotEmpty()) qOverlap.toDouble() / queryTokens.size.toDouble() else 0.0
        val aRatio = if (queryTokens.isNotEmpty()) aOverlap.toDouble() / queryTokens.size.toDouble() else 0.0
        val lexicalScore = (qRatio * 0.65) + (aRatio * 0.25)

        return (keywordScore + lexicalScore * 0.55).coerceAtMost(0.98)
    }

    fun formatReply(
        faq: SupportFaqEntry,
        isArabic: Boolean,
        welcomeNote: String = ""
    ): String {
        val question = if (isArabic) faq.questionAr.ifBlank { faq.questionEn } else faq.questionEn.ifBlank { faq.questionAr }
        val answer = if (isArabic) faq.answerAr.ifBlank { faq.answerEn } else faq.answerEn.ifBlank { faq.answerAr }
        return buildString {
            if (welcomeNote.isNotBlank()) {
                append(welcomeNote.trim()).append("\n\n")
            }
            if (question.isNotBlank()) {
                append("📌 ").append(question.trim()).append("\n")
            }
            append(answer.trim())
        }.take(1950)
    }
}

object WhatsappPrivacyHelper {
    private const val TOKEN_PREFIX = "vw1:"
    private const val MASK_KEY = 0x5A

    data class ParsedWhatsappTarget(
        val type: String, // "phone" | "message_link"
        val normalizedValue: String
    )

    fun parseAdminTarget(rawInput: String): ParsedWhatsappTarget? {
        val trimmed = rawInput.trim().take(300)
        if (trimmed.isBlank()) return null
        if (trimmed.startsWith("https://wa.me/message/", ignoreCase = true)) {
            return ParsedWhatsappTarget("message_link", trimmed)
        }
        val digits = trimmed.filter { it.isDigit() }
        if (digits.length in 8..16) {
            return ParsedWhatsappTarget("phone", digits)
        }
        return null
    }

    fun maskTargetLabel(rawInput: String): String {
        val parsed = parseAdminTarget(rawInput) ?: return ""
        return if (parsed.type == "message_link") {
            "WhatsApp Official Channel ✓"
        } else {
            val tail = parsed.normalizedValue.takeLast(2)
            "WhatsApp Support (••••$tail) ✓"
        }
    }

    fun obfuscateToken(rawInput: String): String {
        val parsed = parseAdminTarget(rawInput) ?: return ""
        val plain = "${parsed.type}|${parsed.normalizedValue}".toByteArray(Charsets.UTF_8)
        val xored = ByteArray(plain.size) { idx ->
            (plain[idx].toInt() xor ((MASK_KEY + idx * 13) and 0xFF)).toByte()
        }
        return TOKEN_PREFIX + Base64.encodeToString(xored, Base64.NO_WRAP or Base64.URL_SAFE)
    }

    fun decodeObfuscatedTarget(token: String): ParsedWhatsappTarget? {
        val trimmed = token.trim()
        if (!trimmed.startsWith(TOKEN_PREFIX)) return null
        return runCatching {
            val encoded = trimmed.removePrefix(TOKEN_PREFIX)
            val xored = Base64.decode(encoded, Base64.NO_WRAP or Base64.URL_SAFE)
            val plain = ByteArray(xored.size) { idx ->
                (xored[idx].toInt() xor ((MASK_KEY + idx * 13) and 0xFF)).toByte()
            }
            val text = String(plain, Charsets.UTF_8)
            val parts = text.split('|', limit = 2)
            if (parts.size != 2) return null
            ParsedWhatsappTarget(parts[0], parts[1])
        }.getOrNull()
    }

    fun isWhatsappHandoffConfigured(settings: AdminSettings): Boolean {
        if (!settings.whatsappHandoffEnabled) return false
        if (settings.whatsappWorkerConfigured && settings.resolvedPaymentWorkerBaseUrl().isNotBlank()) return true
        return settings.whatsappProtectedRouteToken.isNotBlank()
    }

    /**
     * Resolves a privacy-preserving WhatsApp handoff URL ONLY at click time.
     * Prefer the Cloudflare Worker proxy redirect (`.../v1/support/whatsapp`) so the admin's
     * raw number is never even embedded in Firestore public settings.
     */
    fun buildProtectedHandoffUrl(
        settings: AdminSettings,
        ticketId: String,
        username: String,
        topic: String
    ): String? {
        if (!settings.whatsappHandoffEnabled) return null
        val workerBase = settings.resolvedPaymentWorkerBaseUrl()
        if (settings.whatsappWorkerConfigured && workerBase.isNotBlank()) {
            return Uri.parse("$workerBase/v1/support/whatsapp")
                .buildUpon()
                .appendQueryParameter("ticketId", ticketId.take(64))
                .appendQueryParameter("user", username.take(50))
                .appendQueryParameter("topic", topic.take(240))
                .build()
                .toString()
        }

        val parsed = decodeObfuscatedTarget(settings.whatsappProtectedRouteToken) ?: return null
        if (parsed.type == "message_link") {
            return parsed.normalizedValue
        }
        val text = buildString {
            append("مرحباً دعم VYORA، أحتاج مساعدة بخصوص استفسار خارج المكتبة:")
            if (username.isNotBlank()) append("\nالحساب: @").append(username.take(50))
            if (ticketId.isNotBlank()) append("\nرقم التذكرة: #").append(ticketId.take(64))
            if (topic.isNotBlank()) append("\nالموضوع: ").append(topic.take(240))
        }
        return "https://wa.me/${parsed.normalizedValue}?text=${Uri.encode(text)}"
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

    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User must be signed in.")

    private fun isArabicUi(): Boolean =
        appContext?.resources?.configuration?.locales?.get(0)?.language == "ar"

    fun observeActiveFaqs(): Flow<List<SupportFaqEntry>> =
        db.collection("support_faq")
            .whereEqualTo("isActive", true)
            .snapshots()
            .map { snap ->
                val list = snap.documents.mapNotNull { doc ->
                    doc.toObject(SupportFaqEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedWith(compareBy<SupportFaqEntry> { it.sortOrder }.thenBy { it.questionAr })
                if (list.isEmpty()) SupportLibraryDefaults.items else list
            }
            .catch { err ->
                if (err is CancellationException) throw err
                emit(SupportLibraryDefaults.items)
            }

    fun observeAllFaqsAdmin(): Flow<List<SupportFaqEntry>> =
        db.collection("support_faq")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(SupportFaqEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedWith(compareBy<SupportFaqEntry> { it.sortOrder }.thenBy { it.questionAr })
            }
            .catch { err ->
                if (err is CancellationException) throw err
                emit(emptyList())
            }

    suspend fun loadMergedFaqsForMatching(): List<SupportFaqEntry> {
        val cloud = runCatching {
            db.collection("support_faq")
                .whereEqualTo("isActive", true)
                .get()
                .await()
                .documents
                .mapNotNull { it.toObject(SupportFaqEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        }.getOrDefault(emptyList())
        return if (cloud.isNotEmpty()) cloud else SupportLibraryDefaults.items
    }

    suspend fun upsertFaq(
        faqId: String,
        category: String,
        questionAr: String,
        questionEn: String,
        answerAr: String,
        answerEn: String,
        keywords: List<String>,
        isActive: Boolean,
        sortOrder: Long
    ): Result<String> = runCatching {
        val uid = requireUid()
        val id = faqId.trim().ifBlank { "faq_" + UUID.randomUUID().toString().replace("-", "").take(14) }
        val cleanQAr = questionAr.trim().take(300)
        val cleanAAr = answerAr.trim().take(2000)
        require(cleanQAr.length >= 2 && cleanAAr.length >= 2) {
            "Question and answer are required"
        }
        val cleanKeywords = keywords
            .map { it.trim().take(40) }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(30)

        val ref = db.collection("support_faq").document(id)
        val existingSnap = runCatching { ref.get().await() }.getOrNull()
        val payload = hashMapOf<String, Any>(
            "category" to category.trim().ifBlank { "general" }.take(40),
            "questionAr" to cleanQAr,
            "questionEn" to questionEn.trim().take(300),
            "answerAr" to cleanAAr,
            "answerEn" to answerEn.trim().take(2000),
            "keywords" to cleanKeywords,
            "isActive" to isActive,
            "sortOrder" to sortOrder.coerceIn(0L, 10_000L),
            "hitCount" to (existingSnap?.getLong("hitCount") ?: 0L),
            "updatedBy" to uid,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (existingSnap == null || !existingSnap.exists()) {
            payload["createdAt"] = FieldValue.serverTimestamp()
        }
        ref.set(payload).await()
        id
    }

    suspend fun deleteFaq(faqId: String): Result<Unit> = runCatching {
        requireUid()
        db.collection("support_faq").document(faqId.trim()).delete().await()
        Unit
    }

    suspend fun seedDefaultFaqs(): Result<Int> = runCatching {
        val uid = requireUid()
        val batch = db.batch()
        for (item in SupportLibraryDefaults.items) {
            val ref = db.collection("support_faq").document(item.id)
            batch.set(
                ref,
                mapOf(
                    "category" to item.category,
                    "questionAr" to item.questionAr,
                    "questionEn" to item.questionEn,
                    "answerAr" to item.answerAr,
                    "answerEn" to item.answerEn,
                    "keywords" to item.keywords,
                    "isActive" to true,
                    "sortOrder" to item.sortOrder,
                    "hitCount" to 0L,
                    "updatedBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
        batch.commit().await()
        SupportLibraryDefaults.items.size
    }

    fun observePrivateWhatsappTarget(): Flow<String> =
        db.collection("admin_private_config")
            .document("support")
            .snapshots()
            .map { snap -> snap.getString("rawWhatsappTarget").orEmpty() }
            .catch { err ->
                if (err is CancellationException) throw err
                emit("")
            }

    suspend fun savePrivateWhatsappConfig(rawWhatsappTarget: String): Result<Pair<String, String>> = runCatching {
        val uid = requireUid()
        val trimmed = rawWhatsappTarget.trim()
        val privateRef = db.collection("admin_private_config").document("support")
        if (trimmed.isEmpty()) {
            runCatching { privateRef.delete().await() }
            return@runCatching "" to ""
        }
        val parsed = WhatsappPrivacyHelper.parseAdminTarget(trimmed)
            ?: throw IllegalArgumentException("أدخل رقم واتساب دولي صحيح (مثل 2010...) أو رابط wa.me/message/...")
        val masked = WhatsappPrivacyHelper.maskTargetLabel(trimmed)
        val obfuscated = WhatsappPrivacyHelper.obfuscateToken(trimmed)
        privateRef.set(
            mapOf(
                "rawWhatsappTarget" to parsed.normalizedValue,
                "maskedLabel" to masked,
                "updatedBy" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        masked to obfuscated
    }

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

    suspend fun testLibraryMatch(sampleQuestion: String = "كيف أشحن رصيد المحفظة؟"): Result<String> {
        return try {
            val cleanQuestion = sampleQuestion.trim().ifBlank { "كيف أشحن رصيد المحفظة؟" }
            val faqs = loadMergedFaqsForMatching()
            val match = SupportLibraryMatcher.matchInquiry(cleanQuestion, faqs)
            val isAr = isArabicUi() || cleanQuestion.any { it in '\u0600'..'\u06FF' }
            if (match.matchedFaq != null) {
                val formatted = SupportLibraryMatcher.formatReply(match.matchedFaq, isArabic = isAr)
                Result.success("✅ تطابق مع المكتبة (${(match.score * 100).toInt()}%):\n$formatted")
            } else {
                Result.success("↪️ استفسار خارج المكتبة (${(match.score * 100).toInt()}%) — سيتم تفعيل التحويل الذكي إلى واتساب الدعم بدون إظهار رقم المدير.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Library match test failed", e)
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
                        "whatsappHandoffSuggested" to false,
                        "matchedFaqId" to "",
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
                        "matchedFaqId" to "",
                        "whatsappHandoffSuggested" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            if (!aiAutoReplyEnabled) {
                return Result.success(SupportActionOutcome(ticketId = ticketId))
            }

            val outcome = matchAndSaveLibraryReply(
                ticketId = ticketId,
                uid = uid,
                subject = cleanSubject,
                latestUserText = cleanText,
                welcomeContext = welcomeContext
            )
            Result.success(outcome)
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
                        "matchedFaqId" to "",
                        "whatsappHandoffSuggested" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    ticketRef,
                    mapOf(
                        "status" to nextStatus,
                        "lastMessage" to cleanText,
                        "lastSenderRole" to "user",
                        "whatsappHandoffSuggested" to false,
                        "matchedFaqId" to existingTicket.matchedFaqId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            if (existingTicket.handledByHuman || !aiAutoReplyEnabled) {
                return Result.success(SupportActionOutcome(ticketId = ticketId))
            }

            val outcome = matchAndSaveLibraryReply(
                ticketId = ticketId,
                uid = uid,
                subject = existingTicket.subject,
                latestUserText = cleanText,
                welcomeContext = welcomeContext
            )
            Result.success(outcome)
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

            val outcome = matchAndSaveLibraryReply(
                ticketId = ticketId,
                uid = uid,
                subject = existingTicket.subject,
                latestUserText = latestUserMsg.text,
                welcomeContext = welcomeContext
            )
            Result.success(outcome)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun matchAndSaveLibraryReply(
        ticketId: String,
        uid: String,
        subject: String,
        latestUserText: String,
        welcomeContext: String
    ): SupportActionOutcome {
        return try {
            val ticketRef = db.collection("support_tickets").document(ticketId)
            val freshSnap = ticketRef.get().await()
            if (freshSnap.getBoolean("handledByHuman") == true) {
                return SupportActionOutcome(ticketId = ticketId, aiReplyGenerated = false)
            }

            val faqs = loadMergedFaqsForMatching()
            val combinedInput = "$subject $latestUserText"
            val match = SupportLibraryMatcher.matchInquiry(combinedInput, faqs)
            val isAr = isArabicUi() || combinedInput.any { it in '\u0600'..'\u06FF' }

            val replyText: String
            val nextStatus: String
            val matchedId: String
            val suggestWhatsapp: Boolean

            if (match.matchedFaq != null) {
                replyText = SupportLibraryMatcher.formatReply(
                    faq = match.matchedFaq,
                    isArabic = isAr,
                    welcomeNote = welcomeContext
                )
                nextStatus = "library_replied"
                matchedId = match.matchedFaq.id
                suggestWhatsapp = false
            } else {
                replyText = if (isAr) {
                    "لم نجد إجابة مطابقة تماماً لاستفسارك في مكتبة الردود المجتمعية. تم تصعيد استفسارك للمشرفين، ويمكنك أيضاً التحويل المباشر إلى واتساب الدعم الفني عبر الزر المخصص بالأسفل (مع حماية خصوصية البيانات)."
                } else {
                    "We could not find an exact match in our Community Replies Library. Your ticket is queued for a moderator, or you can tap the Smart WhatsApp Handoff button below to continue privately."
                }
                nextStatus = "whatsapp_handoff"
                matchedId = ""
                suggestWhatsapp = true
            }

            val libMsgId = "lib_" + UUID.randomUUID().toString().replace("-", "").take(20)
            val libMsgRef = ticketRef.collection("messages").document(libMsgId)
            db.runBatch { batch ->
                batch.set(
                    libMsgRef,
                    mapOf(
                        "ticketId" to ticketId,
                        "senderId" to uid,
                        "senderName" to if (isAr) "مكتبة الردود المجتمعية" else "VYORA Support Library",
                        "senderRole" to "library",
                        "text" to replyText,
                        "matchedFaqId" to matchedId,
                        "whatsappHandoffSuggested" to suggestWhatsapp,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    ticketRef,
                    mapOf(
                        "status" to nextStatus,
                        "lastMessage" to replyText,
                        "lastSenderRole" to "library",
                        "whatsappHandoffSuggested" to suggestWhatsapp,
                        "matchedFaqId" to matchedId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            SupportActionOutcome(
                ticketId = ticketId,
                aiReplyGenerated = true,
                matchedFaqId = matchedId,
                whatsappHandoffSuggested = suggestWhatsapp
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Community library reply failed", e)
            SupportActionOutcome(
                ticketId = ticketId,
                aiReplyGenerated = false,
                aiError = e.localizedMessage ?: "تعذر حفظ رد مكتبة الدعم"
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
                            "matchedFaqId" to "",
                            "whatsappHandoffSuggested" to false,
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
        private const val TAG = "SupportLibRepo"
    }
}
