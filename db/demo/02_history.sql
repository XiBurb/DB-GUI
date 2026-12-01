BEGIN;

CREATE TABLE IF NOT EXISTS istoriya_obucheniya (
    id SERIAL PRIMARY KEY,
    id_shkolnik INTEGER NOT NULL REFERENCES shkolnik(id),
    id_klass INTEGER NOT NULL REFERENCES klass(id),
    uchebny_god SMALLINT NOT NULL CHECK (uchebny_god BETWEEN 2000 AND 2100),
    CONSTRAINT uq_istoriya_shkolnik_god UNIQUE (id_shkolnik, uchebny_god)
);

CREATE TABLE IF NOT EXISTS itogovye_ocenki (
    id SERIAL PRIMARY KEY,
    id_shkolnik INTEGER NOT NULL REFERENCES shkolnik(id),
    id_predmet INTEGER NOT NULL REFERENCES predmet(id),
    id_klass INTEGER NOT NULL REFERENCES klass(id),
    uchebny_god SMALLINT NOT NULL CHECK (uchebny_god BETWEEN 2000 AND 2100),
    godovaya SMALLINT NOT NULL CHECK (godovaya BETWEEN 2 AND 5),
    ekzamen SMALLINT CHECK (ekzamen BETWEEN 2 AND 5),
    itogovaya SMALLINT NOT NULL CHECK (itogovaya BETWEEN 2 AND 5),
    CONSTRAINT uq_ocenki_shkolnik_predmet_god UNIQUE (id_shkolnik, id_predmet, uchebny_god)
);

CREATE INDEX IF NOT EXISTS idx_itog_ocenki_klass_god ON itogovye_ocenki(id_klass, uchebny_god);
CREATE INDEX IF NOT EXISTS idx_istoriya_shkolnik_klass ON istoriya_obucheniya(id_shkolnik, id_klass);
COMMENT ON TABLE itogovye_ocenki IS 'Дополнение ЛР4: годовая, экзаменационная и итоговая оценки';
COMMENT ON TABLE istoriya_obucheniya IS 'Дополнение ЛР4: классы школьника в разные учебные годы';
COMMIT;
