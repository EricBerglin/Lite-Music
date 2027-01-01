-- Restricted SECURITY DEFINER RPC layer for CloudBase Micro PostgreSQL (mikumiku-test).
-- Zero direct table permissions are granted to anon or authenticated.
-- Caller identity is taken strictly from CloudBase-verified JWT claims (auth.role(), auth.uid()).
-- No user_id or subject parameter is accepted from callers.
BEGIN;

CREATE SEQUENCE IF NOT EXISTS public.mikumiku_users_mid_seq
  START WITH 100001
  INCREMENT BY 1
  NO MAXVALUE;

ALTER TABLE public.mikumiku_users
  ADD COLUMN IF NOT EXISTS mid bigint;

CREATE UNIQUE INDEX IF NOT EXISTS mikumiku_users_mid_uidx
  ON public.mikumiku_users (mid)
  WHERE mid IS NOT NULL;

-- Assign founder vanity MID 999999 to 17779263595@163.com if present
UPDATE public.mikumiku_users
   SET mid = 999999
 WHERE id = '0601eeeb-12ce-40cc-b93c-14a4f2715e8a'
   AND mid IS NULL;

CREATE OR REPLACE FUNCTION public.miku_next_mid()
RETURNS bigint
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, public
AS $$
DECLARE
  v_candidate bigint;
BEGIN
  LOOP
    v_candidate := nextval('public.mikumiku_users_mid_seq');
    -- Skip reserved vanity MID 999999 or any already-assigned MID
    IF v_candidate <> 999999
       AND NOT EXISTS (SELECT 1 FROM public.mikumiku_users WHERE mid = v_candidate) THEN
      RETURN v_candidate;
    END IF;
  END LOOP;
END;
$$;

-- Backfill existing users who do not yet have a MID (starting from 100001)
DO $$
DECLARE
  r record;
BEGIN
  FOR r IN
    SELECT id FROM public.mikumiku_users WHERE mid IS NULL ORDER BY created_at ASC, id ASC
  LOOP
    UPDATE public.mikumiku_users
       SET mid = public.miku_next_mid()
     WHERE id = r.id;
  END LOOP;
END;
$$;

ALTER TABLE public.mikumiku_playlist_tracks
  ADD COLUMN IF NOT EXISTS meta jsonb;

CREATE OR REPLACE FUNCTION public.miku_resolve_uid()
RETURNS uuid
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, public
AS $$
DECLARE
  v_role text := auth.role();
  v_sub  text := nullif(trim(auth.uid()), '');
  v_jwt  jsonb := auth.jwt();
  v_uid  uuid;
BEGIN
  IF v_role IS DISTINCT FROM 'authenticated' OR v_sub IS NULL THEN
    RAISE EXCEPTION 'invalid_session' USING ERRCODE = '42501';
  END IF;

  IF coalesce((v_jwt ->> 'is_anonymous')::boolean, false) THEN
    RAISE EXCEPTION 'email_required' USING ERRCODE = '42501';
  END IF;

  PERFORM set_config('statement_timeout', '5s', true);
  PERFORM pg_advisory_xact_lock(hashtextextended('mikumiku-test-d8gry3ixr966c42c1:' || v_sub, 0));

  SELECT user_id
    INTO v_uid
    FROM public.mikumiku_auth_identities
   WHERE provider = 'cloudbase'
     AND provider_scope = 'mikumiku-test-d8gry3ixr966c42c1'
     AND provider_user_id = v_sub;

  IF v_uid IS NULL THEN
    INSERT INTO public.mikumiku_users (id, mid, nickname)
    VALUES (gen_random_uuid(), public.miku_next_mid(), 'Miku 用户')
    RETURNING id INTO v_uid;

    INSERT INTO public.mikumiku_auth_identities (provider, provider_scope, provider_user_id, user_id)
    VALUES ('cloudbase', 'mikumiku-test-d8gry3ixr966c42c1', v_sub, v_uid);
  END IF;

  RETURN v_uid;
END;
$$;

CREATE OR REPLACE FUNCTION public.miku_get_me()
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, public
AS $$
DECLARE
  v_uid    uuid;
  v_id     uuid;
  v_mid    bigint;
  v_nick   text;
  v_avatar text;
BEGIN
  v_uid := public.miku_resolve_uid();

  SELECT id, mid, nickname, coalesce(avatar_path, '')
    INTO v_id, v_mid, v_nick, v_avatar
    FROM public.mikumiku_users
   WHERE id = v_uid;

  IF v_id IS NULL THEN
    RAISE EXCEPTION 'missing_profile' USING ERRCODE = '42501';
  END IF;

  IF v_mid IS NULL THEN
    v_mid := public.miku_next_mid();
    UPDATE public.mikumiku_users SET mid = v_mid WHERE id = v_uid;
  END IF;

  RETURN jsonb_build_object(
    'id', v_id,
    'mid', v_mid,
    'nickname', coalesce(v_nick, 'Miku 用户'),
    'avatar_path', v_avatar
  );
END;
$$;

CREATE OR REPLACE FUNCTION public.miku_update_profile(
  p_nickname text,
  p_avatar_path text
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, public
AS $$
DECLARE
  v_uid    uuid;
  v_nick   text;
  v_avatar text;
  v_mid    bigint;
BEGIN
  v_nick := btrim(coalesce(p_nickname, ''));
  IF char_length(v_nick) < 1 OR char_length(v_nick) > 24 OR v_nick ~ E'[\\x00-\\x1F\\x7F]' THEN
    RAISE EXCEPTION 'invalid_profile' USING ERRCODE = '22023';
  END IF;

  v_avatar := coalesce(p_avatar_path, '');
  IF v_avatar <> ''
     AND v_avatar !~ '^preset:(sakura|miku|star|note|cloud|cat)$'
     AND NOT (
       char_length(v_avatar) <= 48064
       AND v_avatar ~ '^data:image/(jpeg|png|webp);base64,[A-Za-z0-9+/=]+$'
     ) THEN
    RAISE EXCEPTION 'invalid_profile' USING ERRCODE = '22023';
  END IF;

  v_uid := public.miku_resolve_uid();

  UPDATE public.mikumiku_users
     SET nickname = v_nick,
         avatar_path = nullif(v_avatar, '')
   WHERE id = v_uid
  RETURNING mid INTO v_mid;

  IF v_mid IS NULL THEN
    v_mid := public.miku_next_mid();
    UPDATE public.mikumiku_users SET mid = v_mid WHERE id = v_uid;
  END IF;

  RETURN jsonb_build_object(
    'id', v_uid,
    'mid', v_mid,
    'nickname', v_nick,
    'avatar_path', v_avatar
  );
END;
$$;

CREATE OR REPLACE FUNCTION public.miku_list_favorites()
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, public
AS $$
DECLARE
  v_uid   uuid;
  v_cnt   integer;
  v_items jsonb;
BEGIN
  v_uid := public.miku_resolve_uid();

  WITH rows_limited AS (
    SELECT media_type, source, item_id, created_at
      FROM public.mikumiku_favorites
     WHERE user_id = v_uid
     ORDER BY created_at DESC, media_type, source, item_id
     LIMIT 501
  )
  SELECT count(*),
         coalesce(
           jsonb_agg(
             jsonb_build_object('media_type', media_type, 'source', source, 'item_id', item_id)
             ORDER BY created_at DESC, media_type, source, item_id
           ),
           '[]'::jsonb
         )
    INTO v_cnt, v_items
    FROM rows_limited;

  IF v_cnt > 500 THEN
    RAISE EXCEPTION 'pagination_required' USING ERRCODE = 'P0001';
  END IF;

  RETURN jsonb_build_object('items', v_items);
END;
$$;

CREATE OR REPLACE FUNCTION public.miku_put_favorite(
  p_media_type text,
  p_source text,
  p_item_id text
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, public
AS $$
DECLARE
  v_uid uuid;
  v_cnt integer;
BEGIN
  IF p_media_type IS NULL OR p_media_type NOT IN ('music', 'video')
     OR p_source IS NULL OR p_source !~ '^[a-z0-9_-]{1,32}$'
     OR p_item_id IS NULL OR p_item_id !~ '^[A-Za-z0-9_.:-]{1,128}$' THEN
    RAISE EXCEPTION 'invalid_favorite' USING ERRCODE = '22023';
  END IF;

  v_uid := public.miku_resolve_uid();

  INSERT INTO public.mikumiku_favorites (user_id, media_type, source, item_id)
  VALUES (v_uid, p_media_type, p_source, p_item_id)
  ON CONFLICT DO NOTHING;

  SELECT count(*)
    INTO v_cnt
    FROM public.mikumiku_favorites
   WHERE user_id = v_uid;

  IF v_cnt > 500 THEN
    RAISE EXCEPTION 'test_limit' USING ERRCODE = 'P0001';
  END IF;

  RETURN jsonb_build_object('ok', true);
END;
$$;

CREATE OR REPLACE FUNCTION public.miku_delete_favorite(
  p_media_type text,
  p_source text,
  p_item_id text
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, public
AS $$
DECLARE
  v_uid uuid;
BEGIN
  IF p_media_type IS NULL OR p_media_type NOT IN ('music', 'video')
     OR p_source IS NULL OR p_source !~ '^[a-z0-9_-]{1,32}$'
     OR p_item_id IS NULL OR p_item_id !~ '^[A-Za-z0-9_.:-]{1,128}$' THEN
    RAISE EXCEPTION 'invalid_favorite' USING ERRCODE = '22023';
  END IF;

  v_uid := public.miku_resolve_uid();

  DELETE FROM public.mikumiku_favorites
   WHERE user_id = v_uid
     AND media_type = p_media_type
     AND source = p_source
     AND item_id = p_item_id;

  RETURN jsonb_build_object('ok', true);
END;
$$;

CREATE OR REPLACE FUNCTION public.miku_get_heartbeat_playlist()
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, public
AS $$
DECLARE
  v_uid     uuid;
  v_pl_id   uuid;
  v_updated timestamptz;
  v_tracks  jsonb;
BEGIN
  v_uid := public.miku_resolve_uid();

  SELECT id, updated_at
    INTO v_pl_id, v_updated
    FROM public.mikumiku_playlists
   WHERE user_id = v_uid
     AND name = '心动歌单'
   ORDER BY updated_at DESC
   LIMIT 1;

  IF v_pl_id IS NULL THEN
    RETURN jsonb_build_object('name', '心动歌单', 'updated_at', '', 'tracks', '[]'::jsonb);
  END IF;

  SELECT coalesce(
           jsonb_agg(
             jsonb_build_object(
               'source', source,
               'track_id', track_id,
               'sort_order', sort_order,
               'title', coalesce(meta ->> 'title', ''),
               'artist', coalesce(meta ->> 'artist', ''),
               'cover_url', coalesce(meta ->> 'cover_url', ''),
               'duration_sec', coalesce((meta ->> 'duration_sec')::integer, 0)
             )
             ORDER BY sort_order ASC, added_at ASC
           ),
           '[]'::jsonb
         )
    INTO v_tracks
    FROM (
      SELECT source, track_id, sort_order, added_at, meta
        FROM public.mikumiku_playlist_tracks
       WHERE playlist_id = v_pl_id
       ORDER BY sort_order ASC, added_at ASC
       LIMIT 500
    ) t;

  RETURN jsonb_build_object(
    'name', '心动歌单',
    'updated_at', to_char(v_updated AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
    'tracks', v_tracks
  );
END;
$$;

CREATE OR REPLACE FUNCTION public.miku_put_heartbeat_playlist(
  p_tracks jsonb
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, public
AS $$
DECLARE
  v_uid     uuid;
  v_pl_id   uuid;
  v_updated timestamptz;
  v_elem    jsonb;
  v_ord     integer;
  v_source  text;
  v_tid     text;
  v_title   text;
  v_artist  text;
  v_cover   text;
  v_dur     integer;
  v_cnt     integer := 0;
BEGIN
  IF p_tracks IS NULL OR jsonb_typeof(p_tracks) <> 'array' OR jsonb_array_length(p_tracks) > 500 THEN
    RAISE EXCEPTION 'invalid_playlist' USING ERRCODE = '22023';
  END IF;

  v_uid := public.miku_resolve_uid();

  SELECT id
    INTO v_pl_id
    FROM public.mikumiku_playlists
   WHERE user_id = v_uid
     AND name = '心动歌单'
   ORDER BY updated_at DESC
   LIMIT 1;

  IF v_pl_id IS NULL THEN
    INSERT INTO public.mikumiku_playlists (user_id, name, updated_at)
    VALUES (v_uid, '心动歌单', now())
    RETURNING id, updated_at INTO v_pl_id, v_updated;
  ELSE
    UPDATE public.mikumiku_playlists
       SET updated_at = now()
     WHERE id = v_pl_id
    RETURNING updated_at INTO v_updated;
  END IF;

  DELETE FROM public.mikumiku_playlist_tracks
   WHERE playlist_id = v_pl_id;

  FOR v_elem, v_ord IN
    SELECT elem, ord::integer
      FROM jsonb_array_elements(p_tracks) WITH ORDINALITY AS arr(elem, ord)
  LOOP
    IF jsonb_typeof(v_elem) <> 'object' THEN
      RAISE EXCEPTION 'invalid_playlist' USING ERRCODE = '22023';
    END IF;
    v_source := v_elem ->> 'source';
    v_tid    := v_elem ->> 'track_id';
    IF v_source IS NULL OR v_source !~ '^[a-z0-9_-]{1,32}$'
       OR v_tid IS NULL OR v_tid !~ '^[A-Za-z0-9_.:-]{1,128}$' THEN
      RAISE EXCEPTION 'invalid_playlist' USING ERRCODE = '22023';
    END IF;
    v_title  := left(coalesce(v_elem ->> 'title', ''), 200);
    v_artist := left(coalesce(v_elem ->> 'artist', ''), 100);
    v_cover  := left(coalesce(v_elem ->> 'cover_url', ''), 500);
    v_dur    := greatest(0, least(86400, coalesce((v_elem ->> 'duration_sec')::integer, 0)));

    INSERT INTO public.mikumiku_playlist_tracks (playlist_id, source, track_id, sort_order, meta)
    VALUES (
      v_pl_id,
      v_source,
      v_tid,
      v_ord - 1,
      jsonb_build_object(
        'title', v_title,
        'artist', v_artist,
        'cover_url', v_cover,
        'duration_sec', v_dur
      )
    );
    v_cnt := v_cnt + 1;
  END LOOP;

  RETURN jsonb_build_object(
    'ok', true,
    'name', '心动歌单',
    'count', v_cnt,
    'updated_at', to_char(v_updated AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
  );
END;
$$;

CREATE OR REPLACE FUNCTION public.miku_get_recommendation_config()
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, public
AS $$
DECLARE
  v_uid     uuid;
  v_config  jsonb;
  v_updated timestamptz;
BEGIN
  v_uid := public.miku_resolve_uid();

  SELECT config, updated_at
    INTO v_config, v_updated
    FROM public.mikumiku_recommendation_configs
   WHERE user_id = v_uid;

  IF v_config IS NULL THEN
    RETURN jsonb_build_object('config', null, 'updated_at', '');
  END IF;

  RETURN jsonb_build_object(
    'config', v_config,
    'updated_at', to_char(v_updated AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
  );
END;
$$;

CREATE OR REPLACE FUNCTION public.miku_put_recommendation_config(
  p_config jsonb
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, public
AS $$
DECLARE
  v_uid     uuid;
  v_updated timestamptz;
BEGIN
  IF p_config IS NULL
     OR jsonb_typeof(p_config) <> 'object'
     OR octet_length(p_config::text) > 131072 THEN
    RAISE EXCEPTION 'invalid_recommendation_config' USING ERRCODE = '22023';
  END IF;

  v_uid := public.miku_resolve_uid();

  INSERT INTO public.mikumiku_recommendation_configs (user_id, config, updated_at)
  VALUES (v_uid, p_config, now())
  ON CONFLICT (user_id) DO UPDATE
    SET config = EXCLUDED.config,
        updated_at = now()
  RETURNING updated_at INTO v_updated;

  RETURN jsonb_build_object(
    'ok', true,
    'updated_at', to_char(v_updated AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
  );
END;
$$;

REVOKE ALL ON FUNCTION public.miku_next_mid() FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public.miku_resolve_uid() FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public.miku_get_me() FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.miku_update_profile(text, text) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.miku_list_favorites() FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.miku_put_favorite(text, text, text) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.miku_delete_favorite(text, text, text) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.miku_get_heartbeat_playlist() FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.miku_put_heartbeat_playlist(jsonb) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.miku_get_recommendation_config() FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.miku_put_recommendation_config(jsonb) FROM PUBLIC, anon;

GRANT EXECUTE ON FUNCTION public.miku_get_me() TO authenticated;
GRANT EXECUTE ON FUNCTION public.miku_update_profile(text, text) TO authenticated;
GRANT EXECUTE ON FUNCTION public.miku_list_favorites() TO authenticated;
GRANT EXECUTE ON FUNCTION public.miku_put_favorite(text, text, text) TO authenticated;
GRANT EXECUTE ON FUNCTION public.miku_delete_favorite(text, text, text) TO authenticated;
GRANT EXECUTE ON FUNCTION public.miku_get_heartbeat_playlist() TO authenticated;
GRANT EXECUTE ON FUNCTION public.miku_put_heartbeat_playlist(jsonb) TO authenticated;
GRANT EXECUTE ON FUNCTION public.miku_get_recommendation_config() TO authenticated;
GRANT EXECUTE ON FUNCTION public.miku_put_recommendation_config(jsonb) TO authenticated;

NOTIFY pgrst, 'reload schema';

COMMIT;
