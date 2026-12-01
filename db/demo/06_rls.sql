CREATE SCHEMA IF NOT EXISTS lr5;
REVOKE ALL ON SCHEMA lr5 FROM PUBLIC;
GRANT USAGE ON SCHEMA lr5 TO
    lr5_teacher, lr5_class_teacher, lr5_parent, lr5_student;

CREATE TABLE IF NOT EXISTS lr5.account_map (
    login_name NAME PRIMARY KEY,
    id_uchitel INTEGER REFERENCES public.uchitel(id),
    id_roditel INTEGER REFERENCES public.roditel(id),
    id_shkolnik INTEGER REFERENCES public.shkolnik(id)
);
REVOKE ALL ON lr5.account_map FROM PUBLIC;

INSERT INTO lr5.account_map(login_name,id_uchitel,id_roditel,id_shkolnik) VALUES
 ('lr5_teacher_user',1,NULL,NULL),
 ('lr5_class_teacher_user',1,NULL,NULL),
 ('lr5_parent_user',NULL,1,NULL),
 ('lr5_student_user',NULL,NULL,1)
ON CONFLICT (login_name) DO UPDATE SET
 id_uchitel=EXCLUDED.id_uchitel,
 id_roditel=EXCLUDED.id_roditel,
 id_shkolnik=EXCLUDED.id_shkolnik;

CREATE OR REPLACE FUNCTION lr5.actor_name()
RETURNS NAME LANGUAGE sql STABLE AS $$
    SELECT CASE
        WHEN current_setting('role', true) IS NULL
          OR current_setting('role', true) = 'none'
        THEN session_user::NAME
        ELSE current_setting('role', true)::NAME
    END;
$$;

CREATE OR REPLACE FUNCTION lr5.teacher_subject(p_predmet INTEGER)
RETURNS BOOLEAN LANGUAGE sql STABLE SECURITY DEFINER
SET search_path = pg_catalog, public, lr5
AS $$
 SELECT EXISTS (
  SELECT 1 FROM lr5.account_map
  JOIN public.prepodavanie ON prepodavanie.id_uchitel = account_map.id_uchitel
  WHERE account_map.login_name = lr5.actor_name()
    AND prepodavanie.id_predmet = p_predmet
 );
$$;

CREATE OR REPLACE FUNCTION lr5.own_class(p_klass INTEGER)
RETURNS BOOLEAN LANGUAGE sql STABLE SECURITY DEFINER
SET search_path = pg_catalog, public, lr5
AS $$
 SELECT EXISTS (
  SELECT 1 FROM lr5.account_map
  JOIN public.klass ON klass.id_klassnogo_rukovoditelya = account_map.id_uchitel
  WHERE account_map.login_name = lr5.actor_name() AND klass.id = p_klass
 );
$$;

CREATE OR REPLACE FUNCTION lr5.student_in_own_class(p_shkolnik INTEGER)
RETURNS BOOLEAN LANGUAGE sql STABLE SECURITY DEFINER
SET search_path = pg_catalog, public, lr5
AS $$
 SELECT EXISTS (
  SELECT 1 FROM public.shkolnik
  JOIN public.klass ON klass.id = shkolnik.id_klass
  JOIN lr5.account_map ON account_map.id_uchitel = klass.id_klassnogo_rukovoditelya
  WHERE account_map.login_name = lr5.actor_name() AND shkolnik.id = p_shkolnik
 );
$$;

CREATE OR REPLACE FUNCTION lr5.parent_of_class(p_roditel INTEGER)
RETURNS BOOLEAN LANGUAGE sql STABLE SECURITY DEFINER
SET search_path = pg_catalog, public, lr5
AS $$
 SELECT EXISTS (
  SELECT 1 FROM public.rodstvennaya_svyaz
  JOIN public.shkolnik ON shkolnik.id = rodstvennaya_svyaz.id_shkolnik
  JOIN public.klass ON klass.id = shkolnik.id_klass
  JOIN lr5.account_map ON account_map.id_uchitel = klass.id_klassnogo_rukovoditelya
  WHERE account_map.login_name = lr5.actor_name()
    AND rodstvennaya_svyaz.id_roditel = p_roditel
 );
$$;

CREATE OR REPLACE FUNCTION lr5.parent_child(p_shkolnik INTEGER)
RETURNS BOOLEAN LANGUAGE sql STABLE SECURITY DEFINER
SET search_path = pg_catalog, public, lr5
AS $$
 SELECT EXISTS (
  SELECT 1 FROM lr5.account_map
  JOIN public.rodstvennaya_svyaz ON rodstvennaya_svyaz.id_roditel = account_map.id_roditel
  WHERE account_map.login_name = lr5.actor_name()
    AND rodstvennaya_svyaz.id_shkolnik = p_shkolnik
 );
$$;

CREATE OR REPLACE FUNCTION lr5.student_self(p_shkolnik INTEGER)
RETURNS BOOLEAN LANGUAGE sql STABLE SECURITY DEFINER
SET search_path = pg_catalog, public, lr5
AS $$
 SELECT EXISTS (
  SELECT 1 FROM lr5.account_map
  WHERE login_name = lr5.actor_name() AND id_shkolnik = p_shkolnik
 );
$$;

REVOKE ALL ON ALL FUNCTIONS IN SCHEMA lr5 FROM PUBLIC;
GRANT EXECUTE ON ALL FUNCTIONS IN SCHEMA lr5 TO
    lr5_teacher, lr5_class_teacher, lr5_parent, lr5_student;

-- Включаем RLS на персональных таблицах.
ALTER TABLE public.shkolnik ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.klass ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.roditel ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.rodstvennaya_svyaz ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.istoriya_obucheniya ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.uspevaemost ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.itogovye_ocenki ENABLE ROW LEVEL SECURITY;

DO $$
DECLARE t TEXT;
BEGIN
 FOREACH t IN ARRAY ARRAY[
  'shkolnik','klass','roditel','rodstvennaya_svyaz',
  'istoriya_obucheniya','uspevaemost','itogovye_ocenki'
 ] LOOP
   EXECUTE format('DROP POLICY IF EXISTS lr5_admin_all ON public.%I',t);
   EXECUTE format('CREATE POLICY lr5_admin_all ON public.%I FOR ALL TO lr5_admin USING (true) WITH CHECK (true)',t);
   EXECUTE format('DROP POLICY IF EXISTS lr5_reader_select ON public.%I',t);
   EXECUTE format('CREATE POLICY lr5_reader_select ON public.%I FOR SELECT TO lr5_readonly USING (true)',t);
 END LOOP;
END $$;

DO $$
DECLARE t TEXT;
DECLARE r RECORD;
BEGIN
 FOREACH t IN ARRAY ARRAY[
  'shkolnik','klass','roditel','rodstvennaya_svyaz',
  'istoriya_obucheniya','uspevaemost','itogovye_ocenki'
 ] LOOP
  FOR r IN SELECT policyname FROM pg_policies
    WHERE schemaname='public' AND tablename=t
      AND policyname LIKE 'lr5_%' AND policyname NOT IN ('lr5_admin_all','lr5_reader_select')
  LOOP
   EXECUTE format('DROP POLICY %I ON public.%I',r.policyname,t);
  END LOOP;
 END LOOP;
END $$;

CREATE POLICY lr5_shkolnik_teacher ON public.shkolnik FOR SELECT TO lr5_teacher USING (true);
CREATE POLICY lr5_shkolnik_class ON public.shkolnik FOR SELECT TO lr5_class_teacher
 USING (lr5.own_class(id_klass));
CREATE POLICY lr5_shkolnik_parent ON public.shkolnik FOR SELECT TO lr5_parent
 USING (lr5.parent_child(id));
CREATE POLICY lr5_shkolnik_student ON public.shkolnik FOR SELECT TO lr5_student
 USING (lr5.student_self(id));

CREATE POLICY lr5_klass_teacher ON public.klass FOR SELECT TO lr5_teacher USING (true);
CREATE POLICY lr5_klass_leader ON public.klass FOR SELECT TO lr5_class_teacher
 USING (lr5.own_class(id));

CREATE POLICY lr5_roditel_leader ON public.roditel FOR SELECT TO lr5_class_teacher
 USING (lr5.parent_of_class(id));
CREATE POLICY lr5_svyaz_leader ON public.rodstvennaya_svyaz FOR SELECT TO lr5_class_teacher
 USING (lr5.student_in_own_class(id_shkolnik));

CREATE POLICY lr5_istoriya_leader ON public.istoriya_obucheniya FOR SELECT TO lr5_class_teacher
 USING (lr5.own_class(id_klass));
CREATE POLICY lr5_istoriya_parent ON public.istoriya_obucheniya FOR SELECT TO lr5_parent
 USING (lr5.parent_child(id_shkolnik));
CREATE POLICY lr5_istoriya_student ON public.istoriya_obucheniya FOR SELECT TO lr5_student
 USING (lr5.student_self(id_shkolnik));

CREATE POLICY lr5_uspev_teacher_select ON public.uspevaemost FOR SELECT TO lr5_teacher
 USING (lr5.teacher_subject(id_predmet));
CREATE POLICY lr5_uspev_teacher_insert ON public.uspevaemost FOR INSERT TO lr5_teacher
 WITH CHECK (lr5.teacher_subject(id_predmet));
CREATE POLICY lr5_uspev_teacher_update ON public.uspevaemost FOR UPDATE TO lr5_teacher
 USING (lr5.teacher_subject(id_predmet)) WITH CHECK (lr5.teacher_subject(id_predmet));
CREATE POLICY lr5_uspev_leader ON public.uspevaemost FOR SELECT TO lr5_class_teacher
 USING (lr5.own_class(id_klass));
CREATE POLICY lr5_uspev_parent ON public.uspevaemost FOR SELECT TO lr5_parent
 USING (lr5.parent_child(id_shkolnik));
CREATE POLICY lr5_uspev_student ON public.uspevaemost FOR SELECT TO lr5_student
 USING (lr5.student_self(id_shkolnik));

CREATE POLICY lr5_itog_teacher_select ON public.itogovye_ocenki FOR SELECT TO lr5_teacher
 USING (lr5.teacher_subject(id_predmet));
CREATE POLICY lr5_itog_teacher_insert ON public.itogovye_ocenki FOR INSERT TO lr5_teacher
 WITH CHECK (lr5.teacher_subject(id_predmet));
CREATE POLICY lr5_itog_teacher_update ON public.itogovye_ocenki FOR UPDATE TO lr5_teacher
 USING (lr5.teacher_subject(id_predmet)) WITH CHECK (lr5.teacher_subject(id_predmet));
CREATE POLICY lr5_itog_leader ON public.itogovye_ocenki FOR SELECT TO lr5_class_teacher
 USING (lr5.own_class(id_klass));
CREATE POLICY lr5_itog_parent ON public.itogovye_ocenki FOR SELECT TO lr5_parent
 USING (lr5.parent_child(id_shkolnik));
CREATE POLICY lr5_itog_student ON public.itogovye_ocenki FOR SELECT TO lr5_student
 USING (lr5.student_self(id_shkolnik));

SELECT tablename, policyname, cmd, roles FROM pg_policies
WHERE schemaname='public' AND policyname LIKE 'lr5_%'
ORDER BY tablename, policyname;
