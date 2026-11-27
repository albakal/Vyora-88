const GOOGLE_TOKEN_URL = "https://oauth2.googleapis.com/token";
const FIRESTORE_SCOPE = "https://www.googleapis.com/auth/datastore";
const DEFAULT_FIRESTORE_DB = "ai-studio-android-vyora-09b7e2be-39f1-49bc-910d-92eb9b4daa3f";
const SA_KV_KEY = "config:firebase_service_account_json";

let cachedAccessToken = null;
let cachedAccessTokenExpiresAt = 0;

function uint8ToBase64Url(bytes) {
  let binary = "";
  for (let i = 0; i < bytes.length; i++) {
    binary += String.fromCharCode(bytes[i]);
  }
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

function strToBase64Url(str) {
  return uint8ToBase64Url(new TextEncoder().encode(str));
}

function pemToArrayBuffer(pem) {
  const clean = String(pem || "")
    .replace(/-----BEGIN PRIVATE KEY-----/g, "")
    .replace(/-----END PRIVATE KEY-----/g, "")
    .replace(/[\r\n\s]+/g, "");
  const binary = atob(clean);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes.buffer;
}

export async function resolveServiceAccount(env) {
  let raw = String(env?.GOOGLE_SERVICE_ACCOUNT_JSON || "").trim();
  if (!raw && env?.USAGE_KV && typeof env.USAGE_KV.get === "function") {
    try {
      raw = String((await env.USAGE_KV.get(SA_KV_KEY)) || "").trim();
    } catch {
      raw = "";
    }
  }
  if (!raw) return null;
  try {
    const parsed = JSON.parse(raw);
    if (parsed && parsed.client_email && parsed.private_key) {
      return parsed;
    }
  } catch {
    return null;
  }
  return null;
}

export async function getFirestoreAccessToken(env, options = {}) {
  if (typeof options.accessTokenOverride === "string" && options.accessTokenOverride) {
    return options.accessTokenOverride;
  }
  const nowMs = options.nowMs ?? Date.now();
  if (cachedAccessToken && nowMs < cachedAccessTokenExpiresAt - 60_000) {
    return cachedAccessToken;
  }

  const sa = await resolveServiceAccount(env);
  if (!sa) {
    throw new Error("Missing GOOGLE_SERVICE_ACCOUNT_JSON for Firestore automated crediting.");
  }

  const nowSec = Math.floor(nowMs / 1000);
  const header = strToBase64Url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claim = strToBase64Url(
    JSON.stringify({
      iss: sa.client_email,
      scope: FIRESTORE_SCOPE,
      aud: GOOGLE_TOKEN_URL,
      iat: nowSec,
      exp: nowSec + 3600,
    })
  );
  const signingInput = `${header}.${claim}`;

  const privateKey = await crypto.subtle.importKey(
    "pkcs8",
    pemToArrayBuffer(sa.private_key),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"]
  );
  const sig = new Uint8Array(
    await crypto.subtle.sign("RSASSA-PKCS1-v1_5", privateKey, new TextEncoder().encode(signingInput))
  );
  const jwt = `${signingInput}.${uint8ToBase64Url(sig)}`;

  const fetcher = options.fetcher || fetch;
  const tokenResp = await fetcher(GOOGLE_TOKEN_URL, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: jwt,
    }).toString(),
  });
  const tokenBody = await tokenResp.json();
  if (!tokenResp.ok || !tokenBody?.access_token) {
    throw new Error(`Google OAuth2 error (${tokenResp.status}): ${tokenBody?.error_description || tokenBody?.error || "failed"}`);
  }

  cachedAccessToken = tokenBody.access_token;
  cachedAccessTokenExpiresAt = nowMs + Math.max(300, Number(tokenBody.expires_in || 3600)) * 1000;
  return cachedAccessToken;
}

export function resolveDatabaseId(env) {
  return String(env?.FIRESTORE_DATABASE_ID || DEFAULT_FIRESTORE_DB).trim();
}

export function encodeFirestoreValue(val) {
  if (val === null || val === undefined) return { nullValue: null };
  if (val instanceof Date) return { timestampValue: val.toISOString() };
  if (typeof val === "boolean") return { booleanValue: val };
  if (typeof val === "number") {
    if (Number.isInteger(val)) return { integerValue: String(val) };
    return { doubleValue: val };
  }
  if (typeof val === "string") return { stringValue: val };
  if (Array.isArray(val)) {
    return { arrayValue: { values: val.map((item) => encodeFirestoreValue(item)) } };
  }
  if (typeof val === "object") {
    if (typeof val.timestampValue === "string") return { timestampValue: val.timestampValue };
    const fields = {};
    for (const [k, v] of Object.entries(val)) {
      if (v !== undefined) fields[k] = encodeFirestoreValue(v);
    }
    return { mapValue: { fields } };
  }
  return { stringValue: String(val) };
}

export function decodeFirestoreValue(val) {
  if (!val || typeof val !== "object") return null;
  if ("nullValue" in val) return null;
  if ("booleanValue" in val) return Boolean(val.booleanValue);
  if ("integerValue" in val) return Number(val.integerValue);
  if ("doubleValue" in val) return Number(val.doubleValue);
  if ("stringValue" in val) return String(val.stringValue);
  if ("timestampValue" in val) return String(val.timestampValue);
  if ("arrayValue" in val) {
    return (val.arrayValue?.values || []).map((v) => decodeFirestoreValue(v));
  }
  if ("mapValue" in val) {
    return decodeFirestoreFields(val.mapValue?.fields || {});
  }
  return null;
}

export function encodeFirestoreFields(obj) {
  const fields = {};
  for (const [k, v] of Object.entries(obj || {})) {
    if (v !== undefined) {
      fields[k] = encodeFirestoreValue(v);
    }
  }
  return fields;
}

export function decodeFirestoreFields(fields) {
  const out = {};
  for (const [k, v] of Object.entries(fields || {})) {
    out[k] = decodeFirestoreValue(v);
  }
  return out;
}

function docResourceName(projectId, databaseId, relativePath) {
  const cleanRel = String(relativePath || "").replace(/^\/+/, "");
  return `projects/${projectId}/databases/${databaseId}/documents/${cleanRel}`;
}

function firestoreDocUrl(projectId, databaseId, relativePath) {
  return `https://firestore.googleapis.com/v1/${docResourceName(projectId, databaseId, relativePath)}`;
}

export async function getFirestoreDoc({ projectId, databaseId, accessToken, path, fetcher = fetch }) {
  const resp = await fetcher(firestoreDocUrl(projectId, databaseId, path), {
    method: "GET",
    headers: { Authorization: `Bearer ${accessToken}` },
  });
  if (resp.status === 404) {
    return null;
  }
  const body = await resp.json();
  if (!resp.ok) {
    throw new Error(`Firestore GET ${path} failed (${resp.status}): ${body?.error?.message || "unknown"}`);
  }
  return {
    name: body.name,
    updateTime: body.updateTime,
    data: decodeFirestoreFields(body.fields || {}),
  };
}

export async function upsertFirestoreDoc({ projectId, databaseId, accessToken, path, data, fetcher = fetch }) {
  const resp = await fetcher(firestoreDocUrl(projectId, databaseId, path), {
    method: "PATCH",
    headers: {
      Authorization: `Bearer ${accessToken}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({ fields: encodeFirestoreFields(data) }),
  });
  const body = await resp.json();
  if (!resp.ok) {
    throw new Error(`Firestore PATCH ${path} failed (${resp.status}): ${body?.error?.message || "unknown"}`);
  }
  return {
    name: body.name,
    updateTime: body.updateTime,
    data: decodeFirestoreFields(body.fields || {}),
  };
}

export async function commitAtomicWebhookTopUp({
  projectId,
  databaseId,
  accessToken,
  orderId,
  provider,
  transactionId,
  amountEgpPaid = 0,
  now = new Date(),
  fetcher = fetch,
}) {
  const reqPath = `topup_requests/${orderId}`;
  const reqDoc = await getFirestoreDoc({ projectId, databaseId, accessToken, path: reqPath, fetcher });
  if (!reqDoc) {
    throw new Error(`Top-up order not found in Firestore: ${orderId}`);
  }
  const order = reqDoc.data;
  if (order.status === "approved") {
    return {
      ok: true,
      alreadyProcessed: true,
      orderId,
      userId: order.userId,
      pointsCredited: Number(order.pointsRequested || 0),
    };
  }
  if (order.status !== "pending") {
    throw new Error(`Top-up order ${orderId} is in non-pending status: ${order.status}`);
  }

  const expectedEgp = Number(order.amountEgp || 0);
  if (amountEgpPaid > 0 && expectedEgp > 0 && amountEgpPaid + 0.5 < expectedEgp) {
    throw new Error(`Paid amount ${amountEgpPaid} EGP is less than order amount ${expectedEgp} EGP`);
  }

  const userId = String(order.userId || "").trim();
  const pointsRequested = Math.max(0, Math.floor(Number(order.pointsRequested || 0)));
  const amountUsd = Math.round(Math.max(0, Number(order.amountUsd || 0)) * 10000) / 10000;
  if (!userId || pointsRequested <= 0) {
    throw new Error(`Invalid top-up order payload for ${orderId}`);
  }

  const walletPath = `wallets/${userId}`;
  const walletDoc = await getFirestoreDoc({ projectId, databaseId, accessToken, path: walletPath, fetcher });
  const existingWallet = walletDoc?.data || {};
  const curPoints = Math.max(0, Math.floor(Number(existingWallet.points || 0)));
  const curBalanceUsd = Math.max(0, Number(existingWallet.balanceUsd || 0));
  const curTotalEarned = Math.max(0, Number(existingWallet.totalEarnedUsd || 0));

  const nextPoints = curPoints + pointsRequested;
  const nextBalanceUsd = Math.round((curBalanceUsd + amountUsd) * 10000) / 10000;
  const nowIso = now.toISOString();

  const txPath = `wallets/${userId}/transactions/topup_${orderId}`;
  const commitUrl = `https://firestore.googleapis.com/v1/projects/${projectId}/databases/${databaseId}/documents:commit`;

  const walletWrite = {
    update: {
      name: docResourceName(projectId, databaseId, walletPath),
      fields: encodeFirestoreFields({
        userId,
        points: nextPoints,
        balanceUsd: nextBalanceUsd,
        totalEarnedUsd: curTotalEarned,
        updatedAt: { timestampValue: nowIso },
      }),
    },
  };
  if (walletDoc?.updateTime) {
    walletWrite.currentDocument = { updateTime: walletDoc.updateTime };
  }

  const writes = [
    {
      currentDocument: { updateTime: reqDoc.updateTime },
      update: {
        name: docResourceName(projectId, databaseId, reqPath),
        fields: encodeFirestoreFields({
          status: "approved",
          webhookVerified: true,
          gatewayProvider: String(provider || ""),
          gatewayTransactionId: String(transactionId || ""),
          reviewedBy: `webhook:${provider}`,
          reviewNote: `Verified automatically via ${provider} webhook (${transactionId || orderId})`.slice(0, 300),
          updatedAt: { timestampValue: nowIso },
        }),
      },
      updateMask: {
        fieldPaths: [
          "status",
          "webhookVerified",
          "gatewayProvider",
          "gatewayTransactionId",
          "reviewedBy",
          "reviewNote",
          "updatedAt",
        ],
      },
    },
    walletWrite,
    {
      currentDocument: { exists: false },
      update: {
        name: docResourceName(projectId, databaseId, txPath),
        fields: encodeFirestoreFields({
          userId,
          type: "wallet_topup",
          pointsDelta: pointsRequested,
          amountDelta: amountUsd,
          description: `شحن فوري (${provider}) • ${expectedEgp} EGP • #${transactionId || orderId}`.slice(0, 300),
          status: "completed",
          createdAt: { timestampValue: nowIso },
        }),
      },
    },
  ];

  const commitResp = await fetcher(commitUrl, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${accessToken}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({ writes }),
  });
  const commitBody = await commitResp.json();
  if (!commitResp.ok) {
    throw new Error(`Firestore atomic commit failed (${commitResp.status}): ${commitBody?.error?.message || "unknown"}`);
  }

  return {
    ok: true,
    alreadyProcessed: false,
    orderId,
    userId,
    pointsCredited: pointsRequested,
    newBalancePoints: nextPoints,
    newBalanceUsd: nextBalanceUsd,
  };
}
