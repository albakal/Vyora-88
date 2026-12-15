/**
 * Pure business logic & validation helpers for VYORA Live Bridge.
 * Zero side effects; fully unit-tested via `node --test`.
 */

export const MAX_CO_HOSTS = 3;
export const MAX_KICKED_USERS = 200;
export const MAX_SPEAKER_REQUESTS = 50;

export function round4(value) {
  return Math.round(Number(value || 0) * 10000) / 10000;
}

export function calculateGiftSplit(pointsCost, pointValueUsd = 0.01, hostSharePercent = 75) {
  const safeCost = Math.max(1, Math.trunc(Number(pointsCost) || 1));
  const safePointUsd = Math.min(1.0, Math.max(0.0001, Number(pointValueUsd) || 0.01));
  const safeHostPct = Math.min(100, Math.max(0, Math.trunc(Number(hostSharePercent) ?? 75)));
  const safeAppPct = 100 - safeHostPct;

  const grossAmountUsd = round4(safeCost * safePointUsd);
  const hostPointsEarned = Math.min(safeCost, Math.max(0, Math.round(safeCost * (safeHostPct / 100))));
  const appPointsEarned = safeCost - hostPointsEarned;

  const hostAmountUsd = round4(grossAmountUsd * (safeHostPct / 100));
  const appAmountUsd = round4(Math.max(0, grossAmountUsd - hostAmountUsd));

  return {
    grossPoints: safeCost,
    grossAmountUsd,
    hostSharePercent: safeHostPct,
    hostPointsEarned,
    hostAmountUsd,
    appSharePercent: safeAppPct,
    appPointsEarned,
    appAmountUsd
  };
}

export function calculateAgencyCommissionPoints(grossGiftPoints, commissionPercent) {
  const safeGross = Math.max(0, Math.trunc(Number(grossGiftPoints) || 0));
  const safePct = Math.min(50, Math.max(0, Math.trunc(Number(commissionPercent) || 0)));
  if (safeGross === 0 || safePct === 0) return 0;
  return Math.max(0, Math.round(safeGross * (safePct / 100)));
}

export function currentCairoMonthKey(nowMs = Date.now()) {
  const formatter = new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Africa/Cairo',
    year: 'numeric',
    month: '2-digit'
  });
  const parts = formatter.formatToParts(new Date(nowMs));
  const year = parts.find((p) => p.type === 'year')?.value || '2026';
  const month = parts.find((p) => p.type === 'month')?.value || '01';
  return `${year}-${month}`;
}

export function resolveLiveKitRoleAndGrants(streamRow, uid) {
  if (!streamRow || !uid) {
    return { allowed: false, reason: 'STREAM_NOT_FOUND' };
  }
  const kicked = Array.isArray(streamRow.kicked_user_ids) ? streamRow.kicked_user_ids : [];
  if (kicked.includes(uid)) {
    return { allowed: false, reason: 'USER_KICKED' };
  }
  if (!streamRow.is_active) {
    return { allowed: false, reason: 'STREAM_ENDED' };
  }

  const isHost = streamRow.host_id === uid;
  const coHostIds = Array.isArray(streamRow.co_host_ids) ? streamRow.co_host_ids : [];
  const audioOnlyIds = Array.isArray(streamRow.audio_only_speaker_ids) ? streamRow.audio_only_speaker_ids : [];
  const isCoHost = !isHost && coHostIds.includes(uid);
  const isAudioOnly = isCoHost && audioOnlyIds.includes(uid);

  const role = isHost ? 'host' : (isCoHost ? (isAudioOnly ? 'audio_caller' : 'cohost') : 'viewer');
  const canPublish = isHost || isCoHost;
  const canPublishSources = isAudioOnly ? ['microphone'] : (canPublish ? ['camera', 'microphone'] : []);

  return {
    allowed: true,
    role,
    canPublish,
    canSubscribe: true,
    canPublishData: true,
    canPublishSources,
    roomName: streamRow.channel_name || `vyora_${streamRow.id}`
  };
}

export function sanitizeText(value, maxLen = 300) {
  return String(value ?? '').trim().slice(0, maxLen);
}

export function resolveWinnerId(battleRow) {
  if (!battleRow) return 'DRAW';
  if (battleRow.winner_id && String(battleRow.winner_id).trim()) {
    return String(battleRow.winner_id).trim();
  }
  const s1 = Number(battleRow.score1 || 0);
  const s2 = Number(battleRow.score2 || 0);
  if (s1 > s2) return battleRow.host1_id || 'DRAW';
  if (s2 > s1) return battleRow.host2_id || 'DRAW';
  return 'DRAW';
}
