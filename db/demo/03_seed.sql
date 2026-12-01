BEGIN;
DO $$
DECLARE n BIGINT;
BEGIN
 SELECT SUM(cnt) INTO n FROM (
  SELECT COUNT(*) cnt FROM gorod UNION ALL SELECT COUNT(*) FROM ulitsa
  UNION ALL SELECT COUNT(*) FROM uchitel UNION ALL SELECT COUNT(*) FROM predmet
  UNION ALL SELECT COUNT(*) FROM klass UNION ALL SELECT COUNT(*) FROM shkolnik
  UNION ALL SELECT COUNT(*) FROM roditel UNION ALL SELECT COUNT(*) FROM rodstvennaya_svyaz
  UNION ALL SELECT COUNT(*) FROM prepodavanie UNION ALL SELECT COUNT(*) FROM uspevaemost
  UNION ALL SELECT COUNT(*) FROM itogovye_ocenki UNION ALL SELECT COUNT(*) FROM istoriya_obucheniya
 ) x;
 IF n > 0 THEN
  RAISE EXCEPTION 'Таблицы не пусты (% записей). Скрипт 02_seed.sql рассчитан на чистую БД. Данные не затронуты.', n;
 END IF;
END;
$$;

INSERT INTO gorod(id,nazvanie) VALUES
 (1,'Новосибирск'),(2,'Бердск'),(3,'Искитим'),(4,'Обь'),(5,'Томск'),
 (6,'Омск'),(7,'Барнаул'),(8,'Кемерово'),(9,'Красноярск'),(10,'Бийск');

INSERT INTO ulitsa(id,nazvanie) VALUES
 (1,'Ленина'),(2,'Советская'),(3,'Мира'),(4,'Центральная'),(5,'Школьная'),
 (6,'Молодежная'),(7,'Пушкина'),(8,'Садовая'),(9,'Гагарина'),(10,'Лесная'),
 (11,'Победы'),(12,'Новая');

INSERT INTO uchitel(id,familiya,imya,otchestvo) VALUES
 (1,'Иванов','Алексей','Сергеевич'),(2,'Петрова','Мария','Игоревна'),
 (3,'Сидоров','Павел','Андреевич'),(4,'Кузнецова','Елена','Викторовна'),
 (5,'Смирнов','Олег','Петрович'),(6,'Федорова','Анна','Юрьевна'),
 (7,'Волков','Илья','Романович'),(8,'Орлова','Татьяна','Дмитриевна'),
 (9,'Морозов','Артем','Константинович'),(10,'Николаева','Ольга','Михайловна');

INSERT INTO predmet(id,nazvanie,ekzamen) VALUES
 (1,'Математика','да'),(2,'Русский язык','да'),(3,'Литература','нет'),
 (4,'История','нет'),(5,'Информатика','нет'),(6,'Физика','нет'),
 (7,'Химия','нет'),(8,'Биология','нет'),(9,'География','нет'),
 (10,'Английский язык','нет');

INSERT INTO klass(id,nomer_klassa,id_klassnogo_rukovoditelya) VALUES
 (1,'9А',1),(2,'11А',2),(3,'8А',3),(4,'8Б',4),(5,'7А',5),
 (6,'7Б',6),(7,'6А',7),(8,'6Б',8),(9,'5А',9),(10,'5Б',10);

INSERT INTO shkolnik (
 id,familiya,imya,otchestvo,data_rozhdeniya,dom,god_postupleniya,
 povtornoe_obuchenie,id_klass,id_gorod,id_ulitsa
)
SELECT i,
 (ARRAY['Иванов','Петров','Сидоров','Кузнецов','Смирнов','Волков','Орлов','Морозов',
 'Соколов','Ковалев','Павлов','Зайцев','Белов','Федоров','Никитин','Борисов',
 'Громов','Титов','Макаров','Романов','Жуков','Богданов','Егоров','Семенов',
 'Алексеев','Крылов','Лебедев','Козлов','Попов','Васильев','Тихонов','Осипов',
 'Медведев','Данилов','Фролов','Карпов','Комаров','Беляев','Андреев','Гусев',
 'Савельев','Миронов','Ершов','Быков','Киселев'])[i],
 (ARRAY['Александр','Илья','Дмитрий','Максим','Кирилл','Артем','Михаил','Егор','Роман','Павел'])[1+(i-1)%10],
 (ARRAY['Алексеевич','Игоревич','Сергеевич','Павлович','Дмитриевич'])[1+(i-1)%5],
 make_date(CASE WHEN i <= 27 THEN 2008 WHEN i <=29 THEN 2006 ELSE 2011 END, 3, 1+(i%25)),
 (1 + i%40)::TEXT,
 make_date(CASE WHEN i <=27 THEN 2018 WHEN i<=29 THEN 2016 ELSE 2020+(i%4) END, 9, 1),
 CASE WHEN i IN (1,2,3) THEN 'да'::da_net_enum ELSE 'нет'::da_net_enum END,
 CASE WHEN i<=27 THEN 1 WHEN i<=29 THEN 2 ELSE 3+((i-30)/2) END,
 1+(i-1)%10, 1+(i-1)%12
FROM generate_series(1,45) g(i);

INSERT INTO roditel(id,familiya,imya,otchestvo,dom,id_gorod,id_ulitsa)
SELECT i,s.familiya,
 CASE WHEN i%2=0 THEN 'Наталья' ELSE 'Сергей' END,
 CASE WHEN i%2=0 THEN 'Ивановна' ELSE 'Алексеевич' END,
 (1+i%40)::TEXT,s.id_gorod,s.id_ulitsa
FROM generate_series(1,24) g(i)
JOIN shkolnik s ON s.id = i;

INSERT INTO rodstvennaya_svyaz(id,id_shkolnik,id_roditel,nazvanie)
SELECT i,i,i,CASE WHEN i%2=0 THEN 'мать' ELSE 'отец' END
FROM generate_series(1,24) g(i);

INSERT INTO prepodavanie(id,id_uchitel,id_predmet)
SELECT i,i,i FROM generate_series(1,10) g(i);

INSERT INTO uspevaemost (
 ocenka,data,tema_uroka,nomer_uroka,prisutstvie,id_shkolnik,id_predmet,id_klass
)
SELECT CASE WHEN s.id%7=0 AND p.id=2 THEN NULL
            ELSE (2+(s.id+p.id)%4)::TEXT::ocenka_enum END,
 DATE '2023-10-01' + ((s.id-1)%20),
 CASE WHEN p.id=1 THEN 'Решение задач' ELSE 'Правописание' END,
 1+p.id, CASE WHEN s.id%7=0 AND p.id=2 THEN 'нет'::da_net_enum ELSE 'да'::da_net_enum END,
 s.id,p.id,s.id_klass
FROM shkolnik s CROSS JOIN predmet p WHERE p.id IN (1,2);

INSERT INTO istoriya_obucheniya(id_shkolnik,id_klass,uchebny_god)
SELECT id,id_klass,2023 FROM shkolnik;
INSERT INTO istoriya_obucheniya(id_shkolnik,id_klass,uchebny_god)
SELECT id,id_klass,2024 FROM shkolnik WHERE id IN (1,2,3);

WITH bases AS (
 SELECT s.id AS id_shkolnik, s.id_klass, p.id AS id_predmet, 2023::SMALLINT AS uchebny_god,
 (CASE WHEN s.id IN (1,2) THEN 5
       WHEN s.id IN (3,4) THEN CASE WHEN p.id IN (1,4) THEN 4 ELSE 5 END
       WHEN s.id=5 THEN CASE WHEN p.id%2=0 THEN 4 ELSE 5 END
       WHEN s.id=6 THEN 2
       WHEN p.id=4 THEN CASE WHEN s.id%2=0 THEN 2 ELSE 3 END
       WHEN p.id IN (1,3,8) THEN 3+(s.id%2)
       ELSE 4+(s.id%2) END)::SMALLINT AS godovaya,
 (CASE WHEN s.id<=29 AND p.id IN (1,2) THEN
       CASE WHEN s.id IN (1,2) THEN 5 WHEN s.id IN (3,4) THEN 4
            WHEN s.id=6 THEN 2 ELSE 3+(s.id%3) END
       ELSE NULL END)::SMALLINT AS ekzamen
 FROM shkolnik s CROSS JOIN predmet p
)
INSERT INTO itogovye_ocenki(id_shkolnik,id_predmet,id_klass,uchebny_god,godovaya,ekzamen,itogovaya)
SELECT id_shkolnik,id_predmet,id_klass,uchebny_god,godovaya,ekzamen,
 CASE WHEN ekzamen IS NULL THEN godovaya ELSE CEIL((godovaya+ekzamen)/2.0)::SMALLINT END
FROM bases;


INSERT INTO itogovye_ocenki(id_shkolnik,id_predmet,id_klass,uchebny_god,godovaya,ekzamen,itogovaya)
SELECT s.id,p.id,s.id_klass,2024,4,NULL,4
FROM shkolnik s CROSS JOIN predmet p WHERE s.id IN (1,2,3);

SELECT setval(pg_get_serial_sequence('gorod','id'), (SELECT MAX(id) FROM gorod));
SELECT setval(pg_get_serial_sequence('ulitsa','id'), (SELECT MAX(id) FROM ulitsa));
SELECT setval(pg_get_serial_sequence('uchitel','id'), (SELECT MAX(id) FROM uchitel));
SELECT setval(pg_get_serial_sequence('predmet','id'), (SELECT MAX(id) FROM predmet));
SELECT setval(pg_get_serial_sequence('klass','id'), (SELECT MAX(id) FROM klass));
SELECT setval(pg_get_serial_sequence('shkolnik','id'), (SELECT MAX(id) FROM shkolnik));
SELECT setval(pg_get_serial_sequence('roditel','id'), (SELECT MAX(id) FROM roditel));
SELECT setval(pg_get_serial_sequence('rodstvennaya_svyaz','id'), (SELECT MAX(id) FROM rodstvennaya_svyaz));
SELECT setval(pg_get_serial_sequence('prepodavanie','id'), (SELECT MAX(id) FROM prepodavanie));
COMMIT;
