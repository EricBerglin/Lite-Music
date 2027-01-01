-- Only after disabling this service, for the dedicated role created for role.sql.
BEGIN;
DROP POLICY miku_collection ON public.mikumiku_favorites;
DROP POLICY miku_profile ON public.mikumiku_users;
DROP POLICY miku_identity ON public.mikumiku_auth_identities;
REVOKE SELECT, INSERT, DELETE ON public.mikumiku_favorites FROM miku_api;
REVOKE SELECT, INSERT ON public.mikumiku_users, public.mikumiku_auth_identities FROM miku_api;
REVOKE USAGE ON SCHEMA public FROM miku_api;
COMMIT;
