import assert from "node:assert/strict";
import { test } from "node:test";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { createWorkerHandler } from "../src/index.mjs";
import { createWorkerHandler as createSingleFileWorkerHandler } from "../worker-single-file.mjs";
import {
  buildWorkerUploadPayload,
  parseCliArgs,
  parseWranglerToml,
  readWorkerModules,
  runDirectDeploy,
} from "../deploy-direct.mjs";

function createMemoryKv() {
  const map = new Map();
  return {
    async get(key, opts) {
      const val = map.get(key);
      if (val === undefined) return null;
      if (opts && opts.type === "json") {
        return JSON.parse(val);
      }
      return val;
    },
    async put(key, val) {
      map.set(key, typeof val === "string" ? val : JSON.stringify(val));
    },
    async delete(key) {
      map.delete(key);
    },
  };
}

function b64UrlJson(obj) {
  return Buffer.from(JSON.stringify(obj)).toString("base64url");
}

function buildTestJwt(payloadOverrides = {}) {
  const nowSec = 1_750_000_000;
  const header = { alg: "RS256", kid: "test-kid" };
  const payload = {
    aud: "tikto-514706-13d4b",
    iss: "https://securetoken.google.com/tikto-514706-13d4b",
    sub: "user_alice_001",
    email: "alice@example.com",
    email_verified: true,
    iat: nowSec - 30,
    exp: nowSec + 3600,
    ...payloadOverrides,
  };
  return `${b64UrlJson(header)}.${b64UrlJson(payload)}.fake_sig`;
}

function baseB2Env(kv, extra = {}) {
  return {
    FIREBASE_PROJECT_ID: "tikto-514706-13d4b",
    B2_BUCKET: "vyora-media",
    B2_REGION: "eu-central-003",
    B2_S3_ENDPOINT: "s3.eu-central-003.backblazeb2.com",
    B2_KEY_ID: "004b2keyid_test",
    B2_APPLICATION_KEY: "b2_app_secret_test_only",
    CDN_BASE_URL: "",
    ALERT_WEBHOOK_URL: "https://alerts.example/webhook",
    USAGE_KV: kv,
    ...extra,
  };
}

test("rejects missing or invalid Firebase ID token with 401", async () => {
  const kv = createMemoryKv();
  const worker = createWorkerHandler({
    nowMs: 1_750_000_000_000,
    verifySignatureOverride: async () => true,
  });

  const noAuthResp = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/uploads/sign", { method: "POST", body: "{}" }),
    baseB2Env(kv),
    { waitUntil() {} }
  );
  assert.equal(noAuthResp.status, 401);

  const wrongProjToken = buildTestJwt({ aud: "other-project" });
  const badAudResp = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/uploads/sign", {
      method: "POST",
      headers: { Authorization: `Bearer ${wrongProjToken}` },
      body: "{}",
    }),
    baseB2Env(kv),
    { waitUntil() {} }
  );
  assert.equal(badAudResp.status, 401);
});

test("issues genuine AWS SigV4 presigned PUT URL for Backblaze B2 and private Worker /cdn URL", async () => {
  const kv = createMemoryKv();
  const worker = createWorkerHandler({
    nowMs: 1_750_000_000_000,
    verifySignatureOverride: async () => true,
  });

  const token = buildTestJwt();
  const req = new Request("https://vyora-b2.workers.dev/v1/uploads/sign", {
    method: "POST",
    headers: {
      Authorization: `Bearer ${token}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({
      folder: "videos",
      extension: "mp4",
      contentType: "video/mp4",
      fileSizeBytes: 5_242_880,
    }),
  });

  const res = await worker.fetch(req, baseB2Env(kv), { waitUntil() {} });
  assert.equal(res.status, 200);
  const data = await res.json();
  assert.equal(data.ok, true);
  assert.equal(data.provider, "backblaze-b2-s3");
  assert.match(data.objectKey, /^videos\/user_alice_001\/.+\.mp4$/);
  assert.match(
    data.uploadUrl,
    /^https:\/\/s3\.eu-central-003\.backblazeb2\.com\/vyora-media\/videos\/user_alice_001\/.+\.mp4\?/
  );
  assert.match(data.uploadUrl, /X-Amz-Algorithm=AWS4-HMAC-SHA256/);
  assert.match(data.uploadUrl, /eu-central-003%2Fs3%2Faws4_request/);
  assert.match(data.uploadUrl, /X-Amz-Signature=[0-9a-f]{64}$/);
  assert.equal(data.cdnUrl, `https://vyora-b2.workers.dev/cdn/${data.objectKey}`);
  assert.equal(data.usage.classAOps, 1);
});

test("blocks upload confirmation for another user's object key (403) and verifies HEAD when enabled", async () => {
  const kv = createMemoryKv();
  const seenHeadUrls = [];
  const worker = createWorkerHandler({
    nowMs: 1_750_000_000_000,
    verifySignatureOverride: async () => true,
    fetcher: async (url, init) => {
      if (init?.method === "HEAD") {
        seenHeadUrls.push(url);
        return new Response(null, { status: 200, headers: { "Content-Length": "4096" } });
      }
      return new Response("not found", { status: 404 });
    },
  });

  const bobToken = buildTestJwt({ sub: "user_bob_002" });
  const spoofRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/uploads/confirm", {
      method: "POST",
      headers: { Authorization: `Bearer ${bobToken}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        objectKey: "videos/user_alice_001/clip.mp4",
        fileSizeBytes: 1000,
      }),
    }),
    baseB2Env(kv, { VERIFY_UPLOAD_VIA_HEAD: "true" }),
    { waitUntil() {} }
  );
  assert.equal(spoofRes.status, 403);

  const aliceToken = buildTestJwt({ sub: "user_alice_001" });
  const okRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/uploads/confirm", {
      method: "POST",
      headers: { Authorization: `Bearer ${aliceToken}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        objectKey: "videos/user_alice_001/clip.mp4",
        fileSizeBytes: 1000,
      }),
    }),
    baseB2Env(kv, { VERIFY_UPLOAD_VIA_HEAD: "true" }),
    { waitUntil() {} }
  );
  assert.equal(okRes.status, 200);
  const okBody = await okRes.json();
  assert.equal(seenHeadUrls.length, 1);
  assert.match(seenHeadUrls[0], /^https:\/\/s3\.eu-central-003\.backblazeb2\.com\/vyora-media\/videos\/user_alice_001\/clip\.mp4\?/);
  // Real Content-Length (4096) from B2 HEAD overrides client-supplied size
  assert.equal(okBody.usage.storageBytes, 4096);
});

test("sends deduplicated webhook alerts at 70%/85% and blocks uploads with HTTP 429 at 95% hard cap", async () => {
  const kv = createMemoryKv();
  const webhookPayloads = [];
  const fixedNowMs = Date.UTC(2026, 10, 18, 12, 0, 0);
  const worker = createWorkerHandler({
    nowMs: fixedNowMs,
    verifySignatureOverride: async () => true,
    fetcher: async (_url, init) => {
      webhookPayloads.push(JSON.parse(init.body));
      return new Response("ok", { status: 200 });
    },
  });

  const env = baseB2Env(kv, {
    MAX_STORAGE_BYTES: "1000",
    USER_DAILY_MAX_BYTES: "5000",
  });

  await kv.put(
    "month:2026-11",
    JSON.stringify({
      monthKey: "2026-11",
      storageBytes: 600,
      classAOps: 5,
      classBOps: 0,
      uploadsCount: 1,
      alertLevelSent: "none",
    })
  );

  const token = buildTestJwt({ iat: Math.floor(fixedNowMs / 1000) - 10, exp: Math.floor(fixedNowMs / 1000) + 3600 });

  const confirm1 = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/uploads/confirm", {
      method: "POST",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: JSON.stringify({ objectKey: "avatars/user_alice_001/a1.jpg", fileSizeBytes: 150 }),
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(confirm1.status, 200);
  const d1 = await confirm1.json();
  assert.equal(d1.usage.alertLevel, "warning");
  assert.equal(webhookPayloads.length, 1);

  const confirm2 = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/uploads/confirm", {
      method: "POST",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: JSON.stringify({ objectKey: "avatars/user_alice_001/a2.jpg", fileSizeBytes: 120 }),
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(confirm2.status, 200);
  const d2 = await confirm2.json();
  assert.equal(d2.usage.alertLevel, "critical");
  assert.equal(webhookPayloads.length, 2);

  const signBlocked = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/uploads/sign", {
      method: "POST",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        folder: "avatars",
        extension: "jpg",
        contentType: "image/jpeg",
        fileSizeBytes: 100,
      }),
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(signBlocked.status, 429);
  const blockedBody = await signBlocked.json();
  assert.equal(blockedBody.code, "QUOTA_GUARDRAIL_REACHED");
  assert.equal(blockedBody.usage.alertLevel, "hard_cap");
  assert.equal(webhookPayloads.length, 3);
});

test("Private B2 /cdn route streams video bytes via SigV4 signed GET with HTTP 206 Range and CDN Cache-Control", async () => {
  const kv = createMemoryKv();
  const capturedFetches = [];
  const samplePayload = new TextEncoder().encode("0123456789ABCDEF");

  const worker = createWorkerHandler({
    nowMs: 1_750_000_000_000,
    fetcher: async (url, init) => {
      capturedFetches.push({ url, init });
      assert.match(url, /^https:\/\/s3\.eu-central-003\.backblazeb2\.com\/vyora-media\/videos\/user_alice_001\/sample\.mp4\?/);
      assert.match(url, /X-Amz-Algorithm=AWS4-HMAC-SHA256/);
      assert.equal(init.headers.Range, "bytes=2-5");
      return new Response(samplePayload.slice(2, 6), {
        status: 206,
        headers: {
          "Content-Type": "video/mp4",
          "Content-Range": "bytes 2-5/16",
          "Content-Length": "4",
          ETag: '"b2-etag-1"',
        },
      });
    },
  });

  const res = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/cdn/videos/user_alice_001/sample.mp4", {
      method: "GET",
      headers: { Range: "bytes=2-5" },
    }),
    baseB2Env(kv),
    { waitUntil() {} }
  );

  assert.equal(res.status, 206);
  assert.equal(capturedFetches.length, 1);
  assert.equal(res.headers.get("Content-Range"), "bytes 2-5/16");
  assert.equal(res.headers.get("Accept-Ranges"), "bytes");
  assert.equal(res.headers.get("Cache-Control"), "public, max-age=31536000, immutable");
  assert.equal(await res.text(), "2345");
});

test("serves dynamic APK download URL, /download redirect, /invite page, and restricts /v1/admin/apk-url to verified admins", async () => {
  const kv = createMemoryKv();
  const worker = createWorkerHandler({
    nowMs: 1_750_000_000_000,
    verifySignatureOverride: async () => true,
  });
  const env = baseB2Env(kv);

  const defaultCfgRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/config/apk-url"),
    env,
    { waitUntil() {} }
  );
  assert.equal(defaultCfgRes.status, 200);
  const defaultCfg = await defaultCfgRes.json();
  assert.equal(
    defaultCfg.apkDownloadUrl,
    "https://github.com/albakal/Vyora-88/releases/download/Vyora_APK/VYORA.apk"
  );

  const nonAdminToken = buildTestJwt({ email: "user@example.com", email_verified: true });
  const forbiddenRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/admin/apk-url", {
      method: "POST",
      headers: { Authorization: `Bearer ${nonAdminToken}`, "Content-Type": "application/json" },
      body: JSON.stringify({ apkDownloadUrl: "https://cdn.example.com/vyora-v2.apk" }),
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(forbiddenRes.status, 403);

  const adminToken = buildTestJwt({ email: "mahmoudomran324@gmail.com", email_verified: true });
  const badUrlRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/admin/apk-url", {
      method: "POST",
      headers: { Authorization: `Bearer ${adminToken}`, "Content-Type": "application/json" },
      body: JSON.stringify({ apkDownloadUrl: "http://insecure.example.com/vyora.apk" }),
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(badUrlRes.status, 400);

  const updateRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/admin/apk-url", {
      method: "POST",
      headers: { Authorization: `Bearer ${adminToken}`, "Content-Type": "application/json" },
      body: JSON.stringify({ apkDownloadUrl: "https://cdn.example.com/VYORA-latest.apk" }),
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(updateRes.status, 200);
  const updated = await updateRes.json();
  assert.equal(updated.apkDownloadUrl, "https://cdn.example.com/VYORA-latest.apk");

  const dlRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/download", { redirect: "manual" }),
    env,
    { waitUntil() {} }
  );
  assert.equal(dlRes.status, 302);
  assert.equal(dlRes.headers.get("Location"), "https://cdn.example.com/VYORA-latest.apk");

  const inviteRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/invite?ref=VY12AB34"),
    env,
    { waitUntil() {} }
  );
  assert.equal(inviteRes.status, 200);
  const html = await inviteRes.text();
  assert.match(html, /VY12AB34/);
  assert.match(html, /https:\/\/cdn\.example\.com\/VYORA-latest\.apk/);
  assert.match(html, /vyora:\/\/invite\?ref=VY12AB34/);
});

test("serves Google AdMob /app-ads.txt with text/plain header for GET and HEAD", async () => {
  const kv = createMemoryKv();
  const worker = createWorkerHandler({ nowMs: 1_750_000_000_000 });
  const env = baseB2Env(kv);

  const res = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/app-ads.txt"),
    env,
    { waitUntil() {} }
  );
  assert.equal(res.status, 200);
  assert.match(res.headers.get("Content-Type") || "", /^text\/plain/i);
  const body = await res.text();
  assert.equal(body.trim(), "google.com, pub-3888834309797169, DIRECT, f08c47fec0942fa0");

  const headRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/app-ads.txt", { method: "HEAD" }),
    env,
    { waitUntil() {} }
  );
  assert.equal(headRes.status, 200);
  assert.equal(await headRes.text(), "");
});

test("WhatsApp privacy proxy hides raw phone number from /health & admin responses and redirects with 302", async () => {
  const kv = createMemoryKv();
  const worker = createWorkerHandler({
    nowMs: 1_750_000_000_000,
    verifySignatureOverride: async () => true,
  });
  const env = baseB2Env(kv);

  const userToken = buildTestJwt({ email: "user@example.com", email_verified: true });
  const forbidRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/admin/support-whatsapp", {
      method: "POST",
      headers: { Authorization: `Bearer ${userToken}`, "Content-Type": "application/json" },
      body: JSON.stringify({ whatsappTarget: "+201099887766" }),
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(forbidRes.status, 403);

  const adminToken = buildTestJwt({ email: "omranyehya210@gmail.com", email_verified: true });
  const saveRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/admin/support-whatsapp", {
      method: "POST",
      headers: { Authorization: `Bearer ${adminToken}`, "Content-Type": "application/json" },
      body: JSON.stringify({ whatsappTarget: "+201099887766" }),
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(saveRes.status, 200);
  const saveJson = await saveRes.json();
  assert.equal(saveJson.ok, true);
  assert.equal(saveJson.configured, true);
  assert.equal(JSON.stringify(saveJson).includes("201099887766"), false);

  const healthRes = await worker.fetch(new Request("https://vyora-b2.workers.dev/health"), env, { waitUntil() {} });
  const healthJson = await healthRes.json();
  assert.equal(healthJson.whatsappProxyConfigured, true);
  assert.equal(JSON.stringify(healthJson).includes("201099887766"), false);

  const redirRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/support/whatsapp?ticketId=tkt_9&user=nadia&topic=wallet", {
      redirect: "manual",
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(redirRes.status, 302);
  assert.equal(redirRes.headers.get("Referrer-Policy"), "no-referrer");
  const loc = redirRes.headers.get("Location") || "";
  assert.match(loc, /^https:\/\/wa\.me\/201099887766\?text=/);
  assert.match(decodeURIComponent(loc), /tkt_9/);
});

test("Paymob checkout creation and HMAC-SHA512 webhook atomically credit Firestore wallet and block tampered/replayed webhooks", async () => {
  const cryptoMod = await import("node:crypto");
  const kv = createMemoryKv();
  const firestoreState = {
    docs: new Map([
      [
        "wallets/user_alice_001",
        {
          updateTime: "2026-11-26T10:00:00Z",
          fields: {
            userId: { stringValue: "user_alice_001" },
            points: { integerValue: "50" },
            balanceUsd: { doubleValue: 0.5 },
            totalEarnedUsd: { doubleValue: 0.5 },
          },
        },
      ],
    ]),
    commits: [],
  };

  const worker = createWorkerHandler({
    nowMs: 1_750_000_000_000,
    verifySignatureOverride: async () => true,
    firestoreAccessTokenOverride: "mock_firestore_oauth_token",
    fetcher: async (url, init) => {
      if (String(url) === "https://accept.paymob.com/v1/intention/") {
        return new Response(
          JSON.stringify({ id: "int_999", intention_order_id: 778899, client_secret: "cs_live_123" }),
          { status: 200, headers: { "Content-Type": "application/json" } }
        );
      }
      if (String(url).includes("firestore.googleapis.com/v1/") && String(url).endsWith(":commit")) {
        const body = JSON.parse(init.body);
        firestoreState.commits.push(body);
        for (const w of body.writes) {
          const rel = w.update.name.split("/documents/")[1];
          firestoreState.docs.set(rel, { updateTime: "2026-11-26T10:05:00Z", fields: w.update.fields });
        }
        return new Response(JSON.stringify({ writeResults: [{ updateTime: "2026-11-26T10:05:00Z" }] }), {
          status: 200,
          headers: { "Content-Type": "application/json" },
        });
      }
      if (String(url).includes("firestore.googleapis.com/v1/")) {
        const rel = decodeURIComponent(String(url).split("/documents/")[1]);
        if (init?.method === "PATCH") {
          const body = JSON.parse(init.body);
          firestoreState.docs.set(rel, { updateTime: "2026-11-26T10:01:00Z", fields: body.fields });
          return new Response(JSON.stringify({ name: rel, updateTime: "2026-11-26T10:01:00Z", fields: body.fields }), {
            status: 200,
            headers: { "Content-Type": "application/json" },
          });
        }
        const existing = firestoreState.docs.get(rel);
        if (!existing) return new Response("{}", { status: 404 });
        return new Response(JSON.stringify({ name: rel, ...existing }), {
          status: 200,
          headers: { "Content-Type": "application/json" },
        });
      }
      return new Response("not found", { status: 404 });
    },
  });

  const saJson = JSON.stringify({
    client_email: "firebase-adminsdk@tikto-514706-13d4b.iam.gserviceaccount.com",
    private_key: "-----BEGIN PRIVATE KEY-----\nMIIEvQIBADANBgkqhkiG9w0BAQEFAASCBKcwggSjAgEAAoIBAQCtest\n-----END PRIVATE KEY-----",
  });
  const env = baseB2Env(kv, { GOOGLE_SERVICE_ACCOUNT_JSON: saJson });

  const adminToken = buildTestJwt({ email: "omranyehya210@gmail.com", email_verified: true });
  const saveCfgRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/admin/payment-config", {
      method: "POST",
      headers: { Authorization: `Bearer ${adminToken}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        provider: "paymob",
        merchantId: "90123",
        publicKey: "egy_pk_test_123",
        secretKey: "egy_sk_test_secret",
        hmacSecret: "hmac_secret_xyz",
        cardIntegrationId: "445566",
        walletIntegrationId: "445577",
      }),
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(saveCfgRes.status, 200);
  const saveCfgBody = await saveCfgRes.json();
  assert.equal(saveCfgBody.config.readyForAutoWebhooks, true);
  assert.equal(JSON.stringify(saveCfgBody).includes("egy_sk_test_secret"), false);
  assert.equal(JSON.stringify(saveCfgBody).includes("hmac_secret_xyz"), false);

  const aliceToken = buildTestJwt({ sub: "user_alice_001", email: "alice@example.com", email_verified: true });
  const checkoutRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/payments/create-checkout", {
      method: "POST",
      headers: { Authorization: `Bearer ${aliceToken}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        provider: "paymob",
        channel: "card",
        amountEgp: 100,
        amountUsd: 2.0,
        pointsRequested: 200,
        username: "alice",
      }),
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(checkoutRes.status, 200);
  const checkoutJson = await checkoutRes.json();
  assert.match(checkoutJson.checkoutUrl, /^https:\/\/accept\.paymob\.com\/unifiedcheckout\//);
  const orderId = checkoutJson.orderId;

  const paymobTxObj = {
    amount_cents: 10000,
    created_at: "2026-11-26T10:02:00Z",
    currency: "EGP",
    error_occured: false,
    has_parent_transaction: false,
    id: 99887766,
    integration_id: 445566,
    is_3d_secure: true,
    is_auth: false,
    is_capture: false,
    is_refunded: false,
    is_standalone_payment: true,
    is_voided: false,
    order: { id: 778899, merchant_order_id: orderId },
    owner: 90123,
    pending: false,
    source_data: { pan: "1234", sub_type: "MasterCard", type: "card" },
    success: true,
  };

  // Tampered HMAC must be rejected with 401
  const badWebhookRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/payments/webhook/paymob?hmac=deadbeef", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ obj: paymobTxObj }),
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(badWebhookRes.status, 401);
  assert.equal(firestoreState.commits.length, 0);

  // Compute genuine Paymob 20-field SHA-512 HMAC
  const hmacString = [
    paymobTxObj.amount_cents,
    paymobTxObj.created_at,
    paymobTxObj.currency,
    paymobTxObj.error_occured,
    paymobTxObj.has_parent_transaction,
    paymobTxObj.id,
    paymobTxObj.integration_id,
    paymobTxObj.is_3d_secure,
    paymobTxObj.is_auth,
    paymobTxObj.is_capture,
    paymobTxObj.is_refunded,
    paymobTxObj.is_standalone_payment,
    paymobTxObj.is_voided,
    paymobTxObj.order.id,
    paymobTxObj.owner,
    paymobTxObj.pending,
    paymobTxObj.source_data.pan,
    paymobTxObj.source_data.sub_type,
    paymobTxObj.source_data.type,
    paymobTxObj.success,
  ].join("");
  const validHmac = cryptoMod.createHmac("sha512", "hmac_secret_xyz").update(hmacString).digest("hex");

  const okWebhookRes = await worker.fetch(
    new Request(`https://vyora-b2.workers.dev/v1/payments/webhook/paymob?hmac=${validHmac}`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ obj: paymobTxObj }),
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(okWebhookRes.status, 200);
  const hookJson = await okWebhookRes.json();
  assert.equal(hookJson.ok, true);
  assert.equal(hookJson.alreadyProcessed, false);
  assert.equal(hookJson.pointsCredited, 200);
  assert.equal(hookJson.newBalancePoints, 250);
  assert.equal(firestoreState.commits.length, 1);

  // Replay webhook must be idempotent and NOT double-credit
  const replayRes = await worker.fetch(
    new Request(`https://vyora-b2.workers.dev/v1/payments/webhook/paymob?hmac=${validHmac}`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ obj: paymobTxObj }),
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(replayRes.status, 200);
  const replayJson = await replayRes.json();
  assert.equal(replayJson.alreadyProcessed, true);
  assert.equal(firestoreState.commits.length, 1);
});

test("Stripe & Kashier webhooks verify cryptographic signatures and credit Firestore atomically", async () => {
  const cryptoMod = await import("node:crypto");
  const kv = createMemoryKv();
  const docs = new Map([
    [
      "topup_requests/gw_stripe_1",
      {
        updateTime: "2026-11-26T10:00:00Z",
        fields: {
          userId: { stringValue: "user_bob_002" },
          amountEgp: { doubleValue: 250 },
          amountUsd: { doubleValue: 5.0 },
          pointsRequested: { integerValue: "500" },
          status: { stringValue: "pending" },
        },
      },
    ],
    [
      "topup_requests/gw_kashier_1",
      {
        updateTime: "2026-11-26T10:00:00Z",
        fields: {
          userId: { stringValue: "user_bob_002" },
          amountEgp: { doubleValue: 100 },
          amountUsd: { doubleValue: 2.0 },
          pointsRequested: { integerValue: "200" },
          status: { stringValue: "pending" },
        },
      },
    ],
  ]);

  const worker = createWorkerHandler({
    nowMs: 1_750_000_000_000,
    firestoreAccessTokenOverride: "mock_tok",
    fetcher: async (url, init) => {
      if (String(url).endsWith(":commit")) {
        const body = JSON.parse(init.body);
        for (const w of body.writes) {
          const rel = w.update.name.split("/documents/")[1];
          docs.set(rel, { updateTime: "2026-11-26T10:05:00Z", fields: w.update.fields });
        }
        return new Response(JSON.stringify({ writeResults: [] }), { status: 200 });
      }
      const rel = decodeURIComponent(String(url).split("/documents/")[1]);
      const found = docs.get(rel);
      if (!found) return new Response("{}", { status: 404 });
      return new Response(JSON.stringify({ name: rel, ...found }), { status: 200 });
    },
  });

  const saJson = JSON.stringify({
    client_email: "sa@tikto-514706-13d4b.iam.gserviceaccount.com",
    private_key: "-----BEGIN PRIVATE KEY-----\nTEST\n-----END PRIVATE KEY-----",
  });

  // 1. Stripe
  const stripeEnv = baseB2Env(kv, {
    GOOGLE_SERVICE_ACCOUNT_JSON: saJson,
    STRIPE_SECRET_KEY: "sk_test_123",
    STRIPE_WEBHOOK_SECRET: "whsec_test_abc",
  });
  const stripeBody = JSON.stringify({
    type: "checkout.session.completed",
    data: {
      object: {
        id: "cs_test_1",
        payment_intent: "pi_123",
        payment_status: "paid",
        client_reference_id: "gw_stripe_1",
      },
    },
  });
  const ts = 1_750_000_000;
  const v1 = cryptoMod.createHmac("sha256", "whsec_test_abc").update(`${ts}.${stripeBody}`).digest("hex");
  const stripeRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/payments/webhook/stripe", {
      method: "POST",
      headers: { "Content-Type": "application/json", "stripe-signature": `t=${ts},v1=${v1}` },
      body: stripeBody,
    }),
    stripeEnv,
    { waitUntil() {} }
  );
  assert.equal(stripeRes.status, 200);
  const stripeJson = await stripeRes.json();
  assert.equal(stripeJson.pointsCredited, 500);

  // 2. Kashier
  const kashierEnv = baseB2Env(kv, {
    GOOGLE_SERVICE_ACCOUNT_JSON: saJson,
    KASHIER_MERCHANT_ID: "MID-123",
    KASHIER_SECRET_KEY: "kashier_secret_key",
  });
  const kashierPayload = {
    data: {
      merchantOrderId: "gw_kashier_1",
      transactionId: "TX-KASH-88",
      amount: "100.00",
      currency: "EGP",
      status: "SUCCESS",
      signatureKeys: ["amount", "currency", "merchantOrderId", "status", "transactionId"],
    },
  };
  const kSignStr = "amount=100.00&currency=EGP&merchantOrderId=gw_kashier_1&status=SUCCESS&transactionId=TX-KASH-88";
  const kSig = cryptoMod.createHmac("sha256", "kashier_secret_key").update(kSignStr).digest("hex");
  const kashierRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/payments/webhook/kashier", {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-kashier-signature": kSig },
      body: JSON.stringify(kashierPayload),
    }),
    kashierEnv,
    { waitUntil() {} }
  );
  assert.equal(kashierRes.status, 200);
  const kashierJson = await kashierRes.json();
  assert.equal(kashierJson.newBalancePoints, 700);
});

test("serves /watch video web watch landing page with HTML5 player, XSS escaping, deep link, and dynamic APK download URL", async () => {
  const kv = createMemoryKv();
  await kv.put("config:apk_download_url", "https://cdn.example.com/vyora-release.apk");
  const worker = createWorkerHandler({ nowMs: 1_750_000_000_000 });
  const env = baseB2Env(kv);

  const watchUrl =
    "https://vyora-b2.workers.dev/watch" +
    "?vid=vid_99" +
    "&v=" + encodeURIComponent("https://cdn.example.com/clip99.mp4") +
    "&p=" + encodeURIComponent("https://cdn.example.com/thumb99.jpg") +
    "&u=" + encodeURIComponent("omran_tv") +
    "&t=" + encodeURIComponent('<script>alert(1)</script>Great Clip');

  const res = await worker.fetch(new Request(watchUrl), env, { waitUntil() {} });
  assert.equal(res.status, 200);
  assert.match(res.headers.get("Content-Type") || "", /^text\/html/i);
  const html = await res.text();
  assert.match(html, /<video[^>]+src="https:\/\/cdn\.example\.com\/clip99\.mp4"/);
  assert.match(html, /poster="https:\/\/cdn\.example\.com\/thumb99\.jpg"/);
  assert.match(html, /@omran_tv/);
  assert.match(html, /https:\/\/cdn\.example\.com\/vyora-release\.apk/);
  assert.match(html, /vyora:\/\/watch\?vid=vid_99/);
  assert.equal(html.includes("<script>alert(1)</script>"), false);
  assert.equal(html.includes("&lt;script&gt;alert(1)&lt;/script&gt;"), true);

  // Rejects non-HTTPS javascript: URI injection in video source
  const xssVideoRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/watch?vid=v1&v=" + encodeURIComponent("javascript:alert(1)")),
    env,
    { waitUntil() {} }
  );
  assert.equal(xssVideoRes.status, 200);
  const xssHtml = await xssVideoRes.text();
  assert.equal(xssHtml.includes("javascript:alert"), false);
});

test("VYORA backup proxy injects X-VYORA-API-Key server-side for small uploads, chunked uploads, 206 CDN, real health & ownership", async () => {
  const kv = createMemoryKv();
  const seenUpstream = [];
  const sessions = new Map();
  const filesDb = new Map();

  const worker = createWorkerHandler({
    nowMs: 1_750_000_000_000,
    verifySignatureOverride: async () => true,
    fetcher: async (url, init) => {
      const u = new URL(String(url));
      const headers = new Headers(init?.headers || {});
      seenUpstream.push({
        method: init?.method || "GET",
        path: u.pathname,
        apiKey: headers.get("X-VYORA-API-Key"),
        chunkIndex: headers.get("x-chunk-index"),
        chunkOffset: headers.get("x-chunk-offset"),
        range: headers.get("Range"),
      });
      if (headers.get("X-VYORA-API-Key") !== "secret_backup_key_only_on_server") {
        return new Response(JSON.stringify({ error: "Unauthorized" }), { status: 401 });
      }
      if (init?.method === "POST" && u.pathname === "/api/worker/upload") {
        const fileId = "f_img_1";
        filesDb.set(fileId, {
          fileId,
          filename: "avatar.jpg",
          mimeType: "image/jpeg",
          size: 11,
          category: "avatar",
          visibility: "public",
          ownerId: "user_alice_001",
          bytes: Buffer.from("JPEG_BINARY"),
        });
        return new Response(
          JSON.stringify({ ok: true, fileId, filename: "avatar.jpg", cdnUrl: "https://backup.run.app/cdn/f_img_1/avatar.jpg" }),
          { status: 201, headers: { "Content-Type": "application/json" } }
        );
      }
      if (init?.method === "POST" && u.pathname === "/api/uploads/init") {
        const body = JSON.parse(init.body);
        const sid = "sess_001";
        sessions.set(sid, { ...body, receivedChunks: [], receivedBytes: 0, buffers: [] });
        return new Response(JSON.stringify({ sessionId: sid, uploadedBytes: 0, nextChunkIndex: 0 }), {
          status: 201,
          headers: { "Content-Type": "application/json" },
        });
      }
      if (init?.method === "GET" && u.pathname === "/api/uploads/sess_001") {
        const s = sessions.get("sess_001");
        return new Response(
          JSON.stringify({ sessionId: "sess_001", uploadedBytes: s.receivedBytes, uploadedChunks: s.receivedChunks }),
          { status: 200, headers: { "Content-Type": "application/json" } }
        );
      }
      if (init?.method === "PATCH" && u.pathname === "/api/uploads/sess_001") {
        const s = sessions.get("sess_001");
        const buf = Buffer.from(await new Response(init.body).arrayBuffer());
        const idx = Number(headers.get("x-chunk-index"));
        s.receivedChunks.push(idx);
        s.buffers[idx] = buf;
        s.receivedBytes += buf.length;
        return new Response(JSON.stringify({ ok: true, chunkIndex: idx, receivedBytes: s.receivedBytes }), {
          status: 200,
          headers: { "Content-Type": "application/json" },
        });
      }
      if (init?.method === "POST" && u.pathname === "/api/uploads/sess_001/complete") {
        const s = sessions.get("sess_001");
        const merged = Buffer.concat(s.buffers);
        const fileId = "f_vid_1";
        filesDb.set(fileId, {
          fileId,
          filename: s.filename,
          mimeType: s.mimeType,
          size: merged.length,
          category: s.category,
          visibility: s.visibility,
          ownerId: s.ownerId,
          bytes: merged,
        });
        return new Response(
          JSON.stringify({
            ok: true,
            fileId,
            filename: s.filename,
            size: merged.length,
            cdnUrl: `https://backup.run.app/cdn/${fileId}/${s.filename}`,
          }),
          { status: 200, headers: { "Content-Type": "application/json" } }
        );
      }
      if (init?.method === "GET" && u.pathname === "/api/files") {
        const items = [...filesDb.values()].map(({ bytes, ...meta }) => meta);
        return new Response(
          JSON.stringify({
            files: items,
            capacityBytes: 10_000_000_000,
            usedBytes: items.reduce((a, b) => a + b.size, 0),
          }),
          { status: 200, headers: { "Content-Type": "application/json" } }
        );
      }
      if (init?.method === "GET" && u.pathname.startsWith("/cdn/f_vid_1/")) {
        const f = filesDb.get("f_vid_1");
        const r = headers.get("Range");
        if (r === "bytes=2-5") {
          return new Response(f.bytes.slice(2, 6), {
            status: 206,
            headers: {
              "Content-Type": "video/mp4",
              "Content-Range": `bytes 2-5/${f.bytes.length}`,
              "Content-Length": "4",
            },
          });
        }
        return new Response(f.bytes, { status: 200, headers: { "Content-Type": "video/mp4" } });
      }
      if (init?.method === "DELETE" && u.pathname.startsWith("/api/files/")) {
        const fid = u.pathname.split("/").pop();
        filesDb.delete(fid);
        return new Response(JSON.stringify({ ok: true, deleted: fid }), { status: 200 });
      }
      return new Response("Not Found", { status: 404 });
    },
  });

  const backupEnv = baseB2Env(kv, {
    VYORA_BACKUP_BASE_URL: "https://backup.run.app",
    VYORA_BACKUP_API_KEY: "secret_backup_key_only_on_server",
  });

  const aliceToken = buildTestJwt({ sub: "user_alice_001", email: "alice@example.com", email_verified: true });
  const bobToken = buildTestJwt({ sub: "user_bob_002", email: "bob@example.com", email_verified: true });
  const adminToken = buildTestJwt({ sub: "admin_1", email: "omranyehya210@gmail.com", email_verified: true });

  // Reject missing secret cleanly
  const noSecretRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/backup-storage/health", {
      headers: { Authorization: `Bearer ${aliceToken}` },
    }),
    baseB2Env(kv, { VYORA_BACKUP_BASE_URL: "https://backup.run.app" }),
    { waitUntil() {} }
  );
  assert.equal(noSecretRes.status, 503);

  // Small multipart upload
  const form = new FormData();
  form.append("file", new Blob(["JPEG_BINARY"], { type: "image/jpeg" }), "avatar.jpg");
  form.append("category", "avatar");
  const smallRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/backup-storage/worker/upload", {
      method: "POST",
      headers: { Authorization: `Bearer ${aliceToken}` },
      body: form,
    }),
    backupEnv,
    { waitUntil() {} }
  );
  assert.equal(smallRes.status, 201);
  const smallJson = await smallRes.json();
  assert.equal(smallJson.fileId, "f_img_1");
  assert.equal(smallJson.cdnUrl, "https://vyora-b2.workers.dev/v1/backup-storage/cdn/f_img_1/avatar.jpg");

  // Chunked upload: init (even if client passes spoofed ownerId, Worker enforces authUser.uid)
  const initRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/backup-storage/uploads/init", {
      method: "POST",
      headers: { Authorization: `Bearer ${aliceToken}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        filename: "clip.mp4",
        mimeType: "video/mp4",
        size: 10,
        category: "video",
        visibility: "public",
        ownerId: "spoofed_uid",
        chunkSize: 65536,
      }),
    }),
    backupEnv,
    { waitUntil() {} }
  );
  assert.equal(initRes.status, 201);

  const patch0 = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/backup-storage/uploads/sess_001", {
      method: "PATCH",
      headers: {
        Authorization: `Bearer ${aliceToken}`,
        "x-chunk-index": "0",
        "x-chunk-offset": "0",
      },
      body: "01234",
    }),
    backupEnv,
    { waitUntil() {} }
  );
  assert.equal(patch0.status, 200);

  const statusRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/backup-storage/uploads/sess_001", {
      headers: { Authorization: `Bearer ${aliceToken}` },
    }),
    backupEnv,
    { waitUntil() {} }
  );
  const statusJson = await statusRes.json();
  assert.equal(statusJson.uploadedBytes, 5);

  const patch1 = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/backup-storage/uploads/sess_001", {
      method: "PATCH",
      headers: {
        Authorization: `Bearer ${aliceToken}`,
        "x-chunk-index": "1",
        "x-chunk-offset": "5",
      },
      body: "56789",
    }),
    backupEnv,
    { waitUntil() {} }
  );
  assert.equal(patch1.status, 200);

  const completeRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/backup-storage/uploads/sess_001/complete", {
      method: "POST",
      headers: { Authorization: `Bearer ${aliceToken}` },
    }),
    backupEnv,
    { waitUntil() {} }
  );
  assert.equal(completeRes.status, 200);
  const completeJson = await completeRes.json();
  assert.equal(completeJson.fileId, "f_vid_1");

  // CDN Range 206 playback
  const cdnRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/backup-storage/cdn/f_vid_1/clip.mp4", {
      headers: { Range: "bytes=2-5" },
    }),
    backupEnv,
    { waitUntil() {} }
  );
  assert.equal(cdnRes.status, 206);
  assert.equal(await cdnRes.text(), "2345");

  // Real health check
  const healthRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/backup-storage/health", {
      headers: { Authorization: `Bearer ${adminToken}` },
    }),
    backupEnv,
    { waitUntil() {} }
  );
  const healthJson = await healthRes.json();
  assert.equal(healthJson.reachable, true);
  assert.equal(healthJson.filesCount, 2);
  assert.equal(healthJson.usedBytes, 21);
  assert.equal(healthJson.capacityBytes, 10_000_000_000);
  assert.equal(healthJson.remainingBytes, 10_000_000_000 - 21);

  // Ownership check: Bob sees 0 files and cannot delete Alice's file
  const bobListRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/backup-storage/files", {
      headers: { Authorization: `Bearer ${bobToken}` },
    }),
    backupEnv,
    { waitUntil() {} }
  );
  const bobListJson = await bobListRes.json();
  assert.equal(bobListJson.files.length, 0);

  const bobDelRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/backup-storage/files/f_vid_1", {
      method: "DELETE",
      headers: { Authorization: `Bearer ${bobToken}` },
    }),
    backupEnv,
    { waitUntil() {} }
  );
  assert.equal(bobDelRes.status, 403);

  // Alice deletes her file cleanly
  const aliceDelRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/backup-storage/files/f_vid_1", {
      method: "DELETE",
      headers: { Authorization: `Bearer ${aliceToken}` },
    }),
    backupEnv,
    { waitUntil() {} }
  );
  assert.equal(aliceDelRes.status, 200);
  assert.ok(seenUpstream.every((x) => x.apiKey === "secret_backup_key_only_on_server"));
});

test("serves /v1/app/version-check API endpoint comparing device download URL vs dashboard URL with show/hide & mandatory policy", async () => {
  const kv = createMemoryKv();
  const worker = createWorkerHandler({
    nowMs: 1_750_000_000_000,
    verifySignatureOverride: async () => true,
  });

  const adminToken = buildTestJwt({
    email: "mahmoudomran324@gmail.com",
    email_verified: true,
  });

  const env = baseB2Env(kv);

  // 1. Initial check when device uses default APK URL and KV has no custom URL -> up_to_date
  const initRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/app/version-check"),
    env,
    { waitUntil() {} }
  );
  assert.equal(initRes.status, 200);
  const initJson = await initRes.json();
  assert.equal(initJson.ok, true);
  assert.equal(initJson.update_required, false);
  assert.equal(initJson.policy, "up_to_date");

  // 2. Admin saves new download URL with prompt_enabled=true and force_mandatory=false (optional)
  const setRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/admin/app-version", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${adminToken}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        apk_download_url: "https://example.com/vyora_v2_5.apk",
        force_mandatory: false,
        update_message: "تحسينات جديدة وسرعة فائقة",
        prompt_enabled: true,
      }),
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(setRes.status, 200);
  const setJson = await setRes.json();
  assert.equal(setJson.downloadUrl, "https://example.com/vyora_v2_5.apk");

  // 3. User with older device URL gets optional update (Skip allowed)
  const oldDeviceRes = await worker.fetch(
    new Request(
      "https://vyora-b2.workers.dev/v1/app/version-check?current_download_url=" +
        encodeURIComponent("https://example.com/vyora_v1_0.apk")
    ),
    env,
    { waitUntil() {} }
  );
  assert.equal(oldDeviceRes.status, 200);
  const oldDeviceJson = await oldDeviceRes.json();
  assert.equal(oldDeviceJson.ok, true);
  assert.equal(oldDeviceJson.url_changed, true);
  assert.equal(oldDeviceJson.update_required, true);
  assert.equal(oldDeviceJson.is_mandatory, false);
  assert.equal(oldDeviceJson.policy, "optional");
  assert.equal(oldDeviceJson.download_url, "https://example.com/vyora_v2_5.apk");

  // 4. User whose device already matches the dashboard URL (even with trailing slash / host case diff) -> up_to_date!
  const matchedDeviceRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/app/version-check", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        current_download_url: "https://EXAMPLE.com/vyora_v2_5.apk/",
      }),
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(matchedDeviceRes.status, 200);
  const matchedDeviceJson = await matchedDeviceRes.json();
  assert.equal(matchedDeviceJson.url_changed, false);
  assert.equal(matchedDeviceJson.update_required, false);
  assert.equal(matchedDeviceJson.is_mandatory, false);
  assert.equal(matchedDeviceJson.policy, "up_to_date");

  // 5. Admin enables force_mandatory=true -> old device URL now receives mandatory update!
  await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/admin/app-version", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${adminToken}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        apk_download_url: "https://example.com/vyora_v2_5.apk",
        force_mandatory: true,
        prompt_enabled: true,
      }),
    }),
    env,
    { waitUntil() {} }
  );

  const forcedRes = await worker.fetch(
    new Request(
      "https://vyora-b2.workers.dev/v1/app/version-check?current_download_url=" +
        encodeURIComponent("https://example.com/vyora_v1_0.apk")
    ),
    env,
    { waitUntil() {} }
  );
  const forcedJson = await forcedRes.json();
  assert.equal(forcedJson.update_required, true);
  assert.equal(forcedJson.is_mandatory, true);
  assert.equal(forcedJson.policy, "mandatory");
  assert.equal(forcedJson.kv_configured, true);

  // 6. Admin disables prompt_enabled=false -> message hidden even though URLs differ
  await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/admin/app-version", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${adminToken}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        apk_download_url: "https://example.com/vyora_v2_5.apk",
        force_mandatory: true,
        prompt_enabled: false,
      }),
    }),
    env,
    { waitUntil() {} }
  );

  const hiddenRes = await worker.fetch(
    new Request(
      "https://vyora-b2.workers.dev/v1/app/version-check?current_download_url=" +
        encodeURIComponent("https://example.com/vyora_v1_0.apk")
    ),
    env,
    { waitUntil() {} }
  );
  const hiddenJson = await hiddenRes.json();
  assert.equal(hiddenJson.url_changed, true);
  assert.equal(hiddenJson.prompt_enabled, false);
  assert.equal(hiddenJson.update_required, false);
  assert.equal(hiddenJson.is_mandatory, false);
  assert.equal(hiddenJson.policy, "up_to_date");

  // 7. Admin sets min_supported_version=1.5 with force_mandatory=true
  await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/admin/app-version", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${adminToken}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        apk_download_url: "https://example.com/vyora_v2_5.apk",
        min_supported_version: "1.5",
        latest_version: "2.5",
        force_mandatory: true,
        prompt_enabled: true,
      }),
    }),
    env,
    { waitUntil() {} }
  );

  // Client on version 1.9 (higher than min_supported 1.5) -> optional update (is_mandatory: false)
  const user19Res = await worker.fetch(
    new Request(
      "https://vyora-b2.workers.dev/v1/app/version-check?current_download_url=" +
        encodeURIComponent("https://example.com/vyora_v1_0.apk") +
        "&current_version=1.9"
    ),
    env,
    { waitUntil() {} }
  );
  const user19Json = await user19Res.json();
  assert.equal(user19Json.update_required, true);
  assert.equal(user19Json.is_mandatory, false);
  assert.equal(user19Json.policy, "optional");

  // Client on version 1.2 (lower than min_supported 1.5) -> mandatory update (is_mandatory: true)
  const user12Res = await worker.fetch(
    new Request(
      "https://vyora-b2.workers.dev/v1/app/version-check?current_download_url=" +
        encodeURIComponent("https://example.com/vyora_v1_0.apk") +
        "&current_version=1.2"
    ),
    env,
    { waitUntil() {} }
  );
  const user12Json = await user12Res.json();
  assert.equal(user12Json.update_required, true);
  assert.equal(user12Json.is_mandatory, true);
  assert.equal(user12Json.policy, "mandatory");

  // 8. Client with IDENTICAL download URL but lower app version -> still gets update_required=true; equal version -> false
  const sameUrlOldVerRes = await worker.fetch(
    new Request(
      "https://vyora-b2.workers.dev/v1/app/version-check?current_download_url=" +
        encodeURIComponent("https://example.com/vyora_v2_5.apk") +
        "&current_version=2.0"
    ),
    env,
    { waitUntil() {} }
  );
  const sameUrlOldVerJson = await sameUrlOldVerRes.json();
  assert.equal(sameUrlOldVerJson.url_changed, false);
  assert.equal(sameUrlOldVerJson.update_required, true);
  assert.equal(sameUrlOldVerJson.is_mandatory, false);

  const sameUrlMatchedVerRes = await worker.fetch(
    new Request(
      "https://vyora-b2.workers.dev/v1/app/version-check?current_download_url=" +
        encodeURIComponent("https://example.com/vyora_v1_0.apk") +
        "&current_version=2.5"
    ),
    env,
    { waitUntil() {} }
  );
  const sameUrlMatchedVerJson = await sameUrlMatchedVerRes.json();
  assert.equal(sameUrlMatchedVerJson.update_required, false);
  assert.equal(sameUrlMatchedVerJson.policy, "up_to_date");
});

test("VYORA backup proxy supports multiple isolated encrypted pools in KV while preserving legacy pool", async () => {
  const kv = createMemoryKv();
  const seenCalls = [];
  const nodeFiles = {
    alpha: new Map(),
    beta: new Map(),
    legacy: new Map(),
  };

  const worker = createWorkerHandler({
    nowMs: 1_750_000_000_000,
    verifySignatureOverride: async () => true,
    fetcher: async (url, init) => {
      const u = new URL(String(url));
      const headers = new Headers(init?.headers || {});
      const apiKey = headers.get("X-VYORA-API-Key");
      seenCalls.push({ host: u.host, path: u.pathname, query: u.search, method: init?.method || "GET", apiKey });

      let node = null;
      if (u.host === "alpha.vyora-node.example" && apiKey === "key_alpha_secret_1234") node = "alpha";
      else if (u.host === "beta.vyora-node.example" && apiKey === "key_beta_secret_5678") node = "beta";
      else if (u.host === "legacy.vyora-node.example" && apiKey === "legacy_env_key_9999") node = "legacy";
      else {
        return new Response(JSON.stringify({ error: "Unauthorized node key" }), { status: 401 });
      }

      if ((init?.method || "GET") === "POST" && u.pathname === "/api/worker/upload") {
        const fid = `f_${node}_${nodeFiles[node].size + 1}`;
        const data = Buffer.from(`PAYLOAD_${node.toUpperCase()}`);
        nodeFiles[node].set(fid, { fileId: fid, filename: "clip.mp4", size: data.length, ownerId: "user_1", bytes: data });
        return new Response(
          JSON.stringify({ ok: true, fileId: fid, filename: "clip.mp4", cdnUrl: `https://${u.host}/cdn/${fid}/clip.mp4` }),
          { status: 201, headers: { "Content-Type": "application/json" } }
        );
      }

      if ((init?.method || "GET") === "GET" && u.pathname === "/api/files") {
        const items = [...nodeFiles[node].values()].map(({ bytes, ...meta }) => meta);
        return new Response(
          JSON.stringify({ files: items, capacityBytes: 5_000_000_000, usedBytes: items.reduce((a, b) => a + b.size, 0) }),
          { status: 200, headers: { "Content-Type": "application/json" } }
        );
      }

      if ((init?.method || "GET") === "GET" && u.pathname.startsWith("/cdn/")) {
        const fid = u.pathname.split("/")[2];
        const f = nodeFiles[node].get(fid);
        if (!f) return new Response("Not Found", { status: 404 });
        const range = headers.get("Range");
        if (range === "bytes=0-6") {
          return new Response(f.bytes.slice(0, 7), {
            status: 206,
            headers: {
              "Content-Type": "video/mp4",
              "Content-Range": `bytes 0-6/${f.bytes.length}`,
            },
          });
        }
        return new Response(f.bytes, { status: 200, headers: { "Content-Type": "video/mp4" } });
      }

      if (init?.method === "DELETE" && u.pathname.startsWith("/api/files/")) {
        const fid = u.pathname.split("/").pop();
        nodeFiles[node].delete(fid);
        return new Response(JSON.stringify({ ok: true, deleted: fid }), { status: 200 });
      }

      return new Response("Not Found", { status: 404 });
    },
  });

  const env = baseB2Env(kv, {
    VYORA_BACKUP_BASE_URL: "https://legacy.vyora-node.example",
    VYORA_BACKUP_API_KEY: "legacy_env_key_9999",
  });
  const adminToken = buildTestJwt({ sub: "admin_1", email: "omranyehya210@gmail.com", email_verified: true });
  const userToken = buildTestJwt({ sub: "user_1", email: "u1@example.com", email_verified: true });

  // Non-admin blocked from writing pool credentials
  const nonAdminSave = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/admin/backup-pools", {
      method: "POST",
      headers: { Authorization: `Bearer ${userToken}`, "Content-Type": "application/json" },
      body: JSON.stringify({ poolId: "pool_alpha", serviceUrl: "https://alpha.vyora-node.example", apiKey: "key_alpha_secret_1234" }),
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(nonAdminSave.status, 403);

  // SSRF protection rejects http:// and private/loopback IPs
  for (const badUrl of ["http://alpha.vyora-node.example", "https://127.0.0.1:8080", "https://169.254.169.254"]) {
    const ssrfRes = await worker.fetch(
      new Request("https://vyora-b2.workers.dev/v1/admin/backup-pools", {
        method: "POST",
        headers: { Authorization: `Bearer ${adminToken}`, "Content-Type": "application/json" },
        body: JSON.stringify({ poolId: "pool_bad", serviceUrl: badUrl, apiKey: "key_alpha_secret_1234" }),
      }),
      env,
      { waitUntil() {} }
    );
    assert.equal(ssrfRes.status, 400);
  }

  // Register pool_alpha and pool_beta encrypted in KV
  const saveAlpha = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/admin/backup-pools", {
      method: "POST",
      headers: { Authorization: `Bearer ${adminToken}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        poolId: "pool_alpha",
        serviceUrl: "https://alpha.vyora-node.example",
        apiKey: "key_alpha_secret_1234",
      }),
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(saveAlpha.status, 200);
  const saveAlphaJson = await saveAlpha.json();
  assert.equal(saveAlphaJson.credentialsEncrypted, true);
  assert.equal(JSON.stringify(saveAlphaJson).includes("key_alpha_secret_1234"), false);
  assert.equal(JSON.stringify(saveAlphaJson).includes("https://alpha.vyora-node.example"), false);

  const saveBeta = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/admin/backup-pools", {
      method: "POST",
      headers: { Authorization: `Bearer ${adminToken}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        poolId: "pool_beta",
        serviceUrl: "https://beta.vyora-node.example",
        apiKey: "key_beta_secret_5678",
      }),
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(saveBeta.status, 200);

  // Confirm raw KV values are encrypted with enc_v1: and never contain plaintext secrets
  const rawKvAlpha = await kv.get("backup_pool:pool_alpha", { type: "json" });
  assert.ok(rawKvAlpha?.encryptedServiceUrl?.startsWith("enc_v1:"));
  assert.ok(rawKvAlpha?.encryptedApiKey?.startsWith("enc_v1:"));
  assert.equal(JSON.stringify(rawKvAlpha).includes("key_alpha_secret_1234"), false);
  assert.equal(JSON.stringify(rawKvAlpha).includes("alpha.vyora-node.example"), false);

  // Upload to pool_alpha and verify pool-scoped CDN + health + 206 playback
  const alphaForm = new FormData();
  alphaForm.append("file", new Blob(["alpha"], { type: "video/mp4" }), "clip.mp4");
  const upAlpha = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/backup-storage/worker/upload?poolId=pool_alpha&customPool=1", {
      method: "POST",
      headers: { Authorization: `Bearer ${userToken}` },
      body: alphaForm,
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(upAlpha.status, 201);
  const upAlphaJson = await upAlpha.json();
  assert.equal(upAlphaJson.cdnUrl, "https://vyora-b2.workers.dev/v1/backup-storage/cdn/p/pool_alpha/f_alpha_1/clip.mp4");

  // Upload to pool_beta via X-VYORA-Pool-Id header
  const betaForm = new FormData();
  betaForm.append("file", new Blob(["beta"], { type: "video/mp4" }), "clip.mp4");
  const upBeta = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/backup-storage/worker/upload", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${userToken}`,
        "X-VYORA-Pool-Id": "pool_beta",
        "X-VYORA-Custom-Pool": "1",
      },
      body: betaForm,
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(upBeta.status, 201);
  const upBetaJson = await upBeta.json();
  assert.equal(upBetaJson.cdnUrl, "https://vyora-b2.workers.dev/v1/backup-storage/cdn/p/pool_beta/f_beta_1/clip.mp4");

  // Upload to legacy backup pool (no poolId) still works untouched
  const legacyForm = new FormData();
  legacyForm.append("file", new Blob(["legacy"], { type: "video/mp4" }), "clip.mp4");
  const upLegacy = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/backup-storage/worker/upload", {
      method: "POST",
      headers: { Authorization: `Bearer ${userToken}` },
      body: legacyForm,
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(upLegacy.status, 201);
  const upLegacyJson = await upLegacy.json();
  assert.equal(upLegacyJson.cdnUrl, "https://vyora-b2.workers.dev/v1/backup-storage/cdn/f_legacy_1/clip.mp4");

  // Verify CDN 206 playback hits each isolated node cleanly
  const cdnAlpha = await worker.fetch(
    new Request(upAlphaJson.cdnUrl, { headers: { Range: "bytes=0-6" } }),
    env,
    { waitUntil() {} }
  );
  assert.equal(cdnAlpha.status, 206);
  assert.equal(await cdnAlpha.text(), "PAYLOAD");

  const cdnBeta = await worker.fetch(
    new Request(upBetaJson.cdnUrl, { headers: { Range: "bytes=0-6" } }),
    env,
    { waitUntil() {} }
  );
  assert.equal(cdnBeta.status, 206);

  // Health checks target each node separately
  const hAlpha = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/backup-storage/health?poolId=pool_alpha&customPool=1", {
      headers: { Authorization: `Bearer ${adminToken}` },
    }),
    env,
    { waitUntil() {} }
  );
  const hAlphaJson = await hAlpha.json();
  assert.equal(hAlphaJson.reachable, true);
  assert.equal(hAlphaJson.filesCount, 1);

  // Confirm internal poolId/customPool params were stripped before calling upstream
  assert.ok(seenCalls.every((c) => !c.query.includes("poolId") && !c.query.includes("customPool")));

  // Edit pool_alpha keeping existing encrypted apiKey when securityKey omitted
  const editAlpha = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/admin/backup-pools", {
      method: "POST",
      headers: { Authorization: `Bearer ${adminToken}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        poolId: "pool_alpha",
        serviceUrl: "https://alpha.vyora-node.example",
      }),
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(editAlpha.status, 200);

  // Delete pool_beta from KV and ensure custom pool request returns 404 while legacy still succeeds
  const delBeta = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/admin/backup-pools/pool_beta", {
      method: "DELETE",
      headers: { Authorization: `Bearer ${adminToken}` },
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(delBeta.status, 200);

  const deletedPoolHealth = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/backup-storage/health?poolId=pool_beta&customPool=1", {
      headers: { Authorization: `Bearer ${adminToken}` },
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(deletedPoolHealth.status, 404);
});

test("upload, chunk, files, health, and CDN proxy endpoints strictly reject HTTP 200 HTML & auth redirects with valid JSON", async () => {
  const kv = createMemoryKv();
  let mode = "html200";
  const worker = createWorkerHandler({
    nowMs: 1_750_000_000_000,
    verifySignatureOverride: async () => true,
    fetcher: async (url) => {
      const u = new URL(String(url));
      if (mode === "redirect302") {
        return new Response("", {
          status: 302,
          headers: { Location: "https://accounts.google.com/v3/signin?continue=https://backup.run.app" },
        });
      }
      if (mode === "health_fallback" && u.pathname === "/api/files") {
        return new Response("<!doctype html><html><body>SPA</body></html>", {
          status: 200,
          headers: { "Content-Type": "text/html; charset=utf-8" },
        });
      }
      if (mode === "health_fallback" && u.pathname === "/api/health") {
        return new Response(JSON.stringify({ ok: true, usedBytes: 120, filesCount: 3 }), {
          status: 200,
          headers: { "Content-Type": "application/json" },
        });
      }
      if (mode === "missing_fields_json") {
        return new Response(JSON.stringify({ ok: true, message: "unexpected empty payload" }), {
          status: 200,
          headers: { "Content-Type": "application/json" },
        });
      }
      return new Response("<!doctype html><html><head><title>App</title></head><body>SPA</body></html>", {
        status: 200,
        headers: { "Content-Type": "text/html; charset=utf-8" },
      });
    },
  });

  const env = baseB2Env(kv, {
    VYORA_BACKUP_BASE_URL: "https://backup.run.app",
    VYORA_BACKUP_API_KEY: "secret_backup_key_only_on_server",
  });
  const userToken = buildTestJwt({ sub: "user_alice_001", email: "alice@example.com", email_verified: true });
  const adminToken = buildTestJwt({ sub: "admin_1", email: "omranyehya210@gmail.com", email_verified: true });

  // 1. Multipart upload receiving HTTP 200 HTML must return 502 JSON error, NEVER { ok: true }
  const form = new FormData();
  form.append("file", new Blob(["JPEG_BINARY"], { type: "image/jpeg" }), "avatar.jpg");
  const upHtmlRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/backup-storage/worker/upload", {
      method: "POST",
      headers: { Authorization: `Bearer ${userToken}` },
      body: form,
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(upHtmlRes.status, 502);
  assert.match(upHtmlRes.headers.get("Content-Type") || "", /^application\/json/i);
  const upHtmlJson = await upHtmlRes.json();
  assert.equal(upHtmlJson.ok, false);
  assert.equal(upHtmlJson.code, "UPSTREAM_RETURNED_HTML");

  // 2. Chunked init, chunk patch, and complete receiving HTTP 200 HTML must return 502 JSON error
  const initHtmlRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/backup-storage/uploads/init", {
      method: "POST",
      headers: { Authorization: `Bearer ${userToken}`, "Content-Type": "application/json" },
      body: JSON.stringify({ filename: "clip.mp4", size: 100 }),
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(initHtmlRes.status, 502);
  assert.equal((await initHtmlRes.json()).code, "UPSTREAM_RETURNED_HTML");

  const patchHtmlRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/backup-storage/uploads/sess_html", {
      method: "PATCH",
      headers: {
        Authorization: `Bearer ${userToken}`,
        "x-chunk-index": "0",
        "x-chunk-offset": "0",
      },
      body: "01234",
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(patchHtmlRes.status, 502);
  assert.equal((await patchHtmlRes.json()).code, "UPSTREAM_RETURNED_HTML");

  const completeHtmlRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/backup-storage/uploads/sess_html/complete", {
      method: "POST",
      headers: { Authorization: `Bearer ${userToken}` },
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(completeHtmlRes.status, 502);
  assert.equal((await completeHtmlRes.json()).code, "UPSTREAM_RETURNED_HTML");

  // 3. Files, health, and CDN receiving HTML must return structured JSON diagnostics
  const filesHtmlRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/backup-storage/files", {
      headers: { Authorization: `Bearer ${adminToken}` },
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(filesHtmlRes.status, 502);
  assert.equal((await filesHtmlRes.json()).code, "UPSTREAM_RETURNED_HTML");

  const healthHtmlRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/backup-storage/health", {
      headers: { Authorization: `Bearer ${adminToken}` },
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(healthHtmlRes.status, 200);
  const healthHtmlJson = await healthHtmlRes.json();
  assert.equal(healthHtmlJson.reachable, false);
  assert.equal(healthHtmlJson.code, "UPSTREAM_RETURNED_HTML");

  const cdnHtmlRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/backup-storage/cdn/f_1/clip.mp4"),
    env,
    { waitUntil() {} }
  );
  assert.equal(cdnHtmlRes.status, 502);
  assert.equal((await cdnHtmlRes.json()).code, "UPSTREAM_RETURNED_HTML");

  // 4. 302 redirect to Google SSO login page is caught cleanly
  mode = "redirect302";
  const form2 = new FormData();
  form2.append("file", new Blob(["JPEG_BINARY"], { type: "image/jpeg" }), "avatar.jpg");
  const redirUpRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/backup-storage/worker/upload", {
      method: "POST",
      headers: { Authorization: `Bearer ${userToken}` },
      body: form2,
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(redirUpRes.status, 502);
  const redirUpJson = await redirUpRes.json();
  assert.equal(redirUpJson.code, "UPSTREAM_AUTH_REDIRECT");
  assert.match(redirUpJson.error, /accounts\.google\.com/i);

  // 5. Missing fileId/cdnUrl in 200 JSON response is rejected with 502
  mode = "missing_fields_json";
  const form3 = new FormData();
  form3.append("file", new Blob(["JPEG_BINARY"], { type: "image/jpeg" }), "avatar.jpg");
  const missingFieldsRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/backup-storage/worker/upload", {
      method: "POST",
      headers: { Authorization: `Bearer ${userToken}` },
      body: form3,
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(missingFieldsRes.status, 502);
  assert.equal((await missingFieldsRes.json()).code, "BACKUP_INVALID_UPLOAD_RESPONSE");

  // 6. Health probe falls back to /api/health if /api/files serves HTML
  mode = "health_fallback";
  const healthOkRes = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/backup-storage/health", {
      headers: { Authorization: `Bearer ${adminToken}` },
    }),
    env,
    { waitUntil() {} }
  );
  const healthOkJson = await healthOkRes.json();
  assert.equal(healthOkJson.reachable, true);
  assert.equal(healthOkJson.filesCount, 3);
});

test("Worker normalizes pasted endpoint suffixes, supports Firestore admins/{uid} permissions, and exposes custom CORS headers", async () => {
  const kv = createMemoryKv();
  const firestoreAdmins = new Map([
    [
      "admins/uid_settings_admin",
      {
        updateTime: "2026-12-06T00:00:00Z",
        fields: {
          role: { stringValue: "moderator" },
          permissions: { arrayValue: { values: [{ stringValue: "settings" }] } },
        },
      },
    ],
    [
      "admins/uid_reports_only",
      {
        updateTime: "2026-12-06T00:00:00Z",
        fields: {
          role: { stringValue: "moderator" },
          permissions: { arrayValue: { values: [{ stringValue: "reports" }] } },
        },
      },
    ],
  ]);

  const worker = createWorkerHandler({
    nowMs: 1_750_000_000_000,
    verifySignatureOverride: async () => true,
    firestoreAccessTokenOverride: "mock_sa_token",
    fetcher: async (url) => {
      const u = String(url);
      if (u.includes("firestore.googleapis.com/v1/")) {
        const rel = decodeURIComponent(u.split("/documents/")[1]);
        const found = firestoreAdmins.get(rel);
        if (!found) return new Response("{}", { status: 404 });
        return new Response(JSON.stringify({ name: rel, ...found }), {
          status: 200,
          headers: { "Content-Type": "application/json" },
        });
      }
      return new Response(JSON.stringify({ files: [], usedBytes: 0 }), {
        status: 200,
        headers: { "Content-Type": "application/json" },
      });
    },
  });

  const saJson = JSON.stringify({
    client_email: "sa@tikto-514706-13d4b.iam.gserviceaccount.com",
    private_key: "-----BEGIN PRIVATE KEY-----\nTEST\n-----END PRIVATE KEY-----",
  });
  const env = baseB2Env(kv, { GOOGLE_SERVICE_ACCOUNT_JSON: saJson });

  // CORS preflight includes custom VYORA headers
  const preflight = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/backup-storage/worker/upload", { method: "OPTIONS" }),
    env,
    { waitUntil() {} }
  );
  assert.equal(preflight.status, 204);
  const allowHeaders = (preflight.headers.get("Access-Control-Allow-Headers") || "").toLowerCase();
  assert.ok(allowHeaders.includes("x-vyora-api-key"));
  assert.ok(allowHeaders.includes("x-vyora-pool-id"));
  assert.ok(allowHeaders.includes("x-vyora-custom-pool"));

  // Moderator without 'settings' permission gets 403
  const reportsToken = buildTestJwt({ sub: "uid_reports_only", email: "mod1@example.com", email_verified: true });
  const denied = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/admin/backup-pools", {
      method: "POST",
      headers: { Authorization: `Bearer ${reportsToken}`, "Content-Type": "application/json" },
      body: JSON.stringify({ poolId: "pool_pasted", serviceUrl: "https://node.vyora.example/api/worker/upload", apiKey: "key_123456" }),
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(denied.status, 403);

  // Admin with 'settings' permission in Firestore succeeds and strips /api/worker/upload suffix cleanly
  const settingsToken = buildTestJwt({ sub: "uid_settings_admin", email: "mod2@example.com", email_verified: true });
  const saved = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/v1/admin/backup-pools", {
      method: "POST",
      headers: { Authorization: `Bearer ${settingsToken}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        poolId: "pool_pasted",
        serviceUrl: "https://node.vyora.example/api/worker/upload?debug=1",
        apiKey: "key_123456",
      }),
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(saved.status, 200);
  const { decryptPoolSecret } = await import("../src/vyoraBackupProxy.mjs");
  const rawKv = await kv.get("backup_pool:pool_pasted", { type: "json" });
  const decryptedUrl = await decryptPoolSecret(env, "pool_pasted", rawKv.encryptedServiceUrl);
  assert.equal(decryptedUrl, "https://node.vyora.example");
});

test("/watch and /invite handle GET and HEAD requests and preserve long video URLs and dl param", async () => {
  const worker = createWorkerHandler();
  const env = { FIREBASE_PROJECT_ID: "tikto-514706-13d4b" };
  const longVideoUrl =
    "https://res.cloudinary.com/demo/video/upload/v1730000000/" +
    "a".repeat(520) +
    ".mp4?token=sig123";
  const customDl = "https://cdn.example.com/releases/VYORA-latest.apk";

  const watchUrl =
    "https://vyora-b2.workers.dev/watch?vid=vid_999&v=" +
    encodeURIComponent(longVideoUrl) +
    "&t=" +
    encodeURIComponent("Sunset Clip") +
    "&u=alice&dl=" +
    encodeURIComponent(customDl);

  const watchGet = await worker.fetch(new Request(watchUrl, { method: "GET" }), env, { waitUntil() {} });
  assert.equal(watchGet.status, 200);
  const watchHtml = await watchGet.text();
  assert.ok(watchHtml.includes("a".repeat(520)));
  assert.ok(watchHtml.includes(customDl));
  assert.ok(watchHtml.includes("vyora://watch?vid=vid_999"));

  const watchHead = await worker.fetch(new Request(watchUrl, { method: "HEAD" }), env, { waitUntil() {} });
  assert.equal(watchHead.status, 200);

  const inviteHead = await worker.fetch(
    new Request("https://vyora-b2.workers.dev/invite?ref=VY12AB34", { method: "HEAD" }),
    env,
    { waitUntil() {} }
  );
  assert.equal(inviteHead.status, 200);
});

test("/channel smart link handles GET and HEAD requests with channel deep link and clipboard fallback token", async () => {
  const worker = createWorkerHandler();
  const env = { FIREBASE_PROJECT_ID: "tikto-514706-13d4b" };
  const channelUrl =
    "https://vyora-b2.workers.dev/channel/vyora-sports-123456?cid=ch_123456&n=" +
    encodeURIComponent("VYORA Sports Live") +
    "&c=sports&dl=" +
    encodeURIComponent("https://cdn.example.com/releases/VYORA-latest.apk");

  const getRes = await worker.fetch(new Request(channelUrl, { method: "GET" }), env, { waitUntil() {} });
  assert.equal(getRes.status, 200);
  const html = await getRes.text();
  assert.ok(html.includes("VYORA Sports Live"));
  assert.ok(html.includes("vyora://channel?cid=ch_123456&amp;slug=vyora-sports-123456"));
  assert.ok(html.includes("vyora-channel:ch_123456"));
  assert.ok(html.includes("https://cdn.example.com/releases/VYORA-latest.apk"));

  const headRes = await worker.fetch(new Request(channelUrl, { method: "HEAD" }), env, { waitUntil() {} });
  assert.equal(headRes.status, 200);
});

test("serves public /, /channels, /tv, case-insensitive /Channel, /.well-known/assetlinks.json without Firebase Bearer auth, while protecting /v1/* APIs (both modular & single-file Worker)", async () => {
  const workers = [
    ["modular", createWorkerHandler()],
    ["single-file", createSingleFileWorkerHandler()],
  ];
  const env = { FIREBASE_PROJECT_ID: "tikto-514706-13d4b" };

  for (const [label, worker] of workers) {
    // 1. /.well-known/assetlinks.json must serve valid Android App Links JSON publicly
    const assetLinksRes = await worker.fetch(
      new Request("https://omranyehya210.workers.dev/.well-known/assetlinks.json"),
      env,
      { waitUntil() {} }
    );
    assert.equal(assetLinksRes.status, 200, `${label}: assetlinks.json status`);
    const assetLinksJson = await assetLinksRes.json();
    assert.equal(assetLinksJson[0].target.package_name, "com.aistudio.vyora.m9x7kp", `${label}: package_name`);
    assert.ok(
      assetLinksJson[0].target.sha256_cert_fingerprints.includes(
        "7D:E0:D7:92:D4:81:17:E1:43:65:F2:C5:37:5A:56:C3:F7:89:7B:CB:8C:CC:65:CC:5F:09:79:A8:B1:E7:1F:AC"
      ),
      `${label}: release sha256`
    );

    // 2. Root landing page / without Authorization header renders VYORA TV Channels hub with intent:// & attempted=1 fallback
    const rootRes = await worker.fetch(
      new Request("https://omranyehya210.workers.dev/"),
      env,
      { waitUntil() {} }
    );
    assert.equal(rootRes.status, 200, `${label}: root / must not return 401`);
    const rootHtml = await rootRes.text();
    assert.match(rootHtml, /vyora:\/\/channels/);
    assert.match(rootHtml, /intent:\/\/channels#Intent;scheme=vyora;package=com\.aistudio\.vyora\.m9x7kp;/);
    assert.match(rootHtml, /attempted=1/);

    // 3. /channels, /tv, and case-insensitive /Channel/... without Authorization return 200 HTML with Android Chrome intent:// auto-launch
    for (const path of ["/channels", "/tv", "/Channel/vyora-news?cid=ch_news_1"]) {
      const res = await worker.fetch(
        new Request(`https://omranyehya210.workers.dev${path}`),
        env,
        { waitUntil() {} }
      );
      assert.equal(res.status, 200, `${label}: ${path} status`);
      const html = await res.text();
      assert.equal(html.includes("Missing Bearer Firebase ID token"), false, `${label}: ${path} leaked 401`);
      assert.match(html, /intent:\/\//, `${label}: ${path} missing intent://`);
    }

    // 4. Unknown non-API browser path MUST NOT throw 401 Missing Bearer Firebase ID token
    const unknownBrowserRes = await worker.fetch(
      new Request("https://omranyehya210.workers.dev/some-unknown-slug", {
        headers: { Accept: "text/html" },
      }),
      env,
      { waitUntil() {} }
    );
    assert.equal(unknownBrowserRes.status, 404, `${label}: unknown browser route status`);
    const unknownHtml = await unknownBrowserRes.text();
    assert.equal(unknownHtml.includes("Missing Bearer Firebase ID token"), false);
    assert.match(unknownHtml, /VYORA TV/);

    // 5. Protected /v1/* endpoints MUST still require Bearer Firebase ID token (401)
    const protectedRes = await worker.fetch(
      new Request("https://omranyehya210.workers.dev/v1/uploads/sign", {
        method: "POST",
        body: "{}",
      }),
      env,
      { waitUntil() {} }
    );
    assert.equal(protectedRes.status, 401, `${label}: /v1/uploads/sign must still require auth`);
    const protectedAdminRes = await worker.fetch(
      new Request("https://omranyehya210.workers.dev/v1/admin/apk-url", {
        method: "POST",
        body: "{}",
      }),
      env,
      { waitUntil() {} }
    );
    assert.equal(protectedAdminRes.status, 401, `${label}: /v1/admin/apk-url must still require auth`);
  }
});

test("Wrangler-free deploy-direct.mjs parses real wrangler.toml, bundles all 7 ES modules, preserves dashboard secrets & custom vars, and verifies deployed endpoints", async () => {
  const workerDir = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
  const realToml = fs.readFileSync(path.join(workerDir, "wrangler.toml"), "utf8");
  const parsed = parseWranglerToml(realToml);

  assert.equal(parsed.name, "vyora-b2-signer");
  assert.equal(parsed.compatibilityDate, "2025-02-01");
  assert.equal(parsed.vars.FIREBASE_PROJECT_ID, "tikto-514706-13d4b");
  assert.equal(parsed.vars.B2_BUCKET, "vyora-media");
  assert.equal(parsed.kvNamespaces.length, 0);

  const modules = readWorkerModules(workerDir);
  assert.equal(modules.length, 7);
  assert.equal(modules[0].filename, "index.mjs");

  // Preserve custom dashboard plain_text vars while avoiding duplicate keep_bindings plain_text errors
  const payload = buildWorkerUploadPayload({
    modules,
    tomlConfig: parsed,
    existingSettings: {
      compatibility_date: "2025-02-01",
      bindings: [
        { type: "plain_text", name: "B2_BUCKET", text: "custom-prod-bucket" },
        { type: "plain_text", name: "DASHBOARD_EXTRA_VAR", text: "keep-me" },
        { type: "secret_text", name: "B2_APPLICATION_KEY" },
        { type: "kv_namespace", name: "USAGE_KV", namespace_id: "kv_live_123" },
      ],
    },
  });

  assert.equal(payload.metadata.main_module, "index.mjs");
  assert.equal(payload.plainTextMap.B2_BUCKET, "custom-prod-bucket");
  assert.equal(payload.plainTextMap.DASHBOARD_EXTRA_VAR, "keep-me");
  assert.equal(payload.plainTextMap.FIREBASE_PROJECT_ID, "tikto-514706-13d4b");
  assert.ok(payload.metadata.keep_bindings.includes("secret_text"));
  assert.ok(payload.metadata.keep_bindings.includes("kv_namespace"));
  assert.equal(payload.metadata.keep_bindings.includes("plain_text"), false);
  assert.equal(payload.form.get("index.mjs")?.type, "application/javascript+module");
  assert.equal(payload.form.get("metadata")?.type, "application/json");

  const cliOpts = parseCliArgs(["--ensure-kv", "--name=custom-worker", "--force-toml"]);
  assert.equal(cliOpts.ensureKv, true);
  assert.equal(cliOpts.workerName, "custom-worker");
  assert.equal(cliOpts.forceTomlVars, true);

  // Full end-to-end mocked Cloudflare REST API deployment flow (no Wrangler needed)
  const cfCalls = [];
  const fakeFetcher = async (url, init = {}) => {
    const u = String(url);
    const method = init.method || "GET";
    cfCalls.push({ url: u, method, body: init.body });

    if (u.endsWith("/accounts?per_page=20")) {
      return new Response(
        JSON.stringify({ success: true, result: [{ id: "acc_abc_123", name: "omranyehya210" }] }),
        { status: 200 }
      );
    }
    if (u.endsWith("/accounts/acc_abc_123/workers/scripts")) {
      return new Response(
        JSON.stringify({ success: true, result: [{ id: "vyora-a210" }] }),
        { status: 200 }
      );
    }
    if (u.endsWith("/accounts/acc_abc_123/workers/scripts/vyora-a210/settings")) {
      return new Response(
        JSON.stringify({
          success: true,
          result: {
            bindings: [{ type: "secret_text", name: "B2_KEY_ID" }],
          },
        }),
        { status: 200 }
      );
    }
    if (u.endsWith("/accounts/acc_abc_123/storage/kv/namespaces?per_page=100")) {
      return new Response(JSON.stringify({ success: true, result: [] }), { status: 200 });
    }
    if (u.endsWith("/accounts/acc_abc_123/storage/kv/namespaces") && method === "POST") {
      return new Response(
        JSON.stringify({ success: true, result: { id: "kv_created_999", title: "vyora-usage-kv" } }),
        { status: 201 }
      );
    }
    if (u.endsWith("/accounts/acc_abc_123/workers/scripts/vyora-a210") && method === "PUT") {
      assert.ok(init.body instanceof FormData);
      const uploadedMeta = JSON.parse(await init.body.get("metadata").text());
      assert.equal(uploadedMeta.main_module, "index.mjs");
      assert.ok(
        uploadedMeta.bindings.some(
          (b) => b.type === "kv_namespace" && b.name === "USAGE_KV" && b.namespace_id === "kv_created_999"
        )
      );
      assert.ok(uploadedMeta.keep_bindings.includes("secret_text"));
      return new Response(JSON.stringify({ success: true, result: { id: "vyora-a210" } }), {
        status: 200,
      });
    }
    if (u.endsWith("/accounts/acc_abc_123/workers/scripts/vyora-a210/subdomain") && method === "POST") {
      return new Response(JSON.stringify({ success: true, result: { enabled: true } }), { status: 200 });
    }
    if (u.endsWith("/accounts/acc_abc_123/workers/subdomain")) {
      return new Response(JSON.stringify({ success: true, result: { subdomain: "omranyehya210" } }), {
        status: 200,
      });
    }
    if (u === "https://vyora-a210.omranyehya210.workers.dev/health") {
      return new Response(JSON.stringify({ ok: true }), { status: 200 });
    }
    if (u === "https://vyora-a210.omranyehya210.workers.dev/.well-known/assetlinks.json") {
      return new Response("[]", { status: 200 });
    }
    if (u === "https://vyora-a210.omranyehya210.workers.dev/channels") {
      return new Response("<html>VYORA TV</html>", { status: 200 });
    }
    return new Response("not found", { status: 404 });
  };

  const logs = [];
  const deployResult = await runDirectDeploy({
    env: { CLOUDFLARE_API_TOKEN: "cf_test_token_123" },
    argv: ["--ensure-kv"],
    workerDir,
    fetcher: fakeFetcher,
    log: (msg) => logs.push(msg),
  });

  assert.equal(deployResult.ok, true);
  assert.equal(deployResult.accountId, "acc_abc_123");
  assert.equal(deployResult.scriptName, "vyora-a210");
  assert.equal(deployResult.liveUrl, "https://vyora-a210.omranyehya210.workers.dev");
  assert.equal(deployResult.verified, true);
  assert.equal(deployResult.moduleCount, 7);

  // Verify /memberships fallback & actionable permission error when /accounts is empty and workers/scripts returns 10000
  await assert.rejects(
    () =>
      runDirectDeploy({
        env: { CLOUDFLARE_API_TOKEN: "cf_limited_token" },
        argv: [],
        workerDir,
        log: () => {},
        fetcher: async (url) => {
          const u = String(url);
          if (u.endsWith("/accounts?per_page=20")) {
            return new Response(JSON.stringify({ success: true, result: [] }), { status: 200 });
          }
          if (u.endsWith("/memberships?per_page=20")) {
            return new Response(
              JSON.stringify({
                success: true,
                result: [{ account: { id: "496f8b0887b7f6c6cdb84f88b6aadb42", name: "User Account" } }],
              }),
              { status: 200 }
            );
          }
          return new Response(
            JSON.stringify({ success: false, errors: [{ code: 10000, message: "Authentication error" }] }),
            { status: 403 }
          );
        },
      }),
    /lacks Workers Scripts permission.*496f8b0887b7f6c6cdb84f88b6aadb42/
  );
});

test("expanded direct links (/c, /ch, /stream, /v1/channel, /v1/watch, /v1/invite) bypass Firebase Bearer auth on both editions", async () => {
  const workers = [
    ["modular", createWorkerHandler()],
    ["single-file", createSingleFileWorkerHandler()],
  ];
  const env = { FIREBASE_PROJECT_ID: "tikto-514706-13d4b" };

  for (const [label, worker] of workers) {
    for (const path of [
      "/c/vyora-news?cid=ch_1",
      "/ch/sports-hd",
      "/stream/live-tv",
      "/v1/channel/vyora-news?cid=ch_1",
      "/v1/channels",
      "/v1/watch?vid=v1",
      "/v1/invite?ref=VY12AB",
    ]) {
      const res = await worker.fetch(new Request(`https://omranyehya210.workers.dev${path}`), env, {
        waitUntil() {},
      });
      assert.equal(res.status, 200, `${label}: ${path} must open directly`);
      const html = await res.text();
      assert.equal(html.includes("Missing Bearer Firebase ID token"), false, `${label}: ${path} must not require auth`);
    }
  }
});test("chat room direct links (/chat, /chat/room/:id, /chatroom/:id) serve 200 with deep link on both editions", async () => {
  const workers = [
    ["modular", createWorkerHandler()],
    ["single-file", createSingleFileWorkerHandler()],
  ];
  const env = { FIREBASE_PROJECT_ID: "tikto-514706-13d4b" };

  for (const [label, worker] of workers) {
    for (const path of [
      "/chat/room/room_egypt?name=" + encodeURIComponent("غرفة مصر 🇪🇬"),
      "/chat/rooms/room_gulf",
      "/chatroom/room_vip",
      "/chat",
      "/?vyora_room=room_special",
    ]) {
      const res = await worker.fetch(new Request(`https://omranyehya210.workers.dev${path}`), env, {
        waitUntil() {},
      });
      assert.equal(res.status, 200, `${label}: ${path} must return HTTP 200`);
      const html = await res.text();
      assert.ok(html.includes("vyora://chat/room/"), `${label}: must include deep link`);
      assert.ok(html.includes("intent://chat/room/"), `${label}: must include intent link`);
      assert.ok(!html.includes("Missing Bearer Firebase ID token"), `${label}: must not require auth`);
      assert.ok(!html.includes("Route not found"), `${label}: must not 404`);
    }
  }
});







