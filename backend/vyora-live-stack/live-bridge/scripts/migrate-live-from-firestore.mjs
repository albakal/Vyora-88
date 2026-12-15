/**
 * One-Time Idempotent Live-Streaming Migration Script (Firestore -> Self-Hosted PostgreSQL)
 *
 * STRICT SCOPE GUARD:
 * - Reads ONLY: `live_streams`, `live_streams/{id}/comments`, `live_streams/{id}/gifts`,
 *   `live_streams/{id}/battles`, `live_battle_invites`, `battle_history`.
 * - NEVER reads, writes, copies, or modifies `users`, `videos`, `wallets`, `agencies`,
 *   `channels`, `notifications`, or any non-live collections.
 * - NEVER deletes any documents from Firebase Firestore.
 */

import admin from 'firebase-admin';
import pg from 'pg';

const { Pool } = pg;

const isDryRun = process.argv.includes('--dry-run');
const DATABASE_URL = process.env.DATABASE_URL || '';
const FIREBASE_PROJECT_ID = process.env.FIREBASE_PROJECT_ID || 'tikto-514706-13d4b';
const FIRESTORE_DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID || 'ai-studio-android-vyora-09b7e2be-39f1-49bc-910d-92eb9b4daa3f';

const ALLOWED_SOURCE_COLLECTIONS = new Set([
  'live_streams',
  'live_battle_invites',
  'battle_history'
]);

function assertAllowedCollection(name) {
  if (!ALLOWED_SOURCE_COLLECTIONS.has(name)) {
    throw new Error(`SCOPE_VIOLATION: Collection '${name}' is outside live-streaming migration scope.`);
  }
}

function toIsoOrNull(ts) {
  if (!ts) return null;
  if (typeof ts.toDate === 'function') return ts.toDate().toISOString();
  if (ts instanceof Date) return ts.toISOString();
  return null;
}

function toStringArray(val) {
  return Array.isArray(val) ? val.filter((v) => typeof v === 'string') : [];
}

function toStringMap(val) {
  if (!val || typeof val !== 'object' || Array.isArray(val)) return {};
  const out = {};
  for (const [k, v] of Object.entries(val)) {
    if (typeof k === 'string' && typeof v === 'string') out[k] = v;
  }
  return out;
}

async function run() {
  if (!isDryRun && !DATABASE_URL) {
    throw new Error('DATABASE_URL is required unless --dry-run is specified.');
  }

  const rawCreds = process.env.GOOGLE_APPLICATION_CREDENTIALS_JSON || '';
  if (admin.apps.length === 0) {
    if (rawCreds.trim().startsWith('{')) {
      const sa = JSON.parse(rawCreds);
      admin.initializeApp({
        credential: admin.credential.cert(sa),
        projectId: sa.project_id || FIREBASE_PROJECT_ID
      });
    } else {
      admin.initializeApp({ projectId: FIREBASE_PROJECT_ID });
    }
  }

  const firestore = admin.firestore();
  if (typeof firestore.settings === 'function' && FIRESTORE_DATABASE_ID) {
    try {
      firestore.settings({ databaseId: FIRESTORE_DATABASE_ID });
    } catch {
      // Ignore if already set
    }
  }

  const pool = isDryRun ? null : new Pool({ connectionString: DATABASE_URL });
  const counts = {
    streams: 0,
    comments: 0,
    gifts: 0,
    battles: 0,
    invites: 0,
    history: 0
  };

  assertAllowedCollection('live_streams');
  const streamSnaps = await firestore.collection('live_streams').get();

  for (const doc of streamSnaps.docs) {
    const d = doc.data() || {};
    counts.streams++;

    if (!isDryRun) {
      await pool.query(
        `INSERT INTO public.live_streams (
            id, host_id, host_username, host_avatar_url, channel_name, channel_id,
            is_channel_live, title, is_active, viewer_count, likes_count, gifts_count,
            gifts_points_total, kicked_user_ids, co_host_ids, co_host_names, co_host_avatars,
            speaker_request_ids, speaker_request_names, audio_only_speaker_ids, audio_request_ids,
            allow_audio_call_ins, host_asking_audio_input, active_pk_stream_id, started_at, ended_at
         ) VALUES (
            $1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,$12,$13,$14,$15,$16::jsonb,$17::jsonb,
            $18,$19::jsonb,$20,$21,$22,$23,$24,COALESCE($25::timestamptz, NOW()),$26::timestamptz
         )
         ON CONFLICT (id) DO UPDATE SET
            is_active = EXCLUDED.is_active,
            viewer_count = EXCLUDED.viewer_count,
            likes_count = EXCLUDED.likes_count,
            gifts_count = EXCLUDED.gifts_count,
            gifts_points_total = EXCLUDED.gifts_points_total,
            ended_at = EXCLUDED.ended_at`,
        [
          doc.id,
          String(d.hostId || ''),
          String(d.hostUsername || ''),
          String(d.hostAvatarUrl || ''),
          String(d.channelName || `vyora_${doc.id}`),
          String(d.channelId || ''),
          Boolean(d.isChannelLive),
          String(d.title || ''),
          Boolean(d.isActive),
          Math.max(0, Number(d.viewerCount ?? 0)),
          Math.max(0, Number(d.likesCount ?? 0)),
          Math.max(0, Number(d.giftsCount ?? 0)),
          Math.max(0, Number(d.giftsPointsTotal ?? 0)),
          toStringArray(d.kickedUserIds),
          toStringArray(d.coHostIds),
          JSON.stringify(toStringMap(d.coHostNames)),
          JSON.stringify(toStringMap(d.coHostAvatars)),
          toStringArray(d.speakerRequestIds),
          JSON.stringify(toStringMap(d.speakerRequestNames)),
          toStringArray(d.audioOnlySpeakerIds),
          toStringArray(d.audioRequestIds),
          d.allowAudioCallIns !== false,
          Boolean(d.hostAskingAudioInput),
          String(d.activePkStreamId || ''),
          toIsoOrNull(d.startedAt),
          toIsoOrNull(d.endedAt)
        ]
      );
    }

    const [commentSnaps, giftSnaps, battleSnaps] = await Promise.all([
      doc.ref.collection('comments').get(),
      doc.ref.collection('gifts').get(),
      doc.ref.collection('battles').get()
    ]);

    for (const c of commentSnaps.docs) {
      const cd = c.data() || {};
      counts.comments++;
      if (!isDryRun) {
        await pool.query(
          `INSERT INTO public.live_comments (id, stream_id, user_id, username, text, created_at)
           VALUES ($1, $2, $3, $4, $5, COALESCE($6::timestamptz, NOW()))
           ON CONFLICT (id) DO NOTHING`,
          [
            c.id,
            doc.id,
            String(cd.userId || ''),
            String(cd.username || ''),
            String(cd.text || ''),
            toIsoOrNull(cd.createdAt)
          ]
        );
      }
    }

    for (const g of giftSnaps.docs) {
      const gd = g.data() || {};
      counts.gifts++;
      if (!isDryRun) {
        await pool.query(
          `INSERT INTO public.live_gifts (
              id, stream_id, sender_id, sender_username, sender_avatar_url, host_id,
              gift_id, gift_name, gift_emoji, points_cost, amount_usd, gross_amount_usd,
              host_share_percent, host_points_earned, host_amount_usd,
              app_share_percent, app_points_earned, app_amount_usd, created_at
           ) VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,$12,$13,$14,$15,$16,$17,$18,COALESCE($19::timestamptz, NOW()))
           ON CONFLICT (id) DO NOTHING`,
          [
            g.id,
            doc.id,
            String(gd.senderId || ''),
            String(gd.senderUsername || ''),
            String(gd.senderAvatarUrl || ''),
            String(gd.hostId || ''),
            String(gd.giftId || ''),
            String(gd.giftName || ''),
            String(gd.giftEmoji || '🎁'),
            Number(gd.pointsCost || 10),
            Number(gd.amountUsd || 0),
            Number(gd.grossAmountUsd || 0),
            Number(gd.hostSharePercent || 75),
            Number(gd.hostPointsEarned || 0),
            Number(gd.hostAmountUsd || 0),
            Number(gd.appSharePercent || 25),
            Number(gd.appPointsEarned || 0),
            Number(gd.appAmountUsd || 0),
            toIsoOrNull(gd.createdAt)
          ]
        );
      }
    }

    for (const b of battleSnaps.docs) {
      const bd = b.data() || {};
      counts.battles++;
      if (!isDryRun) {
        await pool.query(
          `INSERT INTO public.live_battles (
              id, stream_id, host1_id, host1_username, host1_avatar_url,
              host2_id, host2_username, host2_avatar_url, host2_stream_id,
              score1, score2, taps1, taps2, gifts_score1, gifts_score2,
              duration_sec, remaining_sec, status, winner_id, last_gift_id,
              started_at_ms, ended_at_ms, created_at
           ) VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,$12,$13,$14,$15,$16,$17,$18,$19,$20,$21,$22,COALESCE($23::timestamptz, NOW()))
           ON CONFLICT (id) DO UPDATE SET
              score1 = EXCLUDED.score1,
              score2 = EXCLUDED.score2,
              status = EXCLUDED.status,
              winner_id = EXCLUDED.winner_id`,
          [
            b.id,
            doc.id,
            String(bd.host1Id || ''),
            String(bd.host1Username || ''),
            String(bd.host1AvatarUrl || ''),
            String(bd.host2Id || ''),
            String(bd.host2Username || ''),
            String(bd.host2AvatarUrl || ''),
            String(bd.host2StreamId || ''),
            Number(bd.score1 || 0),
            Number(bd.score2 || 0),
            Number(bd.taps1 || 0),
            Number(bd.taps2 || 0),
            Number(bd.giftsScore1 || 0),
            Number(bd.giftsScore2 || 0),
            Number(bd.durationSec || 180),
            Number(bd.remainingSec || 0),
            ['active', 'result', 'ended'].includes(bd.status) ? bd.status : 'ended',
            String(bd.winnerId || ''),
            String(bd.lastGiftId || ''),
            Number(bd.startedAtMs || 0),
            Number(bd.endedAtMs || 0),
            toIsoOrNull(bd.createdAt)
          ]
        );
      }
    }
  }

  assertAllowedCollection('live_battle_invites');
  const inviteSnaps = await firestore.collection('live_battle_invites').get();
  for (const inv of inviteSnaps.docs) {
    const idata = inv.data() || {};
    counts.invites++;
    if (!isDryRun) {
      await pool.query(
        `INSERT INTO public.live_battle_invites (
            id, battle_stream_id, from_host_id, from_host_username, from_host_avatar_url,
            to_user_id, to_username, to_avatar_url, to_stream_id, duration_sec, status, battle_id, created_at
         ) VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,$12,COALESCE($13::timestamptz, NOW()))
         ON CONFLICT (id) DO NOTHING`,
        [
          inv.id,
          String(idata.battleStreamId || ''),
          String(idata.fromHostId || ''),
          String(idata.fromHostUsername || ''),
          String(idata.fromHostAvatarUrl || ''),
          String(idata.toUserId || ''),
          String(idata.toUsername || ''),
          String(idata.toAvatarUrl || ''),
          String(idata.toStreamId || ''),
          Number(idata.durationSec || 180),
          ['pending', 'accepted', 'declined', 'cancelled'].includes(idata.status) ? idata.status : 'declined',
          String(idata.battleId || ''),
          toIsoOrNull(idata.createdAt)
        ]
      );
    }
  }

  assertAllowedCollection('battle_history');
  const historySnaps = await firestore.collection('battle_history').get();
  for (const h of historySnaps.docs) {
    const hd = h.data() || {};
    counts.history++;
    if (!isDryRun) {
      await pool.query(
        `INSERT INTO public.battle_history (
            id, stream_id, host1_id, host1_username, host2_id, host2_username,
            score1, score2, taps1, taps2, gifts_score1, gifts_score2,
            duration_sec, winner_id, started_at_ms, ended_at_ms, completed_at
         ) VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,$12,$13,$14,$15,$16,COALESCE($17::timestamptz, NOW()))
         ON CONFLICT (id) DO NOTHING`,
        [
          h.id,
          String(hd.streamId || ''),
          String(hd.host1Id || ''),
          String(hd.host1Username || ''),
          String(hd.host2Id || ''),
          String(hd.host2Username || ''),
          Number(hd.score1 || 0),
          Number(hd.score2 || 0),
          Number(hd.taps1 || 0),
          Number(hd.taps2 || 0),
          Number(hd.giftsScore1 || 0),
          Number(hd.giftsScore2 || 0),
          Number(hd.durationSec || 180),
          String(hd.winnerId || ''),
          Number(hd.startedAtMs || 0),
          Number(hd.endedAtMs || 0),
          toIsoOrNull(hd.completedAt)
        ]
      );
    }
  }

  if (pool) await pool.end();
  console.log(
    JSON.stringify(
      {
        mode: isDryRun ? 'DRY_RUN' : 'MIGRATED',
        scope: 'LIVE_STREAMING_ONLY (users and videos untouched)',
        counts
      },
      null,
      2
    )
  );
}

run().catch((err) => {
  console.error('Migration failed:', err);
  process.exit(1);
});
