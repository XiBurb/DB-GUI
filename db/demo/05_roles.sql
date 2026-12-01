DO $$
DECLARE role_name TEXT;
BEGIN
    FOREACH role_name IN ARRAY ARRAY[
        'lr5_admin','lr5_teacher','lr5_class_teacher',
        'lr5_parent','lr5_student','lr5_readonly'
    ] LOOP
        IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = role_name) THEN
            EXECUTE format('CREATE ROLE %I NOLOGIN', role_name);
        END IF;
    END LOOP;
    FOREACH role_name IN ARRAY ARRAY[
        'lr5_admin_user','lr5_teacher_user','lr5_class_teacher_user',
        'lr5_parent_user','lr5_student_user','lr5_reader_user'
    ] LOOP
        IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = role_name) THEN
            EXECUTE format('CREATE ROLE %I LOGIN INHERIT', role_name);
        END IF;
    END LOOP;

    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname='lr5_parent_student') THEN
        REVOKE lr5_parent_student FROM lr5_parent_user;
    END IF;
END
$$;

GRANT lr5_admin TO lr5_admin_user;
GRANT lr5_teacher TO lr5_teacher_user;
GRANT lr5_class_teacher TO lr5_class_teacher_user;
GRANT lr5_parent TO lr5_parent_user;
GRANT lr5_student TO lr5_student_user;
GRANT lr5_readonly TO lr5_reader_user;


REVOKE ALL PRIVILEGES ON ALL TABLES IN SCHEMA public FROM
    lr5_admin, lr5_teacher, lr5_class_teacher, lr5_parent, lr5_student, lr5_readonly;
REVOKE ALL PRIVILEGES ON ALL SEQUENCES IN SCHEMA public FROM
    lr5_admin, lr5_teacher, lr5_class_teacher, lr5_parent, lr5_student, lr5_readonly;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname='lr5_parent_student') THEN
        REVOKE ALL ON public.v_itogovye_ocenki FROM lr5_parent_student;
    END IF;
END $$;
REVOKE ALL ON public.v_itogovye_ocenki FROM lr5_class_teacher;

GRANT CONNECT ON DATABASE school_journal TO
    lr5_admin, lr5_teacher, lr5_class_teacher, lr5_parent, lr5_student, lr5_readonly;
GRANT USAGE ON SCHEMA public TO
    lr5_admin, lr5_teacher, lr5_class_teacher, lr5_parent, lr5_student, lr5_readonly;

GRANT SELECT, INSERT, UPDATE, DELETE ON
    public.gorod, public.ulitsa, public.uchitel, public.predmet,
    public.klass, public.shkolnik, public.roditel, public.rodstvennaya_svyaz,
    public.prepodavanie, public.uspevaemost,
    public.itogovye_ocenki, public.istoriya_obucheniya TO lr5_admin;
GRANT SELECT ON public.v_itogovye_ocenki, public.mv_srednie_itogovye TO lr5_admin;
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO lr5_admin;

GRANT SELECT ON public.shkolnik, public.klass, public.predmet TO lr5_teacher;
GRANT SELECT, INSERT, UPDATE ON public.uspevaemost, public.itogovye_ocenki TO lr5_teacher;
GRANT USAGE ON SEQUENCE public.uspevaemost_id_seq,
    public.itogovye_ocenki_id_seq TO lr5_teacher;

GRANT SELECT ON public.klass, public.shkolnik, public.roditel,
    public.rodstvennaya_svyaz, public.istoriya_obucheniya,
    public.uspevaemost, public.itogovye_ocenki, public.predmet TO lr5_class_teacher;

GRANT SELECT ON public.shkolnik, public.istoriya_obucheniya,
    public.uspevaemost, public.itogovye_ocenki TO lr5_parent, lr5_student;

GRANT SELECT ON ALL TABLES IN SCHEMA public TO lr5_readonly;

REVOKE EXECUTE ON FUNCTION public.raschet_itogovoy_ocenki(SMALLINT, SMALLINT) FROM PUBLIC;

SELECT rolname, rolcanlogin, rolsuper FROM pg_roles
WHERE rolname LIKE 'lr5_%' ORDER BY rolname;
