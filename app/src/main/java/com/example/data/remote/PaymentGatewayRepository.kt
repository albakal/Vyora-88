package com.example.data.remote

import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class GatewayCheckoutSession(
    val orderId: String,
    val provider: String,
    val gatewayOrderId: String,
    val checkoutUrl: String
)

data class GatewayOrderStatus(
    val orderId: String,
    val status: String,
    val webhookVerified: Boolean,
    val provider: String,
    val gatewayTransactionId: String,
    val pointsRequested: Long
)

data class GatewayConfigStatus(
    val provider: String = "paymob",
    val merchantId: String = "",
    val publicKey: String = "",
    val cardIntegrationId: String = "",
    val walletIntegrationId: String = "",
    val mode: String = "live",
    val hasApiKey: Boolean = false,
    val hasSecretKey: Boolean = false,
    val hasHmacSecret: Boolean = false,
    val hasServiceAccount: Boolean = false,
    val readyForAutoWebhooks: Boolean = false
)

data class WhatsappAdminSaveResult(
    val configured: Boolean,
    val mode: String
)

class PaymentGatewayRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private suspend fun getFirebaseIdToken(forceRefresh: Boolean = false): String {
        val user = auth.currentUser ?: throw IllegalStateException("يجب تسجيل الدخول أولاً")
        return user.getIdToken(forceRefresh).await().token
            ?: throw IllegalStateException("تعذر الحصول على رمز التحقق")
    }

    private fun normalizeWorkerBaseUrl(workerBaseUrl: String): String {
        val clean = workerBaseUrl.trim().trimEnd('/')
        require(clean.startsWith("https://")) {
            "يرجى ضبط رابط خادم الدفع والـ Webhook (https://...) من لوحة التحكم"
        }
        return clean
    }

    suspend fun createCheckout(
        workerBaseUrl: String,
        provider: String,
        channel: String,
        amountEgp: Double,
        amountUsd: Double,
        pointsRequested: Long,
        username: String
    ): Result<GatewayCheckoutSession> = withContext(Dispatchers.IO) {
        runCatching {
            val base = normalizeWorkerBaseUrl(workerBaseUrl)
            val idToken = getFirebaseIdToken(false)
            val payload = JSONObject().apply {
                put("provider", provider.trim().lowercase())
                put("channel", channel.trim().lowercase())
                put("amountEgp", amountEgp)
                put("amountUsd", amountUsd)
                put("pointsRequested", pointsRequested)
                put("username", username.take(60))
            }.toString()

            val request = Request.Builder()
                .url("$base/v1/payments/create-checkout")
                .addHeader("Authorization", "Bearer $idToken")
                .addHeader("Content-Type", "application/json")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            httpClient.newCall(request).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val json = runCatching { JSONObject(raw) }.getOrNull() ?: JSONObject()
                if (!resp.isSuccessful || !json.optBoolean("ok", false)) {
                    throw IllegalStateException(json.optString("error").ifBlank { "فشل إنشاء جلسة الدفع (${resp.code})" })
                }
                GatewayCheckoutSession(
                    orderId = json.getString("orderId"),
                    provider = json.optString("provider", provider),
                    gatewayOrderId = json.optString("gatewayOrderId", ""),
                    checkoutUrl = json.getString("checkoutUrl")
                )
            }
        }
    }

    suspend fun getOrderStatus(
        workerBaseUrl: String,
        orderId: String
    ): Result<GatewayOrderStatus> = withContext(Dispatchers.IO) {
        runCatching {
            val base = normalizeWorkerBaseUrl(workerBaseUrl)
            val cleanId = orderId.trim()
            require(cleanId.isNotEmpty()) { "رقم الطلب غير صالح" }
            val idToken = getFirebaseIdToken(false)
            val request = Request.Builder()
                .url("$base/v1/payments/order-status?orderId=${java.net.URLEncoder.encode(cleanId, "UTF-8")}")
                .addHeader("Authorization", "Bearer $idToken")
                .get()
                .build()

            httpClient.newCall(request).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val json = runCatching { JSONObject(raw) }.getOrNull() ?: JSONObject()
                if (!resp.isSuccessful || !json.optBoolean("ok", false)) {
                    throw IllegalStateException(json.optString("error").ifBlank { "تعذر فحص حالة الدفع (${resp.code})" })
                }
                GatewayOrderStatus(
                    orderId = json.optString("orderId", cleanId),
                    status = json.optString("status", "pending"),
                    webhookVerified = json.optBoolean("webhookVerified", false),
                    provider = json.optString("provider", ""),
                    gatewayTransactionId = json.optString("gatewayTransactionId", ""),
                    pointsRequested = json.optLong("pointsRequested", 0L)
                )
            }
        }
    }

    suspend fun adminGetPaymentConfig(workerBaseUrl: String): Result<GatewayConfigStatus> = withContext(Dispatchers.IO) {
        runCatching {
            val base = normalizeWorkerBaseUrl(workerBaseUrl)
            val idToken = getFirebaseIdToken(true)
            val request = Request.Builder()
                .url("$base/v1/admin/payment-config")
                .addHeader("Authorization", "Bearer $idToken")
                .get()
                .build()

            httpClient.newCall(request).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val json = runCatching { JSONObject(raw) }.getOrNull() ?: JSONObject()
                if (!resp.isSuccessful || !json.optBoolean("ok", false)) {
                    throw IllegalStateException(json.optString("error").ifBlank { "تعذر جلب حالة بوابة الدفع (${resp.code})" })
                }
                parseConfigStatus(json.optJSONObject("config") ?: JSONObject())
            }
        }
    }

    suspend fun adminSavePaymentConfig(
        workerBaseUrl: String,
        provider: String,
        merchantId: String,
        publicKey: String,
        cardIntegrationId: String,
        walletIntegrationId: String,
        apiKey: String,
        secretKey: String,
        hmacSecret: String,
        serviceAccountJson: String,
        mode: String = "live"
    ): Result<GatewayConfigStatus> = withContext(Dispatchers.IO) {
        runCatching {
            val base = normalizeWorkerBaseUrl(workerBaseUrl)
            val idToken = getFirebaseIdToken(true)
            val payload = JSONObject().apply {
                put("provider", provider.trim().lowercase())
                put("merchantId", merchantId.trim())
                put("publicKey", publicKey.trim())
                put("cardIntegrationId", cardIntegrationId.trim())
                put("walletIntegrationId", walletIntegrationId.trim())
                put("mode", mode.trim().lowercase().ifBlank { "live" })
                if (apiKey.isNotBlank()) put("apiKey", apiKey.trim())
                if (secretKey.isNotBlank()) put("secretKey", secretKey.trim())
                if (hmacSecret.isNotBlank()) put("hmacSecret", hmacSecret.trim())
                if (serviceAccountJson.isNotBlank()) put("serviceAccountJson", serviceAccountJson.trim())
            }.toString()

            val request = Request.Builder()
                .url("$base/v1/admin/payment-config")
                .addHeader("Authorization", "Bearer $idToken")
                .addHeader("Content-Type", "application/json")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            httpClient.newCall(request).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val json = runCatching { JSONObject(raw) }.getOrNull() ?: JSONObject()
                if (!resp.isSuccessful || !json.optBoolean("ok", false)) {
                    throw IllegalStateException(json.optString("error").ifBlank { "تعذر حفظ مفاتيح البوابة (${resp.code})" })
                }
                parseConfigStatus(json.optJSONObject("config") ?: JSONObject())
            }
        }
    }

    suspend fun adminSaveSupportWhatsapp(
        workerBaseUrl: String,
        rawTarget: String
    ): Result<WhatsappAdminSaveResult> = withContext(Dispatchers.IO) {
        runCatching {
            val base = normalizeWorkerBaseUrl(workerBaseUrl)
            val idToken = getFirebaseIdToken(true)
            val payload = JSONObject().apply {
                put("whatsappTarget", rawTarget.trim())
            }.toString()

            val request = Request.Builder()
                .url("$base/v1/admin/support-whatsapp")
                .addHeader("Authorization", "Bearer $idToken")
                .addHeader("Content-Type", "application/json")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            httpClient.newCall(request).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val json = runCatching { JSONObject(raw) }.getOrNull() ?: JSONObject()
                if (!resp.isSuccessful || !json.optBoolean("ok", false)) {
                    throw IllegalStateException(json.optString("error").ifBlank { "تعذر حفظ تحويل واتساب في الخادم (${resp.code})" })
                }
                WhatsappAdminSaveResult(
                    configured = json.optBoolean("configured", false),
                    mode = json.optString("mode", "")
                )
            }
        }
    }

    private fun parseConfigStatus(cfg: JSONObject): GatewayConfigStatus = GatewayConfigStatus(
        provider = cfg.optString("provider", "paymob"),
        merchantId = cfg.optString("merchantId", ""),
        publicKey = cfg.optString("publicKey", ""),
        cardIntegrationId = cfg.optString("cardIntegrationId", ""),
        walletIntegrationId = cfg.optString("walletIntegrationId", ""),
        mode = cfg.optString("mode", "live"),
        hasApiKey = cfg.optBoolean("hasApiKey", false),
        hasSecretKey = cfg.optBoolean("hasSecretKey", false),
        hasHmacSecret = cfg.optBoolean("hasHmacSecret", false),
        hasServiceAccount = cfg.optBoolean("hasServiceAccount", false),
        readyForAutoWebhooks = cfg.optBoolean("readyForAutoWebhooks", false)
    )

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
