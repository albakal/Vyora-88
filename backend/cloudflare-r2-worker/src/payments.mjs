import {
  commitAtomicWebhookTopUp,
  getFirestoreAccessToken,
  getFirestoreDoc,
  resolveDatabaseId,
  resolveServiceAccount,
  upsertFirestoreDoc,
} from "./firestoreRest.mjs";

const PAYMENT_SECRETS_KV_KEY = "config:payment_secrets";
const WHATSAPP_TARGET_KV_KEY = "config:support_whatsapp_target";
const SERVICE_ACCOUNT_KV_KEY = "config:firebase_service_account_json";

const PAYMOB_HMAC_FIELDS = [
  "amount_cents",
  "created_at",
  "currency",
  "error_occured",
  "has_parent_transaction",
  "id",
  "integration_id",
  "is_3d_secure",
  "is_auth",
  "is_capture",
  "is_refunded",
  "is_standalone_payment",
  "is_voided",
  "order.id",
  "owner",
  "pending",
  "source_data.pan",
  "source_data.sub_type",
  "source_data.type",
  "success",
];

function constantTimeEqualHex(a, b) {
  const s1 = String(a || "").trim().toLowerCase();
  const s2 = String(b || "").trim().toLowerCase();
  if (!s1 || s1.length !== s2.length) return false;
  let diff = 0;
  for (let i = 0; i < s1.length; i++) {
    diff |= s1.charCodeAt(i) ^ s2.charCodeAt(i);
  }
  return diff === 0;
}

async function hmacHex(algorithm, secret, message) {
  const key = await crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(String(secret)),
    { name: "HMAC", hash: algorithm },
    false,
    ["sign"]
  );
  const sig = new Uint8Array(
    await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(String(message)))
  );
  return Array.from(sig)
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

function getNestedValue(obj, dottedPath) {
  const parts = dottedPath.split(".");
  let cur = obj;
  for (const part of parts) {
    if (cur == null || typeof cur !== "object") return "";
    cur = cur[part];
  }
  if (cur === null || cur === undefined) return "";
  if (typeof cur === "boolean") return cur ? "true" : "false";
  return String(cur);
}

export async function verifyPaymobWebhookSignature(payloadObj, receivedHmac, hmacSecret) {
  if (!hmacSecret || !receivedHmac) return false;
  const txObj = payloadObj?.obj && typeof payloadObj.obj === "object" ? payloadObj.obj : payloadObj;
  if (!txObj || typeof txObj !== "object") return false;
  const concatenated = PAYMOB_HMAC_FIELDS.map((field) => getNestedValue(txObj, field)).join("");
  const computed = await hmacHex("SHA-512", hmacSecret, concatenated);
  return constantTimeEqualHex(computed, receivedHmac);
}

export async function verifyStripeWebhookSignature(rawBody, signatureHeader, webhookSecret, nowMs = Date.now()) {
  if (!webhookSecret || !signatureHeader) return false;
  const parts = String(signatureHeader)
    .split(",")
    .map((p) => p.trim());
  let timestamp = "";
  const v1Sigs = [];
  for (const p of parts) {
    if (p.startsWith("t=")) timestamp = p.slice(2);
    if (p.startsWith("v1=")) v1Sigs.push(p.slice(3));
  }
  if (!timestamp || v1Sigs.length === 0) return false;
  const tsNum = Number(timestamp);
  const nowSec = Math.floor(nowMs / 1000);
  if (!Number.isFinite(tsNum) || Math.abs(nowSec - tsNum) > 300) {
    return false;
  }
  const signedPayload = `${timestamp}.${rawBody}`;
  const computed = await hmacHex("SHA-256", webhookSecret, signedPayload);
  return v1Sigs.some((sig) => constantTimeEqualHex(computed, sig));
}

export async function verifyKashierWebhookSignature(payloadObj, receivedSig, secretKey) {
  if (!secretKey || !receivedSig || !payloadObj || typeof payloadObj !== "object") return false;
  const dataObj = payloadObj?.data && typeof payloadObj.data === "object" ? payloadObj.data : payloadObj;
  const sigKeys = Array.isArray(dataObj?.signatureKeys)
    ? dataObj.signatureKeys
    : Object.keys(dataObj)
        .filter((k) => k !== "signature" && k !== "mode" && k !== "signatureKeys")
        .sort();
  const queryString = sigKeys.map((k) => `${k}=${dataObj[k] ?? ""}`).join("&");
  const computed = await hmacHex("SHA-256", secretKey, queryString);
  return constantTimeEqualHex(computed, receivedSig);
}

export async function resolvePaymentConfig(env) {
  let kvCfg = {};
  if (env?.USAGE_KV && typeof env.USAGE_KV.get === "function") {
    try {
      kvCfg = (await env.USAGE_KV.get(PAYMENT_SECRETS_KV_KEY, { type: "json" })) || {};
    } catch {
      kvCfg = {};
    }
  }
  return {
    provider: String(kvCfg.provider || env?.PAYMENT_PROVIDER || "paymob").trim().toLowerCase(),
    merchantId: String(kvCfg.merchantId || env?.PAYMOB_MERCHANT_ID || env?.KASHIER_MERCHANT_ID || "").trim(),
    publicKey: String(kvCfg.publicKey || env?.PAYMOB_PUBLIC_KEY || "").trim(),
    apiKey: String(kvCfg.apiKey || env?.PAYMOB_API_KEY || env?.KASHIER_API_KEY || "").trim(),
    secretKey: String(kvCfg.secretKey || env?.PAYMOB_SECRET_KEY || env?.STRIPE_SECRET_KEY || env?.KASHIER_SECRET_KEY || "").trim(),
    hmacSecret: String(kvCfg.hmacSecret || env?.PAYMOB_HMAC_SECRET || env?.STRIPE_WEBHOOK_SECRET || env?.KASHIER_SECRET_KEY || "").trim(),
    cardIntegrationId: String(kvCfg.cardIntegrationId || env?.PAYMOB_CARD_INTEGRATION_ID || "").trim(),
    walletIntegrationId: String(kvCfg.walletIntegrationId || env?.PAYMOB_WALLET_INTEGRATION_ID || "").trim(),
    mode: String(kvCfg.mode || env?.PAYMENT_MODE || "live").trim().toLowerCase(),
  };
}

export function sanitizePaymentConfigStatus(cfg, hasServiceAccount) {
  return {
    provider: cfg.provider || "paymob",
    merchantId: cfg.merchantId || "",
    publicKey: cfg.publicKey || "",
    cardIntegrationId: cfg.cardIntegrationId || "",
    walletIntegrationId: cfg.walletIntegrationId || "",
    mode: cfg.mode || "live",
    hasApiKey: Boolean(cfg.apiKey),
    hasSecretKey: Boolean(cfg.secretKey),
    hasHmacSecret: Boolean(cfg.hmacSecret),
    hasServiceAccount: Boolean(hasServiceAccount),
    readyForAutoWebhooks: Boolean(
      hasServiceAccount &&
        cfg.hmacSecret &&
        ((cfg.provider === "paymob" && cfg.secretKey && cfg.publicKey) ||
          (cfg.provider === "stripe" && cfg.secretKey) ||
          (cfg.provider === "kashier" && cfg.merchantId && cfg.secretKey))
    ),
  };
}

function normalizeWhatsappTarget(rawInput) {
  const trimmed = String(rawInput || "").trim().slice(0, 300);
  if (!trimmed) return null;
  if (trimmed.startsWith("https://wa.me/message/")) {
    return { type: "message_link", value: trimmed };
  }
  const digitsOnly = trimmed.replace(/[^\d]/g, "");
  if (digitsOnly.length >= 8 && digitsOnly.length <= 16) {
    return { type: "phone", value: digitsOnly };
  }
  return null;
}

export async function resolveWhatsappTarget(env) {
  if (env?.USAGE_KV && typeof env.USAGE_KV.get === "function") {
    try {
      const fromKv = await env.USAGE_KV.get(WHATSAPP_TARGET_KV_KEY, { type: "json" });
      if (fromKv && fromKv.value) return fromKv;
    } catch {
      // fall through
    }
  }
  return normalizeWhatsappTarget(env?.WHATSAPP_SUPPORT_NUMBER);
}

export async function handleSupportWhatsappRedirect(url, env) {
  const target = await resolveWhatsappTarget(env);
  if (!target || !target.value) {
    return new Response(
      JSON.stringify({
        code: "WHATSAPP_NOT_CONFIGURED",
        error: "Support WhatsApp route is not configured yet.",
      }),
      {
        status: 404,
        headers: {
          "Content-Type": "application/json; charset=utf-8",
          "Cache-Control": "no-store",
        },
      }
    );
  }

  const ticketId = String(url.searchParams.get("ticketId") || "").trim().slice(0, 64);
  const topic = String(url.searchParams.get("topic") || "").trim().slice(0, 240);
  const username = String(url.searchParams.get("user") || "").trim().slice(0, 50);

  const msgLines = ["مرحباً دعم VYORA، أحتاج مساعدة بخصوص استفسار خارج المكتبة:"];
  if (username) msgLines.push(`الحساب: @${username}`);
  if (ticketId) msgLines.push(`رقم التذكرة: #${ticketId}`);
  if (topic) msgLines.push(`الموضوع: ${topic}`);
  const encodedText = encodeURIComponent(msgLines.join("\n"));

  const destinationUrl =
    target.type === "message_link"
      ? target.value
      : `https://wa.me/${target.value}?text=${encodedText}`;

  return new Response(null, {
    status: 302,
    headers: {
      Location: destinationUrl,
      "Cache-Control": "no-store",
      "Referrer-Policy": "no-referrer",
      "Access-Control-Allow-Origin": "*",
    },
  });
}

export async function handleAdminWhatsappSave(request, env, jsonResponse) {
  let body;
  try {
    body = await request.json();
  } catch {
    return jsonResponse(400, { code: "INVALID_JSON", error: "Invalid JSON body" });
  }
  const rawTarget = String(body?.whatsappTarget ?? body?.phone ?? "").trim();
  if (!rawTarget) {
    if (env?.USAGE_KV?.delete) {
      await env.USAGE_KV.delete(WHATSAPP_TARGET_KV_KEY);
    }
    return jsonResponse(200, { ok: true, configured: false });
  }
  const normalized = normalizeWhatsappTarget(rawTarget);
  if (!normalized) {
    return jsonResponse(400, {
      code: "INVALID_WHATSAPP_TARGET",
      error: "Enter an international WhatsApp number with country code (e.g. 2010...) or a https://wa.me/message/... link",
    });
  }
  if (!env?.USAGE_KV) {
    return jsonResponse(503, { code: "KV_REQUIRED", error: "USAGE_KV binding is required to persist private support routing." });
  }
  await env.USAGE_KV.put(WHATSAPP_TARGET_KV_KEY, JSON.stringify(normalized));
  return jsonResponse(200, {
    ok: true,
    configured: true,
    mode: normalized.type,
  });
}

export async function handleAdminPaymentConfigGet(env, jsonResponse) {
  const cfg = await resolvePaymentConfig(env);
  const sa = await resolveServiceAccount(env);
  return jsonResponse(200, {
    ok: true,
    config: sanitizePaymentConfigStatus(cfg, Boolean(sa)),
  });
}

export async function handleAdminPaymentConfigSave(request, env, jsonResponse) {
  if (!env?.USAGE_KV) {
    return jsonResponse(503, { code: "KV_REQUIRED", error: "USAGE_KV binding is required to store merchant secrets." });
  }
  let body;
  try {
    body = await request.json();
  } catch {
    return jsonResponse(400, { code: "INVALID_JSON", error: "Invalid JSON body" });
  }

  const existing = await resolvePaymentConfig(env);
  const provider = String(body?.provider || existing.provider || "paymob").trim().toLowerCase();
  if (!["paymob", "stripe", "kashier"].includes(provider)) {
    return jsonResponse(400, { code: "INVALID_PROVIDER", error: "Provider must be paymob, stripe, or kashier." });
  }

  const next = {
    provider,
    merchantId: body?.merchantId !== undefined ? String(body.merchantId).trim().slice(0, 120) : existing.merchantId,
    publicKey: body?.publicKey !== undefined ? String(body.publicKey).trim().slice(0, 300) : existing.publicKey,
    cardIntegrationId: body?.cardIntegrationId !== undefined ? String(body.cardIntegrationId).trim().slice(0, 64) : existing.cardIntegrationId,
    walletIntegrationId: body?.walletIntegrationId !== undefined ? String(body.walletIntegrationId).trim().slice(0, 64) : existing.walletIntegrationId,
    mode: body?.mode !== undefined ? String(body.mode).trim().toLowerCase() : (existing.mode || "live"),
    apiKey: body?.apiKey ? String(body.apiKey).trim().slice(0, 500) : existing.apiKey,
    secretKey: body?.secretKey ? String(body.secretKey).trim().slice(0, 500) : existing.secretKey,
    hmacSecret: body?.hmacSecret ? String(body.hmacSecret).trim().slice(0, 500) : existing.hmacSecret,
  };

  await env.USAGE_KV.put(PAYMENT_SECRETS_KV_KEY, JSON.stringify(next));

  if (body?.serviceAccountJson && String(body.serviceAccountJson).trim()) {
    const rawSa = String(body.serviceAccountJson).trim();
    try {
      const parsed = JSON.parse(rawSa);
      if (!parsed.client_email || !parsed.private_key) {
        return jsonResponse(400, { code: "INVALID_SERVICE_ACCOUNT", error: "Service account JSON missing client_email or private_key." });
      }
      await env.USAGE_KV.put(SERVICE_ACCOUNT_KV_KEY, rawSa);
    } catch {
      return jsonResponse(400, { code: "INVALID_SERVICE_ACCOUNT", error: "Invalid Firebase Service Account JSON format." });
    }
  }

  const sa = await resolveServiceAccount(env);
  return jsonResponse(200, {
    ok: true,
    config: sanitizePaymentConfigStatus(next, Boolean(sa)),
  });
}

async function createPaymobIntention({ cfg, orderId, amountEgp, channel, authUser, returnUrl, webhookUrl, fetcher }) {
  if (!cfg.secretKey || !cfg.publicKey) {
    throw new Error("Paymob Secret Key and Public Key are not configured.");
  }
  const integrationIds = [];
  const cardId = Number(cfg.cardIntegrationId);
  const walletId = Number(cfg.walletIntegrationId);
  if (channel === "wallet" && Number.isFinite(walletId) && walletId > 0) {
    integrationIds.push(walletId);
  } else if (Number.isFinite(cardId) && cardId > 0) {
    integrationIds.push(cardId);
  }
  if (integrationIds.length === 0) {
    if (Number.isFinite(cardId) && cardId > 0) integrationIds.push(cardId);
    if (Number.isFinite(walletId) && walletId > 0) integrationIds.push(walletId);
  }
  if (integrationIds.length === 0) {
    throw new Error("Paymob Integration ID (Card or Wallet) is not configured.");
  }

  const amountCents = Math.max(100, Math.round(amountEgp * 100));
  const payload = {
    amount: amountCents,
    currency: "EGP",
    payment_methods: integrationIds,
    special_reference: orderId,
    notification_url: webhookUrl,
    redirection_url: returnUrl,
    items: [
      {
        name: "VYORA Wallet Top-Up",
        amount: amountCents,
        description: `Wallet top-up order ${orderId}`,
        quantity: 1,
      },
    ],
    billing_data: {
      apartment: "NA",
      first_name: authUser.email ? authUser.email.split("@")[0].slice(0, 30) : "VYORA",
      last_name: "User",
      street: "NA",
      building: "NA",
      phone_number: "+201000000000",
      city: "Cairo",
      country: "EG",
      email: authUser.email || `${authUser.uid}@vyora.app`,
      floor: "NA",
      state: "Cairo",
    },
    extras: {
      vyora_order_id: orderId,
      vyora_uid: authUser.uid,
    },
  };

  const resp = await fetcher("https://accept.paymob.com/v1/intention/", {
    method: "POST",
    headers: {
      Authorization: `Token ${cfg.secretKey}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify(payload),
  });
  const data = await resp.json();
  if (!resp.ok || !data?.client_secret) {
    throw new Error(`Paymob intention failed (${resp.status}): ${JSON.stringify(data).slice(0, 220)}`);
  }

  const checkoutUrl =
    `https://accept.paymob.com/unifiedcheckout/?publicKey=${encodeURIComponent(cfg.publicKey)}&clientSecret=${encodeURIComponent(data.client_secret)}`;

  return {
    checkoutUrl,
    gatewayOrderId: String(data.intention_order_id || data.id || orderId),
  };
}

async function createStripeCheckout({ cfg, orderId, amountUsd, returnUrl, fetcher }) {
  if (!cfg.secretKey) {
    throw new Error("Stripe Secret Key is not configured.");
  }
  const amountCents = Math.max(50, Math.round(amountUsd * 100));
  const params = new URLSearchParams({
    mode: "payment",
    success_url: `${returnUrl}&status=success`,
    cancel_url: `${returnUrl}&status=cancelled`,
    client_reference_id: orderId,
    "metadata[orderId]": orderId,
    "line_items[0][price_data][currency]": "usd",
    "line_items[0][price_data][unit_amount]": String(amountCents),
    "line_items[0][price_data][product_data][name]": "VYORA Wallet Points Top-Up",
    "line_items[0][quantity]": "1",
  });

  const resp = await fetcher("https://api.stripe.com/v1/checkout/sessions", {
    method: "POST",
    headers: {
      Authorization: `Bearer ${cfg.secretKey}`,
      "Content-Type": "application/x-www-form-urlencoded",
    },
    body: params.toString(),
  });
  const data = await resp.json();
  if (!resp.ok || !data?.url) {
    throw new Error(`Stripe checkout creation failed (${resp.status}): ${data?.error?.message || "unknown"}`);
  }
  return {
    checkoutUrl: data.url,
    gatewayOrderId: String(data.id || orderId),
  };
}

async function createKashierCheckout({ cfg, orderId, amountEgp, returnUrl, webhookUrl }) {
  if (!cfg.merchantId || !cfg.secretKey) {
    throw new Error("Kashier Merchant ID and Secret Key are not configured.");
  }
  const amountStr = Number(amountEgp).toFixed(2);
  const currency = "EGP";
  const path = `/?payment=${cfg.merchantId}.${orderId}.${amountStr}.${currency}`;
  const hash = await hmacHex("SHA-256", cfg.secretKey, path);
  const mode = cfg.mode === "test" ? "test" : "live";

  const params = new URLSearchParams({
    merchantId: cfg.merchantId,
    orderId,
    amount: amountStr,
    currency,
    hash,
    mode,
    merchantRedirect: returnUrl,
    serverWebhook: webhookUrl,
    allowedMethods: "card,wallet",
    display: "ar",
  });
  return {
    checkoutUrl: `https://checkout.kashier.io/?${params.toString()}`,
    gatewayOrderId: orderId,
  };
}

export async function handleCreatePaymentCheckout({ request, url, env, authUser, firebaseProjectId, jsonResponse, deps = {} }) {
  const fetcher = deps.fetcher || fetch;
  let body;
  try {
    body = await request.json();
  } catch {
    return jsonResponse(400, { code: "INVALID_JSON", error: "Invalid JSON body" });
  }

  const amountEgp = Math.round(Number(body?.amountEgp || 0) * 100) / 100;
  const amountUsd = Math.round(Number(body?.amountUsd || 0) * 100) / 100;
  const pointsRequested = Math.floor(Number(body?.pointsRequested || 0));
  const channel = String(body?.channel || "card").trim().toLowerCase();
  const username = String(body?.username || "").trim().slice(0, 60);

  if (!Number.isFinite(amountEgp) || amountEgp < 5 || amountEgp > 200_000) {
    return jsonResponse(400, { code: "INVALID_AMOUNT", error: "Top-up amount must be between 5 and 200,000 EGP." });
  }
  if (!Number.isFinite(amountUsd) || amountUsd <= 0 || pointsRequested <= 0 || pointsRequested > 10_000_000) {
    return jsonResponse(400, { code: "INVALID_POINTS", error: "Invalid points conversion parameters." });
  }

  const cfg = await resolvePaymentConfig(env);
  const provider = String(body?.provider || cfg.provider || "paymob").trim().toLowerCase();
  if (!["paymob", "stripe", "kashier"].includes(provider)) {
    return jsonResponse(400, { code: "UNSUPPORTED_PROVIDER", error: `Unsupported payment provider: ${provider}` });
  }

  const orderId = `gw_${crypto.randomUUID().replace(/-/g, "").slice(0, 20)}`;
  const origin = `${url.protocol}//${url.host}`;
  const returnUrl = `${origin}/v1/payments/return?orderId=${encodeURIComponent(orderId)}&provider=${encodeURIComponent(provider)}`;
  const webhookUrl = `${origin}/v1/payments/webhook/${provider}`;

  let session;
  if (provider === "paymob") {
    session = await createPaymobIntention({ cfg, orderId, amountEgp, channel, authUser, returnUrl, webhookUrl, fetcher });
  } else if (provider === "stripe") {
    session = await createStripeCheckout({ cfg, orderId, amountUsd, returnUrl, fetcher });
  } else {
    session = await createKashierCheckout({ cfg, orderId, amountEgp, returnUrl, webhookUrl });
  }

  const databaseId = resolveDatabaseId(env);
  const nowIso = (deps.nowMs ? new Date(deps.nowMs) : new Date()).toISOString();
  const accessToken = await getFirestoreAccessToken(env, {
    fetcher,
    accessTokenOverride: deps.firestoreAccessTokenOverride,
    nowMs: deps.nowMs,
  });

  await upsertFirestoreDoc({
    projectId: firebaseProjectId,
    databaseId,
    accessToken,
    path: `topup_requests/${orderId}`,
    data: {
      userId: authUser.uid,
      username,
      method: "auto_gateway",
      amountEgp,
      amountUsd,
      pointsRequested,
      senderReference: `${provider.toUpperCase()}:${orderId}`,
      gatewayProvider: provider,
      gatewayOrderId: session.gatewayOrderId,
      gatewayTransactionId: "",
      checkoutUrl: session.checkoutUrl.slice(0, 500),
      webhookVerified: false,
      status: "pending",
      reviewedBy: "",
      reviewNote: "",
      createdAt: { timestampValue: nowIso },
      updatedAt: { timestampValue: nowIso },
    },
    fetcher,
  });

  if (env?.USAGE_KV?.put) {
    await env.USAGE_KV.put(
      `gw_order:${orderId}`,
      JSON.stringify({
        orderId,
        userId: authUser.uid,
        provider,
        gatewayOrderId: session.gatewayOrderId,
        amountEgp,
        amountUsd,
        pointsRequested,
      }),
      { expirationTtl: 86400 * 7 }
    );
  }

  return jsonResponse(200, {
    ok: true,
    orderId,
    provider,
    gatewayOrderId: session.gatewayOrderId,
    checkoutUrl: session.checkoutUrl,
  });
}

export async function handlePaymentOrderStatus({ url, env, authUser, firebaseProjectId, isAdmin, jsonResponse, deps = {} }) {
  const orderId = String(url.searchParams.get("orderId") || "").trim();
  if (!orderId || !/^[a-zA-Z0-9_-]{4,128}$/.test(orderId)) {
    return jsonResponse(400, { code: "INVALID_ORDER_ID", error: "Valid orderId is required." });
  }
  const databaseId = resolveDatabaseId(env);
  const fetcher = deps.fetcher || fetch;
  const accessToken = await getFirestoreAccessToken(env, {
    fetcher,
    accessTokenOverride: deps.firestoreAccessTokenOverride,
    nowMs: deps.nowMs,
  });
  const doc = await getFirestoreDoc({
    projectId: firebaseProjectId,
    databaseId,
    accessToken,
    path: `topup_requests/${orderId}`,
    fetcher,
  });
  if (!doc) {
    return jsonResponse(404, { code: "ORDER_NOT_FOUND", error: "Order not found." });
  }
  const order = doc.data;
  if (order.userId !== authUser.uid && !isAdmin) {
    return jsonResponse(403, { code: "FORBIDDEN", error: "Cannot access another user's order." });
  }
  return jsonResponse(200, {
    ok: true,
    orderId,
    status: order.status || "pending",
    webhookVerified: Boolean(order.webhookVerified),
    provider: order.gatewayProvider || "",
    gatewayTransactionId: order.gatewayTransactionId || "",
    pointsRequested: Number(order.pointsRequested || 0),
    amountEgp: Number(order.amountEgp || 0),
  });
}

export async function handlePaymentWebhook({ provider, request, url, env, firebaseProjectId, jsonResponse, deps = {} }) {
  const fetcher = deps.fetcher || fetch;
  const cleanProvider = String(provider || "").trim().toLowerCase();
  if (!["paymob", "stripe", "kashier"].includes(cleanProvider)) {
    return jsonResponse(400, { code: "UNSUPPORTED_PROVIDER", error: "Unsupported webhook provider" });
  }

  const rawBody = await request.text();
  let payload;
  try {
    payload = rawBody ? JSON.parse(rawBody) : {};
  } catch {
    return jsonResponse(400, { code: "INVALID_JSON", error: "Webhook body must be valid JSON" });
  }

  const cfg = await resolvePaymentConfig(env);
  let orderId = "";
  let transactionId = "";
  let isPaid = false;
  let amountEgpPaid = 0;

  if (cleanProvider === "paymob") {
    const receivedHmac = url.searchParams.get("hmac") || payload?.hmac || "";
    const sigValid = await verifyPaymobWebhookSignature(payload, receivedHmac, cfg.hmacSecret);
    if (!sigValid) {
      return jsonResponse(401, { code: "INVALID_WEBHOOK_SIGNATURE", error: "Invalid Paymob HMAC signature" });
    }
    const tx = payload?.obj && typeof payload.obj === "object" ? payload.obj : payload;
    orderId = String(
      tx?.order?.merchant_order_id ||
        tx?.payment_key_claims?.extra?.vyora_order_id ||
        tx?.special_reference ||
        ""
    ).trim();
    transactionId = String(tx?.id || "").trim();
    amountEgpPaid = Number(tx?.amount_cents || 0) / 100.0;
    isPaid = Boolean(tx?.success === true && tx?.pending !== true && tx?.error_occured !== true);
  } else if (cleanProvider === "stripe") {
    const stripeSig = request.headers.get("stripe-signature") || "";
    const sigValid = await verifyStripeWebhookSignature(rawBody, stripeSig, cfg.hmacSecret, deps.nowMs ?? Date.now());
    if (!sigValid) {
      return jsonResponse(401, { code: "INVALID_WEBHOOK_SIGNATURE", error: "Invalid Stripe signature" });
    }
    const obj = payload?.data?.object || {};
    orderId = String(obj?.client_reference_id || obj?.metadata?.orderId || "").trim();
    transactionId = String(obj?.payment_intent || obj?.id || "").trim();
    isPaid = payload?.type === "checkout.session.completed" && obj?.payment_status === "paid";
  } else if (cleanProvider === "kashier") {
    const kSig = request.headers.get("x-kashier-signature") || payload?.signature || "";
    const sigValid = await verifyKashierWebhookSignature(payload, kSig, cfg.hmacSecret || cfg.secretKey);
    if (!sigValid) {
      return jsonResponse(401, { code: "INVALID_WEBHOOK_SIGNATURE", error: "Invalid Kashier signature" });
    }
    const data = payload?.data && typeof payload.data === "object" ? payload.data : payload;
    orderId = String(data?.merchantOrderId || data?.orderId || "").trim();
    transactionId = String(data?.transactionId || data?.kashierOrderId || "").trim();
    amountEgpPaid = Number(data?.amount || 0);
    isPaid = String(data?.status || "").toUpperCase() === "SUCCESS";
  }

  if (!orderId) {
    return jsonResponse(400, { code: "MISSING_ORDER_ID", error: "Webhook payload missing orderId" });
  }
  if (!isPaid) {
    return jsonResponse(200, { ok: true, ignored: true, reason: "Transaction not in completed paid state", orderId });
  }

  const kvDoneKey = `webhook_done:${orderId}`;
  if (env?.USAGE_KV?.get) {
    const done = await env.USAGE_KV.get(kvDoneKey);
    if (done) {
      return jsonResponse(200, { ok: true, alreadyProcessed: true, orderId });
    }
  }

  const databaseId = resolveDatabaseId(env);
  const accessToken = await getFirestoreAccessToken(env, {
    fetcher,
    accessTokenOverride: deps.firestoreAccessTokenOverride,
    nowMs: deps.nowMs,
  });

  const commitResult = await commitAtomicWebhookTopUp({
    projectId: firebaseProjectId,
    databaseId,
    accessToken,
    orderId,
    provider: cleanProvider,
    transactionId,
    amountEgpPaid,
    now: deps.nowMs ? new Date(deps.nowMs) : new Date(),
    fetcher,
  });

  if (env?.USAGE_KV?.put) {
    await env.USAGE_KV.put(kvDoneKey, transactionId || "1", { expirationTtl: 86400 * 30 });
  }

  return jsonResponse(200, commitResult);
}

export function handlePaymentReturnPage(url) {
  const orderId = String(url.searchParams.get("orderId") || "").trim().slice(0, 64);
  const status = String(url.searchParams.get("status") || "completed").trim().slice(0, 30);
  const isCancelled = status === "cancelled" || url.searchParams.get("success") === "false";
  const deepLink = `vyora://wallet?topUp=true&orderId=${encodeURIComponent(orderId)}&status=${encodeURIComponent(isCancelled ? "cancelled" : "paid")}`;
  const safeDeepLink = deepLink.replace(/"/g, "&quot;");
  const safeOrderId = orderId.replace(/[<>&"]/g, "");

  const title = isCancelled ? "تم إلغاء عملية الدفع" : "تم استلام الدفع بنجاح ✓";
  const subtitle = isCancelled
    ? "لم يتم خصم أي رصيد. يمكنك العودة إلى محفظتك والمحاولة مرة أخرى."
    : "جارٍ اعتماد الإيداع وإضافة النقاط إلى محفظتك تلقائياً عبر Webhook البوابة.";

  const html = `<!doctype html>
<html lang="ar" dir="rtl">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>VYORA Payment</title>
  <style>
    body{margin:0;font-family:system-ui,-apple-system,sans-serif;background:linear-gradient(160deg,#090912,#1c1038);color:#fff;min-height:100vh;display:flex;align-items:center;justify-content:center;padding:20px}
    .card{max-width:420px;width:100%;background:rgba(20,22,38,.94);border:1px solid rgba(34,211,238,.35);border-radius:22px;padding:28px;text-align:center}
    .logo{font-size:30px;font-weight:900;letter-spacing:4px;color:#22d3ee;margin-bottom:10px}
    .btn{display:block;width:100%;box-sizing:border-box;padding:15px 18px;border-radius:14px;text-decoration:none;font-weight:700;font-size:16px;margin-top:18px;background:linear-gradient(90deg,#10b981,#22d3ee);color:#000}
    .hint{font-size:13px;color:#b8c0d9;line-height:1.6}
  </style>
</head>
<body>
  <div class="card">
    <div class="logo">VYORA</div>
    <h2>${title}</h2>
    <p class="hint">${subtitle}</p>
    ${safeOrderId ? `<p class="hint">رقم العملية: <b>${safeOrderId}</b></p>` : ""}
    <a class="btn" href="${safeDeepLink}">العودة إلى محفظة VYORA</a>
  </div>
</body>
</html>`;
  return new Response(html, {
    status: 200,
    headers: {
      "Content-Type": "text/html; charset=utf-8",
      "Cache-Control": "no-store",
    },
  });
}
