\set ON_ERROR_STOP on
-- Applied inside the install/upgrade transaction. Existing table grants and RLS stay authoritative.
CREATE OR REPLACE FUNCTION journal.teacher_label_visible(k integer) RETURNS boolean
LANGUAGE plpgsql STABLE SECURITY INVOKER SET search_path=pg_catalog,pg_temp AS $$
BEGIN
 IF has_table_privilege('public.uchitel','SELECT') THEN
   RETURN EXISTS (SELECT FROM public.uchitel u WHERE u.id=k);
 END IF;
 IF has_table_privilege('public.klass','SELECT') THEN
   IF EXISTS (SELECT FROM public.klass c WHERE c.id_klassnogo_rukovoditelya=k) THEN
     RETURN true;
   END IF;
 END IF;
 IF has_table_privilege('public.prepodavanie','SELECT') THEN
   RETURN EXISTS (SELECT FROM public.prepodavanie p WHERE p.id_uchitel=k);
 END IF;
 RETURN false;
END
$$;

-- Only the name projection needs owner access. Its predicate reads the caller's RLS-visible rows.
CREATE OR REPLACE VIEW journal.teacher_labels WITH (security_barrier=true) AS
 SELECT u.id, concat_ws(' ',u.familiya,u.imya,u.otchestvo) AS label
 FROM public.uchitel u WHERE journal.teacher_label_visible(u.id);

CREATE OR REPLACE FUNCTION journal.dictionary_caption(t text,k integer) RETURNS text
LANGUAGE sql STABLE SECURITY DEFINER SET search_path=pg_catalog,pg_temp AS $$
 SELECT CASE t
 WHEN 'gorod' THEN (SELECT nazvanie FROM public.gorod WHERE id=k)
 WHEN 'ulitsa' THEN (SELECT nazvanie FROM public.ulitsa WHERE id=k)
 WHEN 'klass' THEN (SELECT nomer_klassa FROM public.klass WHERE id=k)
 WHEN 'predmet' THEN (SELECT nazvanie FROM public.predmet WHERE id=k)
 END
$$;

CREATE OR REPLACE FUNCTION journal.caption(t text,k integer) RETURNS text
LANGUAGE sql STABLE SECURITY INVOKER SET search_path=pg_catalog,pg_temp AS $$
 SELECT CASE WHEN t='uchitel' THEN (SELECT label FROM journal.teacher_labels WHERE id=k)
             ELSE journal.dictionary_caption(t,k) END
$$;
REVOKE ALL ON journal.teacher_labels FROM PUBLIC;
REVOKE ALL ON FUNCTION journal.teacher_label_visible(integer),journal.dictionary_caption(text,integer),
 journal.caption(text,integer) FROM PUBLIC;
GRANT SELECT ON journal.teacher_labels TO lr5_admin,lr5_teacher,lr5_class_teacher,lr5_parent,lr5_student,lr5_readonly;
GRANT EXECUTE ON FUNCTION journal.teacher_label_visible(integer),journal.dictionary_caption(text,integer),
 journal.caption(text,integer) TO lr5_admin,lr5_teacher,lr5_class_teacher,lr5_parent,lr5_student,lr5_readonly;
