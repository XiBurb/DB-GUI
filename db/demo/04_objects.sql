CREATE OR REPLACE FUNCTION raschet_itogovoy_ocenki(p_godovaya SMALLINT, p_ekzamen SMALLINT DEFAULT NULL)
RETURNS SMALLINT
LANGUAGE plpgsql
AS $$
BEGIN
    IF p_godovaya IS NULL OR p_godovaya NOT BETWEEN 2 AND 5 THEN
        RAISE EXCEPTION 'Годовая оценка должна быть в диапазоне 2..5';
    END IF;
    IF p_ekzamen IS NOT NULL AND p_ekzamen NOT BETWEEN 2 AND 5 THEN
        RAISE EXCEPTION 'Экзаменационная оценка должна быть в диапазоне 2..5';
    END IF;
    IF p_ekzamen IS NULL THEN
        RETURN p_godovaya;
    END IF;
    RETURN CEIL((p_godovaya + p_ekzamen) / 2.0)::SMALLINT;
END;
$$;

CREATE OR REPLACE PROCEDURE ustanovit_godovye_ocenki(
    p_shkolnik INTEGER,
    p_predmet INTEGER,
    p_klass INTEGER,
    p_uchebny_god SMALLINT,
    p_godovaya SMALLINT,
    p_ekzamen SMALLINT DEFAULT NULL
)
LANGUAGE plpgsql
AS $$
DECLARE
    v_ekzamen da_net_enum;
BEGIN
    SELECT ekzamen INTO v_ekzamen FROM predmet WHERE id = p_predmet;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Предмет % не найден', p_predmet;
    END IF;
    IF p_ekzamen IS NOT NULL AND v_ekzamen = 'нет' THEN
        RAISE EXCEPTION 'Для предмета % экзамен не предусмотрен', p_predmet;
    END IF;
    INSERT INTO itogovye_ocenki (
        id_shkolnik, id_predmet, id_klass, uchebny_god, godovaya, ekzamen, itogovaya
    ) VALUES (
        p_shkolnik, p_predmet, p_klass, p_uchebny_god, p_godovaya, p_ekzamen,
        raschet_itogovoy_ocenki(p_godovaya, p_ekzamen)
    )
    ON CONFLICT (id_shkolnik, id_predmet, uchebny_god)
    DO UPDATE SET
        id_klass = EXCLUDED.id_klass,
        godovaya = EXCLUDED.godovaya,
        ekzamen = EXCLUDED.ekzamen,
        itogovaya = EXCLUDED.itogovaya;
END;
$$;

CREATE OR REPLACE VIEW v_itogovye_ocenki
(id, fio_shkolnika, predmet, klass, uchebny_god, godovaya, ekzamen, itogovaya) AS
SELECT itogovye_ocenki.id, CONCAT_WS(' ', shkolnik.familiya, shkolnik.imya, shkolnik.otchestvo),
       predmet.nazvanie, klass.nomer_klassa, itogovye_ocenki.uchebny_god,
       itogovye_ocenki.godovaya, itogovye_ocenki.ekzamen, itogovye_ocenki.itogovaya
FROM itogovye_ocenki
JOIN shkolnik ON shkolnik.id = itogovye_ocenki.id_shkolnik
JOIN predmet ON predmet.id = itogovye_ocenki.id_predmet
JOIN klass ON klass.id = itogovye_ocenki.id_klass;

DROP MATERIALIZED VIEW IF EXISTS mv_srednie_itogovye;
CREATE MATERIALIZED VIEW mv_srednie_itogovye
(klass, predmet, uchebny_god, kolichestvo, srednyaya_itogovaya) AS
SELECT klass.nomer_klassa, predmet.nazvanie, itogovye_ocenki.uchebny_god,
       COUNT(*), ROUND(AVG(itogovye_ocenki.itogovaya::NUMERIC), 2)
FROM itogovye_ocenki
JOIN klass ON klass.id = itogovye_ocenki.id_klass
JOIN predmet ON predmet.id = itogovye_ocenki.id_predmet
GROUP BY klass.nomer_klassa, predmet.nazvanie, itogovye_ocenki.uchebny_god;

CREATE OR REPLACE FUNCTION proverit_diapazon_ocenok()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    IF NEW.godovaya IS NULL OR NEW.godovaya NOT BETWEEN 2 AND 5
       OR (NEW.ekzamen IS NOT NULL AND NEW.ekzamen NOT BETWEEN 2 AND 5)
       OR NEW.itogovaya IS NULL OR NEW.itogovaya NOT BETWEEN 2 AND 5 THEN
        RAISE EXCEPTION 'Триггер: все указанные оценки должны находиться в диапазоне 2..5';
    END IF;
    RETURN NEW;
END;
$$;
DROP TRIGGER IF EXISTS trg_diapazon_ocenok ON itogovye_ocenki;
CREATE TRIGGER trg_diapazon_ocenok
BEFORE INSERT OR UPDATE ON itogovye_ocenki
FOR EACH ROW EXECUTE FUNCTION proverit_diapazon_ocenok();
