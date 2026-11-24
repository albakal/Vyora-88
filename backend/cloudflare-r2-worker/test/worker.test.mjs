import assert from "node:assert/strict";
import { test } from "node:test";
import { createWorkerHandler } from "../src/index.mjs";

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


