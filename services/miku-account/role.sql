-- Review only. Provision miku_api separately as a restricted login without BYPASSRLS.
BEGIN;
GRANT USAGE ON SCHEMA public TO miku_api;
GRANT SELECT, INSERT ON public.mikumiku_auth_identities, public.mikumiku_users TO miku_api;
GRANT SELECT, INSERT, DELETE ON public.mikumiku_favorites TO miku_api;
CREATE POLICY miku_identity ON public.mikumiku_auth_identities TO miku_api
 USING (provider='cloudbase' AND provider_scope='mikumiku-test-d8gry3ixr966c42c1'
 AND provider_user_id=current_setting('miku.subject',true))
 WITH CHECK (provider='cloudbase' AND provider_scope='mikumiku-test-d8gry3ixr966c42c1'
 AND provider_user_id=current_setting('miku.subject',true) AND user_id::text=current_setting('miku.uid',true));
CREATE POLICY miku_profile ON public.mikumiku_users TO miku_api
 USING (id::text=current_setting('miku.uid',true));
CREATE POLICY miku_collection ON public.mikumiku_favorites TO miku_api
 USING (user_id::text=current_setting('miku.uid',true));
COMMIT;
