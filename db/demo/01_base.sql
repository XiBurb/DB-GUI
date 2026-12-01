-- ЛР №3. ИС «Журнал успеваемости» (вариант 36).
-- PostgreSQL 17. Структура соответствует логической/физической моделям ЛР №2.
-- Скрипт выполняется в уже созданной БД school_journal.
-- SQL-имена таблиц и столбцов записаны латиницей для удобства работы в psql.
-- ВНИМАНИЕ: запускать на пустой схеме public; повторный запуск без удаления
-- уже созданных объектов завершится ошибкой (сохранение данных защищено).

BEGIN;

-- Тип ENUM не встроен в PostgreSQL универсально: объявляем его значения.
-- Это принятые для лабораторной допущения, поскольку ЛР №2 указывает
-- только слово ENUM, без перечисления допустимых значений.
CREATE TYPE da_net_enum AS ENUM ('да', 'нет');
CREATE TYPE ocenka_enum AS ENUM ('2', '3', '4', '5');

-- 1. Город: id SERIAL, название VARCHAR(25)
CREATE TABLE gorod (
    id SERIAL PRIMARY KEY,
    nazvanie VARCHAR(25) NOT NULL,
    CONSTRAINT uq_gorod_nazvanie UNIQUE (nazvanie),
    CONSTRAINT chk_gorod_nazvanie CHECK (btrim(nazvanie) <> '')
);

-- 2. Улица: id SERIAL, название VARCHAR(25)
-- Название улицы намеренно НЕ UNIQUE: одно имя может встречаться в разных городах.
CREATE TABLE ulitsa (
    id SERIAL PRIMARY KEY,
    nazvanie VARCHAR(25) NOT NULL,
    CONSTRAINT chk_ulitsa_nazvanie CHECK (btrim(nazvanie) <> '')
);

-- 3. Учитель: id SERIAL, ФИО VARCHAR(50)
CREATE TABLE uchitel (
    id SERIAL PRIMARY KEY,
    familiya VARCHAR(50) NOT NULL,
    imya VARCHAR(50) NOT NULL,
    otchestvo VARCHAR(50),
    CONSTRAINT chk_uchitel_familiya CHECK (btrim(familiya) <> ''),
    CONSTRAINT chk_uchitel_imya CHECK (btrim(imya) <> '')
);

-- 4. Предмет: id SERIAL, название VARCHAR(50), экзамен ENUM
CREATE TABLE predmet (
    id SERIAL PRIMARY KEY,
    nazvanie VARCHAR(50) NOT NULL,
    ekzamen da_net_enum NOT NULL DEFAULT 'нет',
    CONSTRAINT uq_predmet_nazvanie UNIQUE (nazvanie),
    CONSTRAINT chk_predmet_nazvanie CHECK (btrim(nazvanie) <> '')
);

-- 5. Класс: номер класса VARCHAR(3), ссылка на классного руководителя
CREATE TABLE klass (
    id SERIAL PRIMARY KEY,
    nomer_klassa VARCHAR(3) NOT NULL,
    id_klassnogo_rukovoditelya INTEGER NOT NULL,
    CONSTRAINT uq_klass_nomer UNIQUE (nomer_klassa),
    CONSTRAINT uq_klass_rukovoditel UNIQUE (id_klassnogo_rukovoditelya),
    CONSTRAINT chk_klass_nomer CHECK (btrim(nomer_klassa) <> ''),
    CONSTRAINT fk_klass_rukovoditel FOREIGN KEY (id_klassnogo_rukovoditelya)
        REFERENCES uchitel(id)
);

-- 6. Школьник: идентичные ЛР №2 типы, включая DATE у года поступления
CREATE TABLE shkolnik (
    id SERIAL PRIMARY KEY,
    familiya VARCHAR(50) NOT NULL,
    imya VARCHAR(50) NOT NULL,
    otchestvo VARCHAR(50),
    data_rozhdeniya DATE NOT NULL,
    dom VARCHAR(20) NOT NULL,
    god_postupleniya DATE NOT NULL,
    povtornoe_obuchenie da_net_enum NOT NULL DEFAULT 'нет',
    id_klass INTEGER NOT NULL,
    id_gorod INTEGER NOT NULL,
    id_ulitsa INTEGER NOT NULL,
    CONSTRAINT chk_shkolnik_familiya CHECK (btrim(familiya) <> ''),
    CONSTRAINT chk_shkolnik_imya CHECK (btrim(imya) <> ''),
    CONSTRAINT chk_shkolnik_dom CHECK (btrim(dom) <> ''),
    CONSTRAINT chk_shkolnik_postuplenie CHECK (god_postupleniya >= data_rozhdeniya),
    CONSTRAINT fk_shkolnik_klass FOREIGN KEY (id_klass) REFERENCES klass(id),
    CONSTRAINT fk_shkolnik_gorod FOREIGN KEY (id_gorod) REFERENCES gorod(id),
    CONSTRAINT fk_shkolnik_ulitsa FOREIGN KEY (id_ulitsa) REFERENCES ulitsa(id)
);

-- 7. Родитель: дом VARCHAR(8) по физической модели ЛР №2
CREATE TABLE roditel (
    id SERIAL PRIMARY KEY,
    familiya VARCHAR(50) NOT NULL,
    imya VARCHAR(50) NOT NULL,
    otchestvo VARCHAR(50),
    dom VARCHAR(8) NOT NULL,
    id_gorod INTEGER NOT NULL,
    id_ulitsa INTEGER NOT NULL,
    CONSTRAINT chk_roditel_familiya CHECK (btrim(familiya) <> ''),
    CONSTRAINT chk_roditel_imya CHECK (btrim(imya) <> ''),
    CONSTRAINT chk_roditel_dom CHECK (btrim(dom) <> ''),
    CONSTRAINT fk_roditel_gorod FOREIGN KEY (id_gorod) REFERENCES gorod(id),
    CONSTRAINT fk_roditel_ulitsa FOREIGN KEY (id_ulitsa) REFERENCES ulitsa(id)
);

-- 8. Родственная связь: отношение M:M школьник/родитель.
-- Название (степень родства) VARCHAR(10) по ЛР №2.
CREATE TABLE rodstvennaya_svyaz (
    id SERIAL PRIMARY KEY,
    id_shkolnik INTEGER NOT NULL,
    id_roditel INTEGER NOT NULL,
    nazvanie VARCHAR(10) NOT NULL,
    CONSTRAINT uq_rodstvennaya_svyaz_para UNIQUE (id_shkolnik, id_roditel),
    CONSTRAINT chk_rodstvennaya_svyaz_nazvanie CHECK (btrim(nazvanie) <> ''),
    CONSTRAINT fk_rodstvennaya_svyaz_shkolnik FOREIGN KEY (id_shkolnik)
        REFERENCES shkolnik(id),
    CONSTRAINT fk_rodstvennaya_svyaz_roditel FOREIGN KEY (id_roditel)
        REFERENCES roditel(id)
);

-- 9. Преподавание: отношение M:M учитель/предмет.
CREATE TABLE prepodavanie (
    id SERIAL PRIMARY KEY,
    id_uchitel INTEGER NOT NULL,
    id_predmet INTEGER NOT NULL,
    CONSTRAINT uq_prepodavanie_para UNIQUE (id_uchitel, id_predmet),
    CONSTRAINT fk_prepodavanie_uchitel FOREIGN KEY (id_uchitel) REFERENCES uchitel(id),
    CONSTRAINT fk_prepodavanie_predmet FOREIGN KEY (id_predmet) REFERENCES predmet(id)
);

-- 10. Успеваемость: журнал уроков и отметок по ЛР №2.
-- Оценка допускает NULL: присутствие можно зафиксировать без оценки.
CREATE TABLE uspevaemost (
    id SERIAL PRIMARY KEY,
    ocenka ocenka_enum,
    data DATE NOT NULL,
    tema_uroka VARCHAR(50) NOT NULL,
    nomer_uroka INTEGER NOT NULL,
    prisutstvie da_net_enum NOT NULL,
    id_shkolnik INTEGER NOT NULL,
    id_predmet INTEGER NOT NULL,
    id_klass INTEGER NOT NULL,
    CONSTRAINT chk_uspevaemost_tema CHECK (btrim(tema_uroka) <> ''),
    CONSTRAINT chk_uspevaemost_nomer_uroka CHECK (nomer_uroka > 0),
    CONSTRAINT fk_uspevaemost_shkolnik FOREIGN KEY (id_shkolnik)
        REFERENCES shkolnik(id),
    CONSTRAINT fk_uspevaemost_predmet FOREIGN KEY (id_predmet)
        REFERENCES predmet(id),
    CONSTRAINT fk_uspevaemost_klass FOREIGN KEY (id_klass)
        REFERENCES klass(id)
);

-- Индексы для поиска ведомостей по ученикам, классам и предметам.
CREATE INDEX idx_uspevaemost_shkolnik_data ON uspevaemost (id_shkolnik, data);
CREATE INDEX idx_uspevaemost_klass_data ON uspevaemost (id_klass, data);
CREATE INDEX idx_uspevaemost_predmet_data ON uspevaemost (id_predmet, data);

COMMENT ON TABLE gorod IS 'Город';
COMMENT ON TABLE ulitsa IS 'Улица';
COMMENT ON TABLE uchitel IS 'Учитель';
COMMENT ON TABLE predmet IS 'Предмет';
COMMENT ON TABLE klass IS 'Класс';
COMMENT ON TABLE shkolnik IS 'Школьник';
COMMENT ON TABLE roditel IS 'Родитель';
COMMENT ON TABLE rodstvennaya_svyaz IS 'Родственная связь';
COMMENT ON TABLE prepodavanie IS 'Преподавание';
COMMENT ON TABLE uspevaemost IS 'Успеваемость';

COMMIT;
