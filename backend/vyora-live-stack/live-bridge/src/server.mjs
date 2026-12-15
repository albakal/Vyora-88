import Fastify from 'fastify';
import cors from '@fastify/cors';
import pg from 'pg';
import admin from 'firebase-admin';
import { AccessToken, RoomServiceClient, TrackSource } from 'livekit-server-sdk';
import { randomUUID } from 'node:crypto';
import {
  MAX_CO_HOSTS,
  MAX_KICKED_USERS,
  MAX_SPEAKER_REQUESTS,
  calculateAgencyCommissionPoints,
  calculateGiftSplit,
  currentCairoMonthKey,
  resolveLiveKitRoleAndGrants,
  resolveWinnerId,
  round4,
  sanitizeText
} from './logic.mjs';

const { Pool } = pg;

const PORT = Number(process.env.PORT || 8787);
const DATABASE_URL = process.env.DATABASE_URL || '';
const LIVEKIT_URL = process.env.LIVEKIT_URL || 'http://livekit:7880';
const LIVEKIT_API_KEY = process.env.LIVEKIT_API_KEY || '';
const LIVEKIT_API_SECRET = process.env.LIVEKIT_API_SECRET || '';
const FIREBASE_PROJECT_ID = process.env.FIREBASE_PROJECT_ID || 'tikto-514706-13d4b';
const FIRESTORE_DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID || 'ai-studio-android-vyora-09b7e2be-39f1-49bc-910d-92eb9b4daa3f';

if (!DATABASE_URL) {
  console.error('DATABASE_URL is required');
  process.exit(1);
}

const pool = new Pool({ connectionString: DATABASE_URL });

function initFirebaseAdmin() {
  if (admin.apps.length > 0) return admin.app();
  const rawCreds = process.env.GOOGLE_APPLICATION_CREDENTIALS_JSON || '';
  if (rawCreds.trim().startsWith('{')) {
    const serviceAccount = JSON.parse(rawCreds);
    return admin.initializeApp({
      credential: admin.credential.cert(serviceAccount),
      projectId: serviceAccount.project_id || FIREBASE_PROJECT_ID
    });
  }
  return admin.initializeApp({ projectId: FIREBASE_PROJECT_ID });
}

const firebaseApp = initFirebaseAdmin();
const firebaseAuth = firebaseApp.auth();
const firestore = firebaseApp.firestore();
if (typeof firestore.settings === 'function' && FIRESTORE_DATABASE_ID) {
  try {
    firestore.settings({ databaseId: FIRESTORE_DATABASE_ID });
  } catch {
    // Already initialized
  }
}

const roomService =
  LIVEKIT_API_KEY && LIVEKIT_API_SECRET
    ? new RoomServiceClient(LIVEKIT_URL, LIVEKIT_API_KEY, LIVEKIT_API_SECRET)
    : null;

const app = Fastify({ logger: true });

await app.register(cors, {
  origin: (origin, cb) => {
    const allowed = (process.env.ALLOWED_ORIGIN || '').split(',').map((s) => s.trim()).filter(Boolean);
    if (!origin || allowed.length === 0 || allowed.includes(origin)) {
      cb(null, true);
    } else {
      cb(new Error('CORS not allowed'), false);
    }
  }
});

async function requireFirebaseUser(request, reply) {
  const authHeader = String(request.headers.authorization || '');
  if (!authHeader.startsWith('Bearer ')) {
    reply.code(401).send({ error: 'MISSING_BEARER_TOKEN' });
    return null;
  }
  const idToken = authHeader.slice(7).trim();
  if (!idToken) {
    reply.code(401).send({ error: 'EMPTY_BEARER_TOKEN' });
    return null;
  }
  try {
    const decoded = await firebaseAuth.verifyIdToken(idToken);
    return decoded;
  } catch (err) {
    request.log.warn({ err }, 'Firebase ID token verification failed');
    reply.code(401).send({ error: 'INVALID_FIREBASE_TOKEN' });
    return null;
  }
}

async function syncLiveKitParticipantPermissions(streamRow, targetUid, forceDisconnect = false) {
  if (!roomService || !streamRow?.channel_name || !targetUid) return;
  try {
    if (forceDisconnect) {
      await roomService.removeParticipant(streamRow.channel_name, targetUid);
      return;
    }
    const grants = resolveLiveKitRoleAndGrants(streamRow, targetUid);
    if (!grants.allowed) {
      await roomService.removeParticipant(streamRow.channel_name, targetUid);
      return;
    }
    const sources = [];
    if (grants.canPublishSources.includes('microphone')) sources.push(TrackSource.MICROPHONE);
    if (grants.canPublishSources.includes('camera')) sources.push(TrackSource.CAMERA);
    await roomService.updateParticipant(streamRow.channel_name, targetUid, {
      permission: {
        canPublish: grants.canPublish,
        canSubscribe: true,
        canPublishData: true,
        canPublishSources: sources
      },
      metadata: JSON.stringify({ role: grants.role })
    });
  } catch (err) {
    // Participant may not be connected to LiveKit room yet; safe to ignore
    app.log.debug({ err: err?.message, targetUid }, 'LiveKit participant permission sync skipped');
  }
}

app.get('/health', async () => {
  await pool.query('SELECT 1');
  return { ok: true, service: 'vyora-live-bridge' };
});

app.post('/functions/v1/live-token', async (request, reply) => {
  const user = await requireFirebaseUser(request, reply);
  if (!user) return;
  if (!LIVEKIT_API_KEY || !LIVEKIT_API_SECRET) {
    return reply.code(500).send({ error: 'LIVEKIT_CREDENTIALS_MISSING' });
  }

  const { streamId, username = '' } = request.body || {};
  const cleanStreamId = sanitizeText(streamId, 128);
  if (!cleanStreamId) {
    return reply.code(400).send({ error: 'STREAM_ID_REQUIRED' });
  }

  const { rows } = await pool.query('SELECT * FROM public.live_streams WHERE id = $1 LIMIT 1', [cleanStreamId]);
  const stream = rows[0];
  const grants = resolveLiveKitRoleAndGrants(stream, user.uid);
  if (!grants.allowed) {
    return reply.code(403).send({ error: grants.reason });
  }

  const at = new AccessToken(LIVEKIT_API_KEY, LIVEKIT_API_SECRET, {
    identity: user.uid,
    name: sanitizeText(username || user.name || `user_${user.uid.slice(0, 6)}`, 50),
    metadata: JSON.stringify({ role: grants.role }),
    ttl: '4h'
  });

  const allowedSources = [];
  if (grants.canPublishSources.includes('microphone')) allowedSources.push(TrackSource.MICROPHONE);
  if (grants.canPublishSources.includes('camera')) allowedSources.push(TrackSource.CAMERA);

  at.addGrant({
    roomJoin: true,
    room: grants.roomName,
    canPublish: grants.canPublish,
    canSubscribe: grants.canSubscribe,
    canPublishData: grants.canPublishData,
    canPublishSources: allowedSources
  });

  const token = await at.toJwt();
  return {
    token,
    roomName: grants.roomName,
    role: grants.role,
    canPublish: grants.canPublish,
    canPublishSources: grants.canPublishSources
  };
});

app.post('/functions/v1/live-actions', async (request, reply) => {
  const user = await requireFirebaseUser(request, reply);
  if (!user) return;
  const uid = user.uid;
  const body = request.body || {};
  const action = sanitizeText(body.action, 64);

  try {
    switch (action) {
      case 'start_stream': {
        const streamId = sanitizeText(body.streamId, 128) || randomUUID().replace(/-/g, '');
        const channelId = sanitizeText(body.channelId, 128);
        const isChannelLive = channelId.length > 0;
        const hostUsername = sanitizeText(body.hostUsername || `creator_${uid.slice(0, 6)}`, 50);
        const hostAvatarUrl = sanitizeText(body.hostAvatarUrl || '', 2000);
        const title = sanitizeText(body.title || `${hostUsername} LIVE`, 150);
        const channelName = sanitizeText(body.channelName, 120) || `vyora_${uid.slice(0, 8)}_${streamId.slice(0, 8)}`;

        const { rows } = await pool.query(
          `INSERT INTO public.live_streams (
              id, host_id, host_username, host_avatar_url, channel_name, channel_id,
              is_channel_live, title, is_active, viewer_count
           ) VALUES ($1, $2, $3, $4, $5, $6, $7, $8, TRUE, 1)
           ON CONFLICT (id) DO UPDATE SET
              title = EXCLUDED.title,
              is_active = TRUE,
              ended_at = NULL
           RETURNING *`,
          [streamId, uid, hostUsername, hostAvatarUrl, channelName, channelId, isChannelLive, title]
        );
        return { stream: rows[0] };
      }

      case 'end_stream': {
        const streamId = sanitizeText(body.streamId, 128);
        if (!streamId) return reply.code(400).send({ error: 'STREAM_ID_REQUIRED' });
        const { rows: existing } = await pool.query('SELECT * FROM public.live_streams WHERE id = $1', [streamId]);
        const stream = existing[0];
        if (!stream) return { ok: true, elapsedSec: 0, hostId: '' };

        let isAuthorized = stream.host_id === uid;
        if (!isAuthorized) {
          // Verify admin role or channel admin on Firebase when an admin ends a stream
          const adminSnap = await firestore.collection('admins').doc(uid).get().catch(() => null);
          isAuthorized = Boolean(adminSnap?.exists && adminSnap.get('isActive') !== false);
        }
        if (!isAuthorized) {
          return reply.code(403).send({ error: 'FORBIDDEN' });
        }

        const wasActive = Boolean(stream.is_active);
        const startedAtMs = stream.started_at ? new Date(stream.started_at).getTime() : 0;
        const { rows } = await pool.query(
          `UPDATE public.live_streams
           SET is_active = FALSE, active_pk_stream_id = '', ended_at = NOW()
           WHERE id = $1
           RETURNING *`,
          [streamId]
        );
        if (roomService && stream.channel_name) {
          roomService.deleteRoom(stream.channel_name).catch(() => {});
        }
        const elapsedSec =
          wasActive && startedAtMs > 0
            ? Math.min(86400, Math.max(1, Math.floor((Date.now() - startedAtMs) / 1000)))
            : 0;
        return { ok: true, stream: rows[0], hostId: stream.host_id, wasActive, elapsedSec };
      }

      case 'update_viewer_count': {
        const streamId = sanitizeText(body.streamId, 128);
        const step = Number(body.delta) >= 0 ? 1 : -1;
        await pool.query(
          `UPDATE public.live_streams
           SET viewer_count = GREATEST(0, viewer_count + $2)
           WHERE id = $1 AND is_active = TRUE`,
          [streamId, step]
        );
        return { ok: true };
      }

      case 'send_like': {
        const streamId = sanitizeText(body.streamId, 128);
        await pool.query(
          `UPDATE public.live_streams
           SET likes_count = likes_count + 1
           WHERE id = $1 AND is_active = TRUE`,
          [streamId]
        );
        return { ok: true };
      }

      case 'send_comment': {
        const streamId = sanitizeText(body.streamId, 128);
        const text = sanitizeText(body.text, 300);
        const username = sanitizeText(body.username || 'creator', 50);
        if (!streamId || !text) return reply.code(400).send({ error: 'INVALID_COMMENT' });
        const { rows: sRows } = await pool.query(
          'SELECT kicked_user_ids, is_active FROM public.live_streams WHERE id = $1',
          [streamId]
        );
        if (!sRows[0] || !sRows[0].is_active) return reply.code(409).send({ error: 'STREAM_ENDED' });
        if ((sRows[0].kicked_user_ids || []).includes(uid)) return reply.code(403).send({ error: 'USER_KICKED' });
        const id = randomUUID().replace(/-/g, '');
        await pool.query(
          `INSERT INTO public.live_comments (id, stream_id, user_id, username, text)
           VALUES ($1, $2, $3, $4, $5)`,
          [id, streamId, uid, username, text]
        );
        return { ok: true, id };
      }

      case 'request_speaker': {
        const streamId = sanitizeText(body.streamId, 128);
        const audioOnly = Boolean(body.audioOnly);
        const cleanName = sanitizeText(body.username || `user_${uid.slice(0, 6)}`, 50);
        const client = await pool.connect();
        try {
          await client.query('BEGIN');
          const { rows } = await client.query('SELECT * FROM public.live_streams WHERE id = $1 FOR UPDATE', [streamId]);
          const stream = rows[0];
          if (!stream || !stream.is_active) throw Object.assign(new Error('انتهى البث المباشر'), { statusCode: 409 });
          if ((stream.kicked_user_ids || []).includes(uid)) throw Object.assign(new Error('USER_KICKED'), { statusCode: 403 });
          if (audioOnly && stream.allow_audio_call_ins === false) {
            throw Object.assign(new Error('المذيع أوقف استقبال المداخلات الصوتية حالياً'), { statusCode: 409 });
          }
          const coHosts = stream.co_host_ids || [];
          if (uid === stream.host_id || coHosts.includes(uid)) {
            throw Object.assign(new Error('أنت متحدث بالفعل في هذا البث'), { statusCode: 409 });
          }
          if (coHosts.length >= MAX_CO_HOSTS) {
            throw Object.assign(new Error('البث مكتمل (الحد الأقصى ٤ متحدثين)'), { statusCode: 409 });
          }

          const updatedReqs = Array.from(new Set([...(stream.speaker_request_ids || []), uid])).slice(0, MAX_SPEAKER_REQUESTS);
          const updatedAudioReqs = audioOnly
            ? Array.from(new Set([...(stream.audio_request_ids || []), uid])).slice(0, MAX_SPEAKER_REQUESTS)
            : (stream.audio_request_ids || []).filter((id) => id !== uid);
          const namesMap = { ...(stream.speaker_request_names || {}), [uid]: cleanName };
          const boundedNames = Object.fromEntries(updatedReqs.map((k) => [k, namesMap[k] || 'Guest']));

          await client.query(
            `UPDATE public.live_streams
             SET speaker_request_ids = $2, speaker_request_names = $3::jsonb, audio_request_ids = $4
             WHERE id = $1`,
            [streamId, updatedReqs, JSON.stringify(boundedNames), updatedAudioReqs]
          );
          await client.query('COMMIT');
          return { ok: true, hostId: stream.host_id };
        } catch (err) {
          await client.query('ROLLBACK');
          return reply.code(err.statusCode || 400).send({ error: err.message });
        } finally {
          client.release();
        }
      }

      case 'cancel_speaker_request': {
        const streamId = sanitizeText(body.streamId, 128);
        const client = await pool.connect();
        try {
          await client.query('BEGIN');
          const { rows } = await client.query('SELECT * FROM public.live_streams WHERE id = $1 FOR UPDATE', [streamId]);
          const stream = rows[0];
          if (stream) {
            const reqs = (stream.speaker_request_ids || []).filter((id) => id !== uid);
            const audioReqs = (stream.audio_request_ids || []).filter((id) => id !== uid);
            const names = { ...(stream.speaker_request_names || {}) };
            delete names[uid];
            await client.query(
              `UPDATE public.live_streams
               SET speaker_request_ids = $2, speaker_request_names = $3::jsonb, audio_request_ids = $4
               WHERE id = $1`,
              [streamId, reqs, JSON.stringify(names), audioReqs]
            );
          }
          await client.query('COMMIT');
          return { ok: true };
        } catch (err) {
          await client.query('ROLLBACK');
          throw err;
        } finally {
          client.release();
        }
      }

      case 'decline_speaker_request': {
        const streamId = sanitizeText(body.streamId, 128);
        const targetUserId = sanitizeText(body.targetUserId, 128);
        const client = await pool.connect();
        try {
          await client.query('BEGIN');
          const { rows } = await client.query('SELECT * FROM public.live_streams WHERE id = $1 FOR UPDATE', [streamId]);
          const stream = rows[0];
          if (!stream || stream.host_id !== uid) {
            await client.query('ROLLBACK');
            return reply.code(403).send({ error: 'Only host can manage speaker requests' });
          }
          const reqs = (stream.speaker_request_ids || []).filter((id) => id !== targetUserId);
          const audioReqs = (stream.audio_request_ids || []).filter((id) => id !== targetUserId);
          const names = { ...(stream.speaker_request_names || {}) };
          delete names[targetUserId];
          await client.query(
            `UPDATE public.live_streams
             SET speaker_request_ids = $2, speaker_request_names = $3::jsonb, audio_request_ids = $4
             WHERE id = $1`,
            [streamId, reqs, JSON.stringify(names), audioReqs]
          );
          await client.query('COMMIT');
          return { ok: true };
        } finally {
          client.release();
        }
      }

      case 'set_audio_callin_settings': {
        const streamId = sanitizeText(body.streamId, 128);
        const allowAudioCallIns = Boolean(body.allowAudioCallIns);
        const hostAskingAudioInput = Boolean(body.hostAskingAudioInput) && allowAudioCallIns;
        const { rows } = await pool.query(
          `UPDATE public.live_streams
           SET allow_audio_call_ins = $3, host_asking_audio_input = $4
           WHERE id = $1 AND host_id = $2
           RETURNING id`,
          [streamId, uid, allowAudioCallIns, hostAskingAudioInput]
        );
        if (!rows[0]) return reply.code(403).send({ error: 'Only host can manage audio call-ins' });
        return { ok: true };
      }

      case 'approve_cohost': {
        const streamId = sanitizeText(body.streamId, 128);
        const targetUserId = sanitizeText(body.targetUserId, 128);
        const targetUsername = sanitizeText(body.targetUsername || `guest_${targetUserId.slice(0, 5)}`, 50);
        const targetAvatarUrl = sanitizeText(body.targetAvatarUrl || '', 2000);
        const hostUsername = sanitizeText(body.hostUsername || 'Host', 50);
        if (!targetUserId || targetUserId === uid) return reply.code(400).send({ error: 'INVALID_TARGET' });

        const client = await pool.connect();
        try {
          await client.query('BEGIN');
          const { rows } = await client.query('SELECT * FROM public.live_streams WHERE id = $1 FOR UPDATE', [streamId]);
          const stream = rows[0];
          if (!stream || stream.host_id !== uid || !stream.is_active) {
            throw Object.assign(new Error('Only active host can add co-hosts'), { statusCode: 403 });
          }
          if ((stream.kicked_user_ids || []).includes(targetUserId)) {
            throw Object.assign(new Error('User is kicked from this stream'), { statusCode: 403 });
          }
          const existingCoHosts = stream.co_host_ids || [];
          if (!existingCoHosts.includes(targetUserId) && existingCoHosts.length >= MAX_CO_HOSTS) {
            throw Object.assign(new Error('MAX_SPEAKERS_REACHED'), { statusCode: 409 });
          }

          const existingAudioReqs = stream.audio_request_ids || [];
          const resolvedAudioOnly =
            body.audioOnly !== undefined && body.audioOnly !== null
              ? Boolean(body.audioOnly)
              : existingAudioReqs.includes(targetUserId);

          const updatedCoHosts = Array.from(new Set([...existingCoHosts, targetUserId])).slice(0, MAX_CO_HOSTS);
          const updatedAudioSpeakers = resolvedAudioOnly
            ? Array.from(new Set([...(stream.audio_only_speaker_ids || []), targetUserId])).filter((id) =>
                updatedCoHosts.includes(id)
              )
            : (stream.audio_only_speaker_ids || []).filter((id) => updatedCoHosts.includes(id) && id !== targetUserId);

          const coNames = { ...(stream.co_host_names || {}), [targetUserId]: targetUsername };
          const coAvatars = { ...(stream.co_host_avatars || {}), [targetUserId]: targetAvatarUrl };
          const filteredCoNames = Object.fromEntries(updatedCoHosts.map((k) => [k, coNames[k] || 'Guest']));
          const filteredCoAvatars = Object.fromEntries(updatedCoHosts.map((k) => [k, coAvatars[k] || '']));
          const reqs = (stream.speaker_request_ids || []).filter((id) => id !== targetUserId);
          const reqNames = { ...(stream.speaker_request_names || {}) };
          delete reqNames[targetUserId];
          const audioReqs = existingAudioReqs.filter((id) => id !== targetUserId);

          const { rows: updatedRows } = await client.query(
            `UPDATE public.live_streams
             SET co_host_ids = $2, co_host_names = $3::jsonb, co_host_avatars = $4::jsonb,
                 audio_only_speaker_ids = $5, speaker_request_ids = $6, speaker_request_names = $7::jsonb,
                 audio_request_ids = $8
             WHERE id = $1
             RETURNING *`,
            [
              streamId,
              updatedCoHosts,
              JSON.stringify(filteredCoNames),
              JSON.stringify(filteredCoAvatars),
              updatedAudioSpeakers,
              reqs,
              JSON.stringify(reqNames),
              audioReqs
            ]
          );

          const joinText = resolvedAudioOnly
            ? `📞 انضم @${targetUsername} في مداخلة صوتية!`
            : `🎙️ انضم @${targetUsername} للبث كمشارك!`;
          await client.query(
            `INSERT INTO public.live_comments (id, stream_id, user_id, username, text)
             VALUES ($1, $2, $3, $4, $5)`,
            [randomUUID().replace(/-/g, ''), streamId, uid, hostUsername, joinText]
          );
          await client.query('COMMIT');
          await syncLiveKitParticipantPermissions(updatedRows[0], targetUserId, false);
          return { ok: true };
        } catch (err) {
          await client.query('ROLLBACK');
          return reply.code(err.statusCode || 400).send({ error: err.message });
        } finally {
          client.release();
        }
      }

      case 'remove_cohost': {
        const streamId = sanitizeText(body.streamId, 128);
        const targetUserId = sanitizeText(body.targetUserId, 128);
        const client = await pool.connect();
        try {
          await client.query('BEGIN');
          const { rows } = await client.query('SELECT * FROM public.live_streams WHERE id = $1 FOR UPDATE', [streamId]);
          const stream = rows[0];
          if (!stream) {
            await client.query('ROLLBACK');
            return { ok: true };
          }
          if (uid !== stream.host_id && uid !== targetUserId) {
            await client.query('ROLLBACK');
            return reply.code(403).send({ error: 'Not authorized to remove speaker' });
          }
          const updatedCoHosts = (stream.co_host_ids || []).filter((id) => id !== targetUserId);
          const updatedAudioSpeakers = (stream.audio_only_speaker_ids || []).filter((id) => id !== targetUserId);
          const coNames = { ...(stream.co_host_names || {}) };
          const coAvatars = { ...(stream.co_host_avatars || {}) };
          delete coNames[targetUserId];
          delete coAvatars[targetUserId];
          const { rows: updatedRows } = await client.query(
            `UPDATE public.live_streams
             SET co_host_ids = $2, co_host_names = $3::jsonb, co_host_avatars = $4::jsonb,
                 audio_only_speaker_ids = $5
             WHERE id = $1
             RETURNING *`,
            [streamId, updatedCoHosts, JSON.stringify(coNames), JSON.stringify(coAvatars), updatedAudioSpeakers]
          );
          await client.query('COMMIT');
          await syncLiveKitParticipantPermissions(updatedRows[0], targetUserId, false);
          return { ok: true };
        } finally {
          client.release();
        }
      }

      case 'kick_viewer': {
        const streamId = sanitizeText(body.streamId, 128);
        const targetUserId = sanitizeText(body.targetUserId, 128);
        const targetUsername = sanitizeText(body.targetUsername || targetUserId.slice(0, 6), 50);
        const actorUsername = sanitizeText(body.actorUsername || 'Host', 50);
        if (!targetUserId || targetUserId === uid) return reply.code(400).send({ error: 'Cannot kick host' });

        const client = await pool.connect();
        try {
          await client.query('BEGIN');
          const { rows } = await client.query('SELECT * FROM public.live_streams WHERE id = $1 FOR UPDATE', [streamId]);
          const stream = rows[0];
          if (!stream || stream.host_id !== uid) {
            await client.query('ROLLBACK');
            return reply.code(403).send({ error: 'Only stream host can remove viewers' });
          }
          const existingKicked = stream.kicked_user_ids || [];
          const updatedKicked = Array.from(new Set([...existingKicked, targetUserId])).slice(0, MAX_KICKED_USERS);
          const nextViewers =
            !existingKicked.includes(targetUserId) && Number(stream.viewer_count) > 1
              ? Number(stream.viewer_count) - 1
              : Number(stream.viewer_count);
          const coHosts = (stream.co_host_ids || []).filter((id) => id !== targetUserId);
          const coNames = { ...(stream.co_host_names || {}) };
          const coAvatars = { ...(stream.co_host_avatars || {}) };
          delete coNames[targetUserId];
          delete coAvatars[targetUserId];
          const reqs = (stream.speaker_request_ids || []).filter((id) => id !== targetUserId);
          const reqNames = { ...(stream.speaker_request_names || {}) };
          delete reqNames[targetUserId];

          const { rows: updatedRows } = await client.query(
            `UPDATE public.live_streams
             SET kicked_user_ids = $2, viewer_count = $3, co_host_ids = $4,
                 co_host_names = $5::jsonb, co_host_avatars = $6::jsonb,
                 speaker_request_ids = $7, speaker_request_names = $8::jsonb
             WHERE id = $1
             RETURNING *`,
            [
              streamId,
              updatedKicked,
              nextViewers,
              coHosts,
              JSON.stringify(coNames),
              JSON.stringify(coAvatars),
              reqs,
              JSON.stringify(reqNames)
            ]
          );
          await client.query(
            `INSERT INTO public.live_comments (id, stream_id, user_id, username, text)
             VALUES ($1, $2, $3, $4, $5)`,
            [randomUUID().replace(/-/g, ''), streamId, uid, actorUsername, `⛔ تم طرد @${targetUsername} من البث`]
          );
          await client.query('COMMIT');
          await syncLiveKitParticipantPermissions(updatedRows[0], targetUserId, true);
          return { ok: true };
        } finally {
          client.release();
        }
      }

      case 'send_battle_invite': {
        const battleStreamId = sanitizeText(body.battleStreamId, 128);
        const toUserId = sanitizeText(body.toUserId, 128);
        if (!toUserId || toUserId === uid) return reply.code(400).send({ error: 'لا يمكنك دعوة نفسك لتحدي PK' });
        const inviteId = randomUUID().replace(/-/g, '');
        const durationSec = Math.min(600, Math.max(30, Math.trunc(Number(body.durationSec) || 180)));
        await pool.query(
          `INSERT INTO public.live_battle_invites (
              id, battle_stream_id, from_host_id, from_host_username, from_host_avatar_url,
              to_user_id, to_username, to_avatar_url, to_stream_id, duration_sec, status, battle_id
           ) VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,'pending','')`,
          [
            inviteId,
            battleStreamId,
            uid,
            sanitizeText(body.fromHostUsername || 'Host', 50),
            sanitizeText(body.fromHostAvatarUrl || '', 2000),
            toUserId,
            sanitizeText(body.toUsername || 'Challenger', 50),
            sanitizeText(body.toAvatarUrl || '', 2000),
            sanitizeText(body.toStreamId || '', 128),
            durationSec
          ]
        );
        return { inviteId };
      }

      case 'respond_battle_invite': {
        const inviteId = sanitizeText(body.inviteId, 128);
        const accept = Boolean(body.accept);
        const linkedStream = sanitizeText(body.linkedStreamId || '', 128);
        const { rows } = await pool.query('SELECT * FROM public.live_battle_invites WHERE id = $1', [inviteId]);
        const invite = rows[0];
        if (!invite || invite.to_user_id !== uid) return reply.code(403).send({ error: 'FORBIDDEN' });
        await pool.query('UPDATE public.live_battle_invites SET status = $2 WHERE id = $1', [
          inviteId,
          accept ? 'accepted' : 'declined'
        ]);
        if (accept && linkedStream && linkedStream !== invite.battle_stream_id) {
          await pool.query('UPDATE public.live_streams SET active_pk_stream_id = $2 WHERE id = $1', [
            linkedStream,
            invite.battle_stream_id
          ]);
        }
        return { ok: true };
      }

      case 'clear_accepted_battle_invite': {
        const inviteId = sanitizeText(body.inviteId, 128);
        await pool.query(
          'DELETE FROM public.live_battle_invites WHERE id = $1 AND (from_host_id = $2 OR to_user_id = $2)',
          [inviteId, uid]
        );
        return { ok: true };
      }

      case 'start_battle': {
        const streamId = sanitizeText(body.streamId, 128);
        const host2Id = sanitizeText(body.host2Id, 128);
        if (!streamId || !host2Id || host2Id === uid) {
          return reply.code(400).send({ error: 'اختر منافساً صالحاً لبدء التحدي' });
        }
        const durationSec = Math.min(600, Math.max(30, Math.trunc(Number(body.durationSec) || 180)));
        const battleId = randomUUID().replace(/-/g, '');
        const nowMs = Date.now();
        const client = await pool.connect();
        try {
          await client.query('BEGIN');
          await client.query(
            `UPDATE public.live_battles SET status = 'ended', remaining_sec = 0
             WHERE stream_id = $1 AND status IN ('active', 'result')`,
            [streamId]
          );
          await client.query(
            `INSERT INTO public.live_battles (
                id, stream_id, host1_id, host1_username, host1_avatar_url,
                host2_id, host2_username, host2_avatar_url, host2_stream_id,
                duration_sec, remaining_sec, status, started_at_ms
             ) VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$10,'active',$11)`,
            [
              battleId,
              streamId,
              uid,
              sanitizeText(body.host1Username || 'Host 1', 50),
              sanitizeText(body.host1AvatarUrl || '', 2000),
              host2Id,
              sanitizeText(body.host2Username || 'Challenger', 50),
              sanitizeText(body.host2AvatarUrl || '', 2000),
              sanitizeText(body.host2StreamId || '', 128),
              durationSec,
              nowMs
            ]
          );
          await client.query('COMMIT');
          return { battleId };
        } finally {
          client.release();
        }
      }

      case 'send_tap_batch': {
        const streamId = sanitizeText(body.streamId, 128);
        const battleId = sanitizeText(body.battleId, 128);
        const isHost1 = Boolean(body.isHost1);
        const count = Math.min(50, Math.max(1, Math.trunc(Number(body.tapCount) || 1)));
        const sql = isHost1
          ? `UPDATE public.live_battles SET score1 = score1 + $3, taps1 = taps1 + $3 WHERE id = $1 AND stream_id = $2 AND status = 'active'`
          : `UPDATE public.live_battles SET score2 = score2 + $3, taps2 = taps2 + $3 WHERE id = $1 AND stream_id = $2 AND status = 'active'`;
        await pool.query(sql, [battleId, streamId, count]);
        return { ok: true };
      }

      case 'settle_battle_result':
      case 'end_battle': {
        const streamId = sanitizeText(body.streamId, 128);
        const battleId = sanitizeText(body.battleId, 128);
        const requestedWinner = sanitizeText(body.winnerId || '', 128);
        const host2StreamId = sanitizeText(body.host2StreamId || '', 128);
        const nextStatus = action === 'settle_battle_result' ? 'result' : 'ended';
        const nowMs = Date.now();
        const client = await pool.connect();
        try {
          await client.query('BEGIN');
          const { rows } = await client.query(
            'SELECT * FROM public.live_battles WHERE id = $1 AND stream_id = $2 FOR UPDATE',
            [battleId, streamId]
          );
          const battle = rows[0];
          if (!battle) {
            await client.query('ROLLBACK');
            return { ok: true };
          }
          const winnerId = requestedWinner || resolveWinnerId(battle);
          await client.query(
            `UPDATE public.live_battles SET status = $3, remaining_sec = 0, winner_id = $4, ended_at_ms = $5
             WHERE id = $1 AND stream_id = $2`,
            [battleId, streamId, nextStatus, winnerId, nowMs]
          );
          await client.query(
            `INSERT INTO public.battle_history (
                id, stream_id, host1_id, host1_username, host2_id, host2_username,
                score1, score2, taps1, taps2, gifts_score1, gifts_score2,
                duration_sec, winner_id, started_at_ms, ended_at_ms
             ) VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,$12,$13,$14,$15,$16)
             ON CONFLICT (id) DO UPDATE SET
                score1 = EXCLUDED.score1,
                score2 = EXCLUDED.score2,
                taps1 = EXCLUDED.taps1,
                taps2 = EXCLUDED.taps2,
                gifts_score1 = EXCLUDED.gifts_score1,
                gifts_score2 = EXCLUDED.gifts_score2,
                winner_id = EXCLUDED.winner_id,
                ended_at_ms = EXCLUDED.ended_at_ms`,
            [
              battle.id,
              streamId,
              battle.host1_id,
              battle.host1_username,
              battle.host2_id,
              battle.host2_username,
              battle.score1,
              battle.score2,
              battle.taps1,
              battle.taps2,
              battle.gifts_score1,
              battle.gifts_score2,
              battle.duration_sec,
              winnerId,
              battle.started_at_ms,
              nowMs
            ]
          );
          if (action === 'end_battle') {
            const remoteStreamId = host2StreamId || battle.host2_stream_id || '';
            if (remoteStreamId && remoteStreamId !== streamId) {
              await client.query("UPDATE public.live_streams SET active_pk_stream_id = '' WHERE id = $1", [
                remoteStreamId
              ]);
            }
          }
          await client.query('COMMIT');
          return { ok: true, winnerId };
        } finally {
          client.release();
        }
      }

      default:
        return reply.code(400).send({ error: 'UNKNOWN_ACTION' });
    }
  } catch (err) {
    request.log.error({ err, action }, 'Live action failed');
    return reply.code(500).send({ error: err.message || 'INTERNAL_ERROR' });
  }
});

/**
 * Secure Server-Side Gift Bridge:
 * 1) Verifies Firebase ID Token.
 * 2) Checks active stream in PostgreSQL.
 * 3) Atomically settles sender wallet, host wallet, app_revenue & agency commission in Firebase Firestore.
 * 4) Persists live_gifts + stream totals + PK battle score in PostgreSQL.
 */
app.post('/functions/v1/live-gift', async (request, reply) => {
  const user = await requireFirebaseUser(request, reply);
  if (!user) return;
  const uid = user.uid;
  const body = request.body || {};

  const streamId = sanitizeText(body.streamId, 128);
  const giftId = sanitizeText(body.giftId, 60);
  const giftName = sanitizeText(body.giftName || 'Gift', 80);
  const giftEmoji = sanitizeText(body.giftEmoji || '🎁', 20);
  const senderUsername = sanitizeText(body.senderUsername || `viewer_${uid.slice(0, 6)}`, 50);
  const senderAvatarUrl = sanitizeText(body.senderAvatarUrl || '', 2000);
  const pointsCost = Number(body.pointsCost || 10);
  const pointValueUsd = Number(body.pointValueUsd || 0.01);
  const hostSharePercent = Number(body.hostSharePercent ?? 75);
  const activeBattleStreamId = sanitizeText(body.activeBattleStreamId || '', 128);
  const activeBattleId = sanitizeText(body.activeBattleId || '', 128);
  const battleTargetIsHost1 = body.battleTargetIsHost1 !== false;

  const { rows: sRows } = await pool.query('SELECT * FROM public.live_streams WHERE id = $1 LIMIT 1', [streamId]);
  const stream = sRows[0];
  if (!stream || !stream.is_active) {
    return reply.code(409).send({ error: 'انتهى البث المباشر' });
  }
  if (!stream.host_id || stream.host_id === uid) {
    return reply.code(400).send({ error: 'لا يمكنك إرسال هدية لبثك الشخصي' });
  }

  const split = calculateGiftSplit(pointsCost, pointValueUsd, hostSharePercent);
  const cost = split.grossPoints;
  const giftRecordId = randomUUID().replace(/-/g, '');
  const nowServerTs = admin.firestore.FieldValue.serverTimestamp();

  const senderWalletRef = firestore.collection('wallets').doc(uid);
  const hostWalletRef = firestore.collection('wallets').doc(stream.host_id);
  const senderTxRef = senderWalletRef.collection('transactions').doc(randomUUID().replace(/-/g, ''));
  const hostTxRef = hostWalletRef.collection('transactions').doc(randomUUID().replace(/-/g, ''));
  const appRevenueRef = firestore.collection('app_revenue').doc(giftRecordId);
  const agencyMemberRef = firestore.collection('agency_members').doc(stream.host_id);
  const agencyLedgerRef = firestore.collection('agency_ledger').doc(giftRecordId);

  try {
    await firestore.runTransaction(async (tx) => {
      const [senderWalletSnap, hostWalletSnap, memberSnap] = await Promise.all([
        tx.get(senderWalletRef),
        tx.get(hostWalletRef),
        tx.get(agencyMemberRef)
      ]);
      const linkedAgencyId =
        memberSnap.exists && memberSnap.get('status') === 'active'
          ? String(memberSnap.get('agencyId') || '')
          : '';
      const agencyRef = linkedAgencyId ? firestore.collection('agencies').doc(linkedAgencyId) : null;
      const agencySnap = agencyRef ? await tx.get(agencyRef) : null;

      const currentPoints = Math.max(0, Number(senderWalletSnap.get('points') || 0));
      const currentBalanceUsd = Math.max(0, Number(senderWalletSnap.get('balanceUsd') || 0));
      if (!senderWalletSnap.exists || currentPoints < cost) {
        throw new Error(`INSUFFICIENT_BALANCE:${currentPoints}:${cost}`);
      }

      const newSenderPoints = Math.max(0, currentPoints - cost);
      const newSenderUsd = round4(Math.max(0, currentBalanceUsd - split.grossAmountUsd));

      const curHostPoints = Math.max(0, Number(hostWalletSnap.get('points') || 0));
      const curHostUsd = Math.max(0, Number(hostWalletSnap.get('balanceUsd') || 0));
      const curHostTotalUsd = Math.max(0, Number(hostWalletSnap.get('totalEarnedUsd') || 0));
      const newHostPoints = curHostPoints + split.hostPointsEarned;
      const newHostUsd = round4(curHostUsd + split.hostAmountUsd);
      const newHostTotalUsd = round4(curHostTotalUsd + split.hostAmountUsd);

      tx.update(senderWalletRef, {
        points: newSenderPoints,
        balanceUsd: newSenderUsd,
        updatedAt: nowServerTs
      });
      tx.set(senderTxRef, {
        userId: uid,
        type: 'live_gift_sent',
        pointsDelta: -cost,
        amountDelta: -split.grossAmountUsd,
        description: sanitizeText(`إرسال هدية ${giftEmoji} ${giftName} إلى @${stream.host_username}`, 300),
        streamId: stream.id,
        giftId: giftRecordId,
        status: 'completed',
        createdAt: nowServerTs
      });

      if (hostWalletSnap.exists) {
        tx.update(hostWalletRef, {
          points: newHostPoints,
          balanceUsd: newHostUsd,
          totalEarnedUsd: newHostTotalUsd,
          lastGiftStreamId: stream.id,
          lastGiftId: giftRecordId,
          updatedAt: nowServerTs
        });
      } else {
        tx.set(hostWalletRef, {
          userId: stream.host_id,
          points: split.hostPointsEarned,
          balanceUsd: split.hostAmountUsd,
          totalEarnedUsd: split.hostAmountUsd,
          lastGiftStreamId: stream.id,
          lastGiftId: giftRecordId,
          updatedAt: nowServerTs
        });
      }
      tx.set(hostTxRef, {
        userId: stream.host_id,
        type: 'live_gift_received',
        pointsDelta: split.hostPointsEarned,
        amountDelta: split.hostAmountUsd,
        description: sanitizeText(`هدية ${giftEmoji} ${giftName} من @${senderUsername} (${split.hostSharePercent}%)`, 300),
        streamId: stream.id,
        giftId: giftRecordId,
        status: 'completed',
        createdAt: nowServerTs
      });
      tx.set(appRevenueRef, {
        giftId: giftRecordId,
        streamId: stream.id,
        senderId: uid,
        hostId: stream.host_id,
        grossPoints: cost,
        hostPoints: split.hostPointsEarned,
        appPointsEarned: split.appPointsEarned,
        appSharePercent: split.appSharePercent,
        amountUsd: split.appAmountUsd,
        createdAt: nowServerTs
      });

      if (agencyRef && agencySnap && agencySnap.exists && agencySnap.get('status') === 'active') {
        const commissionPercent = Math.min(50, Math.max(0, Number(agencySnap.get('commissionPercent') ?? 10)));
        const commissionPts = calculateAgencyCommissionPoints(cost, commissionPercent);
        const commissionUsd = round4(commissionPts * Math.min(1, Math.max(0.0001, pointValueUsd)));
        const monthKey = currentCairoMonthKey();
        const managerUid = String(agencySnap.get('managerUserId') || '');
        const agencyName = sanitizeText(agencySnap.get('name') || stream.host_username, 100);

        const prevMemberMonth = String(memberSnap.get('monthKey') || '');
        const nextMemberMonthGifts =
          prevMemberMonth === monthKey ? Number(memberSnap.get('monthGiftPoints') || 0) + cost : cost;
        const prevAgencyMonth = String(agencySnap.get('monthKey') || '');
        const nextAgencyMonthGifts =
          prevAgencyMonth === monthKey ? Number(agencySnap.get('monthGiftPoints') || 0) + cost : cost;

        tx.update(agencyMemberRef, {
          monthKey,
          monthGiftPoints: nextMemberMonthGifts,
          totalGiftsCount: Number(memberSnap.get('totalGiftsCount') || 0) + 1,
          totalGiftPoints: Number(memberSnap.get('totalGiftPoints') || 0) + cost,
          hostEarningsPoints: Number(memberSnap.get('hostEarningsPoints') || 0) + split.hostPointsEarned,
          agencyCommissionPoints: Number(memberSnap.get('agencyCommissionPoints') || 0) + commissionPts,
          lastGiftStreamId: stream.id,
          lastGiftId: giftRecordId,
          updatedAt: nowServerTs
        });
        tx.update(agencyRef, {
          monthKey,
          monthGiftPoints: nextAgencyMonthGifts,
          totalGiftPoints: Number(agencySnap.get('totalGiftPoints') || 0) + cost,
          totalCommissionPoints: Number(agencySnap.get('totalCommissionPoints') || 0) + commissionPts,
          totalEarnedPoints: Number(agencySnap.get('totalEarnedPoints') || 0) + commissionPts,
          availableBalancePoints: Number(agencySnap.get('availableBalancePoints') || 0) + commissionPts,
          lastGiftStreamId: stream.id,
          lastGiftId: giftRecordId,
          updatedAt: nowServerTs
        });
        tx.set(agencyLedgerRef, {
          agencyId: linkedAgencyId,
          agencyName,
          managerUserId: managerUid,
          type: 'commission',
          monthKey,
          hostUserId: stream.host_id,
          hostUsername: sanitizeText(stream.host_username, 50),
          senderId: uid,
          streamId: stream.id,
          giftId: giftRecordId,
          grossPoints: cost,
          ratePercent: commissionPercent,
          pointsAmount: commissionPts,
          amountUsd: commissionUsd,
          description: sanitizeText(`عمولة هدية ${giftEmoji} (${commissionPercent}%) من بث @${stream.host_username}`, 400),
          status: 'credited',
          createdBy: uid,
          createdAt: nowServerTs
        });
      }
    });
  } catch (err) {
    const msg = String(err?.message || 'WALLET_SETTLEMENT_FAILED');
    return reply.code(msg.startsWith('INSUFFICIENT_BALANCE') ? 402 : 400).send({ error: msg });
  }

  // Persist gift record + stream gift totals + active PK battle points in PostgreSQL
  const pgClient = await pool.connect();
  try {
    await pgClient.query('BEGIN');
    const { rows: giftRows } = await pgClient.query(
      `INSERT INTO public.live_gifts (
          id, stream_id, sender_id, sender_username, sender_avatar_url, host_id,
          gift_id, gift_name, gift_emoji, points_cost, amount_usd, gross_amount_usd,
          host_share_percent, host_points_earned, host_amount_usd,
          app_share_percent, app_points_earned, app_amount_usd
       ) VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,$12,$13,$14,$15,$16,$17,$18)
       RETURNING *`,
      [
        giftRecordId,
        stream.id,
        uid,
        senderUsername,
        senderAvatarUrl,
        stream.host_id,
        giftId,
        giftName,
        giftEmoji,
        cost,
        split.grossAmountUsd,
        split.grossAmountUsd,
        split.hostSharePercent,
        split.hostPointsEarned,
        split.hostAmountUsd,
        split.appSharePercent,
        split.appPointsEarned,
        split.appAmountUsd
      ]
    );
    await pgClient.query(
      `UPDATE public.live_streams
       SET gifts_count = gifts_count + 1, gifts_points_total = gifts_points_total + $2
       WHERE id = $1`,
      [stream.id, cost]
    );
    if (activeBattleId) {
      const battleStream = activeBattleStreamId || stream.id;
      const battleSql = battleTargetIsHost1
        ? `UPDATE public.live_battles
           SET score1 = score1 + $3, gifts_score1 = gifts_score1 + $3, last_gift_id = $4
           WHERE id = $1 AND stream_id = $2 AND status = 'active'`
        : `UPDATE public.live_battles
           SET score2 = score2 + $3, gifts_score2 = gifts_score2 + $3, last_gift_id = $4
           WHERE id = $1 AND stream_id = $2 AND status = 'active'`;
      await pgClient.query(battleSql, [activeBattleId, battleStream, cost, giftRecordId]);
    }
    await pgClient.query('COMMIT');
    return { gift: giftRows[0] };
  } finally {
    pgClient.release();
  }
});

app.listen({ port: PORT, host: '0.0.0.0' }).catch((err) => {
  app.log.error(err);
  process.exit(1);
});
