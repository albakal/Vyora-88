-- ============================================================================
-- VYORA Independent Live-Streaming Database Schema (PostgreSQL / Supabase)
-- Scope: ONLY Live Streaming & PK Battles.
-- Users, Videos, Wallets, Agencies, Channels & Notifications remain in Firebase.
-- ============================================================================

CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- 1) Live Streams Room State
CREATE TABLE IF NOT EXISTS public.live_streams (
    id TEXT PRIMARY KEY,
    host_id TEXT NOT NULL,
    host_username TEXT NOT NULL DEFAULT '',
    host_avatar_url TEXT NOT NULL DEFAULT '',
    channel_name TEXT NOT NULL DEFAULT '',
    channel_id TEXT NOT NULL DEFAULT '',
    is_channel_live BOOLEAN NOT NULL DEFAULT FALSE,
    title TEXT NOT NULL DEFAULT '',
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    viewer_count BIGINT NOT NULL DEFAULT 1 CHECK (viewer_count >= 0),
    likes_count BIGINT NOT NULL DEFAULT 0 CHECK (likes_count >= 0),
    gifts_count BIGINT NOT NULL DEFAULT 0 CHECK (gifts_count >= 0),
    gifts_points_total BIGINT NOT NULL DEFAULT 0 CHECK (gifts_points_total >= 0),
    kicked_user_ids TEXT[] NOT NULL DEFAULT '{}',
    co_host_ids TEXT[] NOT NULL DEFAULT '{}',
    co_host_names JSONB NOT NULL DEFAULT '{}'::jsonb,
    co_host_avatars JSONB NOT NULL DEFAULT '{}'::jsonb,
    speaker_request_ids TEXT[] NOT NULL DEFAULT '{}',
    speaker_request_names JSONB NOT NULL DEFAULT '{}'::jsonb,
    audio_only_speaker_ids TEXT[] NOT NULL DEFAULT '{}',
    audio_request_ids TEXT[] NOT NULL DEFAULT '{}',
    allow_audio_call_ins BOOLEAN NOT NULL DEFAULT TRUE,
    host_asking_audio_input BOOLEAN NOT NULL DEFAULT FALSE,
    active_pk_stream_id TEXT NOT NULL DEFAULT '',
    started_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    ended_at TIMESTAMPTZ NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_live_streams_active_public
    ON public.live_streams (is_active, is_channel_live, viewer_count DESC);
CREATE INDEX IF NOT EXISTS idx_live_streams_channel_id
    ON public.live_streams (channel_id) WHERE channel_id <> '';
CREATE INDEX IF NOT EXISTS idx_live_streams_host_id
    ON public.live_streams (host_id);
CREATE INDEX IF NOT EXISTS idx_live_streams_started_at
    ON public.live_streams (started_at DESC);

-- 2) Live Comments
CREATE TABLE IF NOT EXISTS public.live_comments (
    id TEXT PRIMARY KEY,
    stream_id TEXT NOT NULL REFERENCES public.live_streams(id) ON DELETE CASCADE,
    user_id TEXT NOT NULL,
    username TEXT NOT NULL DEFAULT '',
    text TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_live_comments_stream_created
    ON public.live_comments (stream_id, created_at ASC);

-- 3) Live Gifts Ledger (Mirror of settled Firebase wallet gift transactions for Live Room display)
CREATE TABLE IF NOT EXISTS public.live_gifts (
    id TEXT PRIMARY KEY,
    stream_id TEXT NOT NULL REFERENCES public.live_streams(id) ON DELETE CASCADE,
    sender_id TEXT NOT NULL,
    sender_username TEXT NOT NULL DEFAULT '',
    sender_avatar_url TEXT NOT NULL DEFAULT '',
    host_id TEXT NOT NULL,
    gift_id TEXT NOT NULL,
    gift_name TEXT NOT NULL DEFAULT '',
    gift_emoji TEXT NOT NULL DEFAULT '🎁',
    points_cost BIGINT NOT NULL DEFAULT 10,
    amount_usd DOUBLE PRECISION NOT NULL DEFAULT 0,
    gross_amount_usd DOUBLE PRECISION NOT NULL DEFAULT 0,
    host_share_percent BIGINT NOT NULL DEFAULT 75,
    host_points_earned BIGINT NOT NULL DEFAULT 0,
    host_amount_usd DOUBLE PRECISION NOT NULL DEFAULT 0,
    app_share_percent BIGINT NOT NULL DEFAULT 25,
    app_points_earned BIGINT NOT NULL DEFAULT 0,
    app_amount_usd DOUBLE PRECISION NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_live_gifts_stream_created
    ON public.live_gifts (stream_id, created_at DESC);

-- 4) Active & Recent PK Battles per Stream
CREATE TABLE IF NOT EXISTS public.live_battles (
    id TEXT PRIMARY KEY,
    stream_id TEXT NOT NULL REFERENCES public.live_streams(id) ON DELETE CASCADE,
    host1_id TEXT NOT NULL,
    host1_username TEXT NOT NULL DEFAULT '',
    host1_avatar_url TEXT NOT NULL DEFAULT '',
    host2_id TEXT NOT NULL,
    host2_username TEXT NOT NULL DEFAULT '',
    host2_avatar_url TEXT NOT NULL DEFAULT '',
    host2_stream_id TEXT NOT NULL DEFAULT '',
    score1 BIGINT NOT NULL DEFAULT 0,
    score2 BIGINT NOT NULL DEFAULT 0,
    taps1 BIGINT NOT NULL DEFAULT 0,
    taps2 BIGINT NOT NULL DEFAULT 0,
    gifts_score1 BIGINT NOT NULL DEFAULT 0,
    gifts_score2 BIGINT NOT NULL DEFAULT 0,
    duration_sec BIGINT NOT NULL DEFAULT 180,
    remaining_sec BIGINT NOT NULL DEFAULT 180,
    status TEXT NOT NULL DEFAULT 'active' CHECK (status IN ('active', 'result', 'ended')),
    winner_id TEXT NOT NULL DEFAULT '',
    last_gift_id TEXT NOT NULL DEFAULT '',
    started_at_ms BIGINT NOT NULL DEFAULT 0,
    ended_at_ms BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_live_battles_stream_status
    ON public.live_battles (stream_id, status, started_at_ms DESC);

-- 5) PK Battle Invites
CREATE TABLE IF NOT EXISTS public.live_battle_invites (
    id TEXT PRIMARY KEY,
    battle_stream_id TEXT NOT NULL,
    from_host_id TEXT NOT NULL,
    from_host_username TEXT NOT NULL DEFAULT '',
    from_host_avatar_url TEXT NOT NULL DEFAULT '',
    to_user_id TEXT NOT NULL,
    to_username TEXT NOT NULL DEFAULT '',
    to_avatar_url TEXT NOT NULL DEFAULT '',
    to_stream_id TEXT NOT NULL DEFAULT '',
    duration_sec BIGINT NOT NULL DEFAULT 180,
    status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'accepted', 'declined', 'cancelled')),
    battle_id TEXT NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_live_battle_invites_to_user
    ON public.live_battle_invites (to_user_id, status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_live_battle_invites_from_host
    ON public.live_battle_invites (from_host_id, status, created_at DESC);

-- 6) Completed PK Battle History
CREATE TABLE IF NOT EXISTS public.battle_history (
    id TEXT PRIMARY KEY,
    stream_id TEXT NOT NULL,
    host1_id TEXT NOT NULL,
    host1_username TEXT NOT NULL DEFAULT '',
    host2_id TEXT NOT NULL,
    host2_username TEXT NOT NULL DEFAULT '',
    score1 BIGINT NOT NULL DEFAULT 0,
    score2 BIGINT NOT NULL DEFAULT 0,
    taps1 BIGINT NOT NULL DEFAULT 0,
    taps2 BIGINT NOT NULL DEFAULT 0,
    gifts_score1 BIGINT NOT NULL DEFAULT 0,
    gifts_score2 BIGINT NOT NULL DEFAULT 0,
    duration_sec BIGINT NOT NULL DEFAULT 180,
    winner_id TEXT NOT NULL DEFAULT '',
    started_at_ms BIGINT NOT NULL DEFAULT 0,
    ended_at_ms BIGINT NOT NULL DEFAULT 0,
    completed_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_battle_history_stream
    ON public.battle_history (stream_id, completed_at DESC);

-- ============================================================================
-- Atomic Update Triggers & Helper Functions
-- ============================================================================
CREATE OR REPLACE FUNCTION public.touch_updated_at()
RETURNS TRIGGER AS $$
BEGIN
    NEW.updated_at = NOW();
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_live_streams_touch ON public.live_streams;
CREATE TRIGGER trg_live_streams_touch
    BEFORE UPDATE ON public.live_streams
    FOR EACH ROW EXECUTE FUNCTION public.touch_updated_at();

DROP TRIGGER IF EXISTS trg_live_battles_touch ON public.live_battles;
CREATE TRIGGER trg_live_battles_touch
    BEFORE UPDATE ON public.live_battles
    FOR EACH ROW EXECUTE FUNCTION public.touch_updated_at();

-- ============================================================================
-- PostgREST Roles & Least-Privilege Row Level Security (RLS)
-- ============================================================================
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'anon') THEN
        CREATE ROLE anon NOLOGIN;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'authenticated') THEN
        CREATE ROLE authenticated NOLOGIN;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'service_role') THEN
        CREATE ROLE service_role NOLOGIN BYPASSRLS;
    END IF;
END $$;

GRANT USAGE ON SCHEMA public TO anon, authenticated, service_role;
GRANT SELECT ON ALL TABLES IN SCHEMA public TO anon, authenticated;
GRANT ALL PRIVILEGES ON ALL TABLES IN SCHEMA public TO service_role;
GRANT ALL PRIVILEGES ON ALL SEQUENCES IN SCHEMA public TO service_role;

ALTER TABLE public.live_streams ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.live_comments ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.live_gifts ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.live_battles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.live_battle_invites ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.battle_history ENABLE ROW LEVEL SECURITY;

-- Public read access for live discovery & room rendering; all writes enforced via authenticated live-bridge
DROP POLICY IF EXISTS live_streams_read_all ON public.live_streams;
CREATE POLICY live_streams_read_all ON public.live_streams FOR SELECT USING (true);

DROP POLICY IF EXISTS live_comments_read_all ON public.live_comments;
CREATE POLICY live_comments_read_all ON public.live_comments FOR SELECT USING (true);

DROP POLICY IF EXISTS live_gifts_read_all ON public.live_gifts;
CREATE POLICY live_gifts_read_all ON public.live_gifts FOR SELECT USING (true);

DROP POLICY IF EXISTS live_battles_read_all ON public.live_battles;
CREATE POLICY live_battles_read_all ON public.live_battles FOR SELECT USING (true);

DROP POLICY IF EXISTS live_battle_invites_read_all ON public.live_battle_invites;
CREATE POLICY live_battle_invites_read_all ON public.live_battle_invites FOR SELECT USING (true);

DROP POLICY IF EXISTS battle_history_read_all ON public.battle_history;
CREATE POLICY battle_history_read_all ON public.battle_history FOR SELECT USING (true);

-- ============================================================================
-- Enable Supabase Realtime CDC Publication
-- ============================================================================
ALTER TABLE public.live_streams REPLICA IDENTITY FULL;
ALTER TABLE public.live_comments REPLICA IDENTITY FULL;
ALTER TABLE public.live_gifts REPLICA IDENTITY FULL;
ALTER TABLE public.live_battles REPLICA IDENTITY FULL;
ALTER TABLE public.live_battle_invites REPLICA IDENTITY FULL;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_publication WHERE pubname = 'supabase_realtime') THEN
        CREATE PUBLICATION supabase_realtime;
    END IF;
END $$;

ALTER PUBLICATION supabase_realtime ADD TABLE
    public.live_streams,
    public.live_comments,
    public.live_gifts,
    public.live_battles,
    public.live_battle_invites;
