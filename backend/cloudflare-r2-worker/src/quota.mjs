const DEFAULT_CONFIG = {
  maxStorageBytes: 10_000_000_000, // 10 GB Free Tier (Backblaze B2 / R2)
  maxClassAOpsMonthly: 1_000_000,
  maxClassBOpsMonthly: 10_000_000,
  softWarnRatio: 0.70,
  criticalWarnRatio: 0.85,
  hardCapRatio: 0.95,
  userDailyMaxBytes: 262_144_000, // 250 MB / user / day
  userDailyMaxUploads: 30,
};

let pendingReadIncrements = 0;

function readNum(raw, fallback) {
  const n = Number(raw);
  return Number.isFinite(n) && n > 0 ? n : fallback;
}

export function resolveQuotaConfig(env = {}) {
  return {
    maxStorageBytes: readNum(env.MAX_STORAGE_BYTES, DEFAULT_CONFIG.maxStorageBytes),
    maxClassAOpsMonthly: readNum(env.MAX_CLASS_A_OPS_MONTHLY, DEFAULT_CONFIG.maxClassAOpsMonthly),
    maxClassBOpsMonthly: readNum(env.MAX_CLASS_B_OPS_MONTHLY, DEFAULT_CONFIG.maxClassBOpsMonthly),
    softWarnRatio: readNum(env.SOFT_WARN_RATIO, DEFAULT_CONFIG.softWarnRatio),
    criticalWarnRatio: readNum(env.CRITICAL_WARN_RATIO, DEFAULT_CONFIG.criticalWarnRatio),
    hardCapRatio: readNum(env.HARD_CAP_RATIO, DEFAULT_CONFIG.hardCapRatio),
    userDailyMaxBytes: readNum(env.USER_DAILY_MAX_BYTES, DEFAULT_CONFIG.userDailyMaxBytes),
    userDailyMaxUploads: readNum(env.USER_DAILY_MAX_UPLOADS, DEFAULT_CONFIG.userDailyMaxUploads),
  };
}

export function currentMonthKey(now = new Date()) {
  return now.toISOString().slice(0, 7);
}

export function currentDayKey(now = new Date()) {
  return now.toISOString().slice(0, 10);
}

function emptyMonthlyUsage(monthKey) {
  return {
    monthKey,
    storageBytes: 0,
    classAOps: 0,
    classBOps: 0,
    uploadsCount: 0,
    alertLevelSent: "none",
    updatedAt: new Date().toISOString(),
  };
}

export async function getMonthlyUsage(kv, now = new Date()) {
  const mKey = currentMonthKey(now);
  if (!kv) return emptyMonthlyUsage(mKey);
  const raw = await kv.get(`month:${mKey}`, { type: "json" });
  return raw ? { ...emptyMonthlyUsage(mKey), ...raw } : emptyMonthlyUsage(mKey);
}

export async function getUserDailyUsage(kv, uid, now = new Date()) {
  const dKey = currentDayKey(now);
  if (!kv) return { dateKey: dKey, bytes: 0, uploads: 0 };
  const raw = await kv.get(`user:${uid}:${dKey}`, { type: "json" });
  return raw ? { dateKey: dKey, bytes: raw.bytes || 0, uploads: raw.uploads || 0 } : { dateKey: dKey, bytes: 0, uploads: 0 };
}

export function computeUsageSummary(usage, cfg) {
  const storageRatio = usage.storageBytes / cfg.maxStorageBytes;
  const classARatio = usage.classAOps / cfg.maxClassAOpsMonthly;
  const classBRatio = usage.classBOps / cfg.maxClassBOpsMonthly;
  const maxRatio = Math.max(storageRatio, classARatio, classBRatio);

  let alertLevel = "ok";
  if (maxRatio >= cfg.hardCapRatio) {
    alertLevel = "hard_cap";
  } else if (maxRatio >= cfg.criticalWarnRatio) {
    alertLevel = "critical";
  } else if (maxRatio >= cfg.softWarnRatio) {
    alertLevel = "warning";
  }

  return {
    monthKey: usage.monthKey,
    storageBytes: usage.storageBytes,
    storageLimitBytes: Math.floor(cfg.maxStorageBytes * cfg.hardCapRatio),
    freeTierStorageBytes: cfg.maxStorageBytes,
    classAOps: usage.classAOps,
    classALimit: Math.floor(cfg.maxClassAOpsMonthly * cfg.hardCapRatio),
    freeTierClassAOps: cfg.maxClassAOpsMonthly,
    classBOps: usage.classBOps,
    classBLimit: Math.floor(cfg.maxClassBOpsMonthly * cfg.hardCapRatio),
    freeTierClassBOps: cfg.maxClassBOpsMonthly,
    uploadsCount: usage.uploadsCount,
    usagePercent: Number((maxRatio * 100).toFixed(2)),
    alertLevel,
    uploadsBlocked: maxRatio >= cfg.hardCapRatio,
  };
}

export async function assertQuotaBeforeUpload({
  kv,
  uid,
  incomingBytes,
  env,
  ctx,
  fetcher = fetch,
  now = new Date(),
}) {
  const cfg = resolveQuotaConfig(env);
  const monthly = await getMonthlyUsage(kv, now);
  const daily = await getUserDailyUsage(kv, uid, now);

  const projectedStorage = monthly.storageBytes + incomingBytes;
  const projectedClassA = monthly.classAOps + 2;

  const storageHardLimit = Math.floor(cfg.maxStorageBytes * cfg.hardCapRatio);
  const classAHardLimit = Math.floor(cfg.maxClassAOpsMonthly * cfg.hardCapRatio);

  if (projectedStorage > storageHardLimit || projectedClassA > classAHardLimit) {
    const summary = computeUsageSummary(
      { ...monthly, storageBytes: projectedStorage, classAOps: projectedClassA },
      cfg
    );
    await maybeSendWebhookAlert({
      kv,
      monthly,
      summary,
      webhookUrl: env.ALERT_WEBHOOK_URL,
      ctx,
      fetcher,
    });
    return { allowed: false, reason: "FREE_TIER_GUARDRAIL_REACHED", summary };
  }

  if (
    daily.bytes + incomingBytes > cfg.userDailyMaxBytes ||
    daily.uploads + 1 > cfg.userDailyMaxUploads
  ) {
    return {
      allowed: false,
      reason: "USER_DAILY_LIMIT_REACHED",
      summary: computeUsageSummary(monthly, cfg),
    };
  }

  monthly.classAOps += 1;
  monthly.updatedAt = now.toISOString();
  if (kv) {
    await kv.put(`month:${monthly.monthKey}`, JSON.stringify(monthly), {
      expirationTtl: 60 * 60 * 24 * 45,
    });
  }

  const summary = computeUsageSummary(monthly, cfg);
  await maybeSendWebhookAlert({
    kv,
    monthly,
    summary,
    webhookUrl: env.ALERT_WEBHOOK_URL,
    ctx,
    fetcher,
  });

  return { allowed: true, summary, monthly };
}

export async function recordUploadConfirmed({
  kv,
  uid,
  objectKey,
  confirmedBytes,
  env,
  ctx,
  fetcher = fetch,
  now = new Date(),
}) {
  const cfg = resolveQuotaConfig(env);
  const monthly = await getMonthlyUsage(kv, now);
  const daily = await getUserDailyUsage(kv, uid, now);

  const dedupKey = `confirmed:${objectKey}`;
  if (kv && (await kv.get(dedupKey))) {
    return computeUsageSummary(monthly, cfg);
  }
  if (kv) {
    await kv.put(dedupKey, "1", { expirationTtl: 60 * 60 * 24 * 7 });
  }

  monthly.storageBytes += Math.max(0, confirmedBytes);
  monthly.classAOps += 1;
  monthly.uploadsCount += 1;
  monthly.updatedAt = now.toISOString();

  daily.bytes += Math.max(0, confirmedBytes);
  daily.uploads += 1;

  if (kv) {
    await kv.put(`month:${monthly.monthKey}`, JSON.stringify(monthly), {
      expirationTtl: 60 * 60 * 24 * 45,
    });
    await kv.put(`user:${uid}:${daily.dateKey}`, JSON.stringify(daily), {
      expirationTtl: 60 * 60 * 24 * 2,
    });
  }

  const summary = computeUsageSummary(monthly, cfg);
  await maybeSendWebhookAlert({
    kv,
    monthly,
    summary,
    webhookUrl: env.ALERT_WEBHOOK_URL,
    ctx,
    fetcher,
  });
  return summary;
}

/**
 * Batches Class B read counter flushes so Cloudflare KV Free Tier (1,000 writes/day)
 * is never exhausted by high-volume video playback / range requests.
 */
export async function recordClassBRead({ kv, now = new Date(), batchSize = 20 }) {
  if (!kv) return;
  pendingReadIncrements += 1;
  if (pendingReadIncrements < Math.max(1, batchSize)) return;
  const delta = pendingReadIncrements;
  pendingReadIncrements = 0;

  const monthly = await getMonthlyUsage(kv, now);
  monthly.classBOps += delta;
  monthly.updatedAt = now.toISOString();
  await kv.put(`month:${monthly.monthKey}`, JSON.stringify(monthly), {
    expirationTtl: 60 * 60 * 24 * 45,
  });
}

const ALERT_RANK = { none: 0, ok: 0, warning: 1, critical: 2, hard_cap: 3 };

async function maybeSendWebhookAlert({ kv, monthly, summary, webhookUrl, ctx, fetcher }) {
  const nextLevel = summary.alertLevel;
  const prevRank = ALERT_RANK[monthly.alertLevelSent || "none"] || 0;
  const nextRank = ALERT_RANK[nextLevel] || 0;
  if (nextRank <= prevRank || nextRank === 0) return;

  monthly.alertLevelSent = nextLevel;
  if (kv) {
    await kv.put(`month:${monthly.monthKey}`, JSON.stringify(monthly), {
      expirationTtl: 60 * 60 * 24 * 45,
    });
  }

  if (!webhookUrl) return;
  const payload = {
    text: `[VYORA Storage Alert: ${nextLevel.toUpperCase()}] Usage reached ${summary.usagePercent}% (${(
      summary.storageBytes /
      (1024 * 1024)
    ).toFixed(1)} MB / ${(summary.freeTierStorageBytes / (1024 * 1024 * 1024)).toFixed(1)} GB, Uploads: ${
      summary.uploadsCount
    })`,
    ...summary,
  };

  const sendPromise = fetcher(webhookUrl, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload),
  }).catch(() => {});

  if (ctx && typeof ctx.waitUntil === "function") {
    ctx.waitUntil(sendPromise);
  } else {
    await sendPromise;
  }
}
