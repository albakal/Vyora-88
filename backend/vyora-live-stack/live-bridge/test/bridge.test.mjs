import test from 'node:test';
import assert from 'node:assert/strict';
import {
  calculateAgencyCommissionPoints,
  calculateGiftSplit,
  currentCairoMonthKey,
  resolveLiveKitRoleAndGrants,
  resolveWinnerId,
  sanitizeText
} from '../src/logic.mjs';

test('calculateGiftSplit matches VYORA 75/25 split rounding', () => {
  const split = calculateGiftSplit(100, 0.01, 75);
  assert.equal(split.grossPoints, 100);
  assert.equal(split.grossAmountUsd, 1.0);
  assert.equal(split.hostPointsEarned, 75);
  assert.equal(split.appPointsEarned, 25);
  assert.equal(split.hostAmountUsd, 0.75);
  assert.equal(split.appAmountUsd, 0.25);
});

test('calculateAgencyCommissionPoints caps commission percent cleanly at 0..50', () => {
  assert.equal(calculateAgencyCommissionPoints(500, 10), 50);
  assert.equal(calculateAgencyCommissionPoints(500, 80), 250);
  assert.equal(calculateAgencyCommissionPoints(500, -5), 0);
});

test('resolveLiveKitRoleAndGrants enforces kicked block, host, video co-host, audio-only caller, and viewer', () => {
  const stream = {
    id: 's1',
    channel_name: 'vyora_s1',
    host_id: 'host_u',
    is_active: true,
    kicked_user_ids: ['kicked_u'],
    co_host_ids: ['co_video', 'co_audio'],
    audio_only_speaker_ids: ['co_audio']
  };

  assert.deepEqual(resolveLiveKitRoleAndGrants(stream, 'kicked_u'), {
    allowed: false,
    reason: 'USER_KICKED'
  });

  const hostGrant = resolveLiveKitRoleAndGrants(stream, 'host_u');
  assert.equal(hostGrant.allowed, true);
  assert.equal(hostGrant.role, 'host');
  assert.equal(hostGrant.canPublish, true);
  assert.deepEqual(hostGrant.canPublishSources, ['camera', 'microphone']);

  const audioGrant = resolveLiveKitRoleAndGrants(stream, 'co_audio');
  assert.equal(audioGrant.allowed, true);
  assert.equal(audioGrant.role, 'audio_caller');
  assert.equal(audioGrant.canPublish, true);
  assert.deepEqual(audioGrant.canPublishSources, ['microphone']);

  const viewerGrant = resolveLiveKitRoleAndGrants(stream, 'viewer_1');
  assert.equal(viewerGrant.allowed, true);
  assert.equal(viewerGrant.role, 'viewer');
  assert.equal(viewerGrant.canPublish, false);
  assert.deepEqual(viewerGrant.canPublishSources, []);

  assert.deepEqual(resolveLiveKitRoleAndGrants({ ...stream, is_active: false }, 'host_u'), {
    allowed: false,
    reason: 'STREAM_ENDED'
  });
});

test('resolveWinnerId handles explicit winner, higher score, and draw', () => {
  assert.equal(resolveWinnerId({ host1_id: 'h1', host2_id: 'h2', score1: 120, score2: 90 }), 'h1');
  assert.equal(resolveWinnerId({ host1_id: 'h1', host2_id: 'h2', score1: 90, score2: 120 }), 'h2');
  assert.equal(resolveWinnerId({ host1_id: 'h1', host2_id: 'h2', score1: 100, score2: 100 }), 'DRAW');
  assert.equal(resolveWinnerId({ host1_id: 'h1', host2_id: 'h2', score1: 0, score2: 100, winner_id: 'h1' }), 'h1');
});

test('currentCairoMonthKey and sanitizeText return bounded formats', () => {
  assert.match(currentCairoMonthKey(Date.UTC(2026, 4, 15)), /^2026-05$/);
  assert.equal(sanitizeText('   hello world   ', 5), 'hello');
});
