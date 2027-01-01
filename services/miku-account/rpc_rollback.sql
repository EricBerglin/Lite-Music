-- Safe rollback for rpc.sql: drops ONLY the RPC functions created for miku-account.
-- Does NOT modify or drop any existing tables, columns, data, or permissions.
BEGIN;
DROP FUNCTION IF EXISTS public.miku_put_recommendation_config(jsonb);
DROP FUNCTION IF EXISTS public.miku_get_recommendation_config();
DROP FUNCTION IF EXISTS public.miku_put_heartbeat_playlist(jsonb);
DROP FUNCTION IF EXISTS public.miku_get_heartbeat_playlist();
DROP FUNCTION IF EXISTS public.miku_delete_favorite(text, text, text);
DROP FUNCTION IF EXISTS public.miku_put_favorite(text, text, text);
DROP FUNCTION IF EXISTS public.miku_list_favorites();
DROP FUNCTION IF EXISTS public.miku_update_profile(text, text);
DROP FUNCTION IF EXISTS public.miku_get_me();
DROP FUNCTION IF EXISTS public.miku_resolve_uid();
DROP FUNCTION IF EXISTS public.miku_next_mid();
NOTIFY pgrst, 'reload schema';
COMMIT;
