-- Только для отдельной демонстрационной базы. Выводит начальный пароль один раз.
BEGIN;
SET LOCAL password_encryption='scram-sha-256';
SELECT pg_advisory_xact_lock(721875);
-- Upgrade a previously installed demo before its GUI connects. Fresh installs already use invoker checks.
SELECT EXISTS (SELECT FROM pg_proc WHERE oid=to_regprocedure('journal.caption(text,integer)') AND prosecdef)
 AS upgrade_captions \gset
\if :upgrade_captions
\ir captions.sql
\endif
CREATE TEMP TABLE initial_logins ON COMMIT DROP AS
 SELECT a.login, replace(gen_random_uuid()::text,'-','') AS initial_password
 FROM journal.accounts a JOIN pg_authid r ON r.rolname=a.login
 WHERE r.rolpassword IS NULL AND r.rolcanlogin AND NOT r.rolsuper;
DO $$
DECLARE r record;
BEGIN
 FOR r IN SELECT * FROM initial_logins LOOP
  EXECUTE format('ALTER ROLE %I PASSWORD %L', r.login, r.initial_password);
 END LOOP;
END $$;
SELECT login,initial_password FROM initial_logins ORDER BY login;
\if :{?report}
\o /tmp/journal-first-start.txt
SELECT current_database() AS database, current_user AS connected_as,
       current_setting('server_version') AS postgresql;
SELECT i.login, repeat('*',8) AS initial_password, length(i.initial_password) AS length,
       CASE WHEN r.rolpassword LIKE 'SCRAM-SHA-256$%' THEN 'SCRAM-SHA-256' ELSE 'unknown' END AS stored_as
FROM initial_logins i JOIN pg_authid r ON r.rolname=i.login ORDER BY i.login;
\o
\endif
COMMIT;
