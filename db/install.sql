\set ON_ERROR_STOP on
BEGIN;
CREATE SCHEMA journal;
REVOKE ALL ON SCHEMA journal FROM PUBLIC;
CREATE TABLE journal.accounts (
 login name PRIMARY KEY, display_name text NOT NULL, enabled boolean NOT NULL DEFAULT true,
 preferences jsonb NOT NULL DEFAULT '{}'
);
-- PostgreSQL проверяет единственный пароль по SCRAM. Справочник связывает вход с профилем.
INSERT INTO journal.accounts(login,display_name) SELECT rolname,n FROM
 (VALUES ('lr5_admin_user','Администратор'),('lr5_teacher_user','Учитель'),
 ('lr5_class_teacher_user','Классный руководитель'),('lr5_parent_user','Родитель'),
 ('lr5_student_user','Ученик'),('lr5_reader_user','Наблюдатель')) a(k,n)
 JOIN pg_roles ON rolname=k AND rolcanlogin AND NOT rolsuper AND NOT rolbypassrls;
ALTER TABLE journal.accounts ENABLE ROW LEVEL SECURITY;
CREATE POLICY own_profile ON journal.accounts USING (login=session_user);
CREATE TABLE journal.menu (
 position integer UNIQUE NOT NULL, key text PRIMARY KEY, parent text REFERENCES journal.menu(key),
 title text NOT NULL, module text, entry text, relation text
);
\ir menu.sql
CREATE TABLE journal.audit (
 moment timestamptz NOT NULL DEFAULT clock_timestamp(), actor name NOT NULL DEFAULT session_user,
 action text NOT NULL, resource text NOT NULL, outcome text NOT NULL
);
CREATE FUNCTION journal.record_event(a text, r text, o text) RETURNS void
LANGUAGE sql SECURITY DEFINER SET search_path=pg_catalog AS $$
 INSERT INTO journal.audit(action,resource,outcome) VALUES(left(a,60),left(r,80),left(o,40))
$$;
REVOKE ALL ON FUNCTION journal.record_event(text,text,text) FROM PUBLIC;
\ir captions.sql
CREATE VIEW journal.uroki WITH (security_invoker=true) AS
 SELECT u.data AS den, s.id AS uchenik_id, concat_ws(' ',s.familiya,s.imya,s.otchestvo) AS uchenik,
 journal.caption('klass',u.id_klass) AS klass, journal.caption('predmet',u.id_predmet) AS predmet,
 u.tema_uroka AS tema, u.ocenka::text::integer AS ocenka, u.prisutstvie::text AS prisutstvie
 FROM public.uspevaemost u JOIN public.shkolnik s ON s.id=u.id_shkolnik;
CREATE VIEW journal.itogi WITH (security_invoker=true) AS
 SELECT i.uchebny_god AS god, s.id AS uchenik_id, concat_ws(' ',s.familiya,s.imya,s.otchestvo) AS uchenik,
 journal.caption('klass',i.id_klass) AS klass,journal.caption('predmet',i.id_predmet) AS predmet,
 i.godovaya, i.ekzamen, i.itogovaya FROM public.itogovye_ocenki i JOIN public.shkolnik s ON s.id=i.id_shkolnik;
CREATE VIEW journal.uspehi WITH (security_invoker=true) AS
 SELECT god, klass, uchenik_id, uchenik, round(avg(itogovaya),2) AS srednyaya,
 CASE WHEN min(itogovaya)=5 THEN 'Отличник' ELSE 'Хорошист' END AS kategoriya
 FROM journal.itogi GROUP BY god,klass,uchenik_id,uchenik HAVING min(itogovaya)>=4;
DO $$
DECLARE g text;
BEGIN
 FOREACH g IN ARRAY ARRAY['lr5_admin','lr5_teacher','lr5_class_teacher','lr5_parent','lr5_student','lr5_readonly'] LOOP
  EXECUTE format('GRANT USAGE ON SCHEMA journal TO %I',g);
  EXECUTE format('GRANT SELECT ON journal.accounts,journal.menu,journal.uroki,journal.itogi,journal.uspehi TO %I',g);
  EXECUTE format('GRANT UPDATE(preferences) ON journal.accounts TO %I',g);
  EXECUTE format('GRANT EXECUTE ON FUNCTION journal.record_event(text,text,text) TO %I',g);
 END LOOP;
END $$;
COMMIT;
