package journal.tests;

import journal.*;
import static journal.Model.*;
import com.google.gson.*;
import com.google.gson.reflect.TypeToken;
import java.nio.file.*;
import java.util.*;

public final class DatabaseCheck {
    private final Db db;
    private final Map<String,String> accounts;
    private final LinkedHashMap<String,String> inserted=new LinkedHashMap<>();
    private final Map<String,Map<String,String>> values=new HashMap<>();
    DatabaseCheck(Db db,Map<String,String> accounts){this.db=db;this.accounts=accounts;}
    private static void check(boolean ok){if(!ok)throw new AssertionError("Проверка не пройдена");}
    private static void denied(Db.Work<?> action)throws Exception{try{action.run();}catch(Exception expected){return;}throw new AssertionError("Ожидался отказ");}
    private Session login(String role)throws Exception{String name="lr5_"+role+"_user";return db.login(name,accounts.get(name));}
    private RecordsDb repo(String name){return new RecordsDb(db,name);}
    private Map<String,String> row(String name,String id)throws Exception{
        return repo(name).list().rows().stream().filter(r->r.get("id").equals(id)).findFirst().orElseThrow();}
    static Map<String,String> fields(String... pairs){
        var map=new HashMap<String,String>();for(int i=0;i<pairs.length;i+=2)map.put(pairs[i],pairs[i+1]);return map;}
    private String add(String table,String... pairs)throws Exception{
        var v=fields(pairs);values.put(table,v);String id=repo(table).save("create",null,v);inserted.put(table,id);return id;}
    private void edit(String table,String... pairs)throws Exception{
        var v=values.get(table);v.putAll(fields(pairs));repo(table).save("update",row(table,inserted.get(table)),v);}
    private void crud()throws Exception{
        String suffix=UUID.randomUUID().toString().substring(0,6);
        try{
            String city=add("gorod","nazvanie","Тест "+suffix),street=add("ulitsa","nazvanie","Улица "+suffix);
            String teacher=add("uchitel","familiya","Тестов","imya","Пётр"),subject=add("predmet","nazvanie","Алгебра "+suffix,"ekzamen","да");
            String group=add("klass","nomer_klassa","9Я","id_klassnogo_rukovoditelya",teacher);
            String child=add("shkolnik","familiya","Проверкин","imya","Павел","id_klass",group,"data_rozhdeniya","2010-02-01","god_postupleniya","2017-09-01","povtornoe_obuchenie","нет","id_gorod",city,"id_ulitsa",street,"dom","7");
            String parent=add("roditel","familiya","Проверкина","imya","Елена","id_gorod",city,"id_ulitsa",street,"dom","7");
            add("rodstvennaya_svyaz","id_shkolnik",child,"id_roditel",parent,"nazvanie","мать");
            add("prepodavanie","id_uchitel",teacher,"id_predmet",subject);
            add("istoriya_obucheniya","id_shkolnik",child,"id_klass",group,"uchebny_god","2025");
            add("uspevaemost","data","2025-10-05","id_klass",group,"id_shkolnik",child,"id_predmet",subject,"tema_uroka","Дроби","nomer_uroka","2","prisutstvie","да");
            add("itogovye_ocenki","id_shkolnik",child,"id_predmet",subject,"id_klass",group,"uchebny_god","2025","godovaya","4","ekzamen","5");
            check(row("itogovye_ocenki",inserted.get("itogovye_ocenki")).get("itogovaya").equals("5"));
            var old=row("gorod",city);edit("gorod","nazvanie","Новый "+suffix);
            denied(()->repo("gorod").save("update",old,values.get("gorod")));
            denied(()->repo("gorod").save("create",null,Map.of("nazvanie"," ")));
            denied(()->repo("gorod").save("create",null,values.get("gorod")));
            denied(()->repo("gorod").save("delete",row("gorod",city),Map.of()));
            edit("ulitsa","nazvanie","Садовая "+suffix);edit("uchitel","imya","Иван");edit("predmet","nazvanie","Курс "+suffix);edit("klass","nomer_klassa","9Ю");
            edit("shkolnik","dom","8");edit("roditel","dom","8");edit("rodstvennaya_svyaz","nazvanie","опекун");edit("prepodavanie","id_predmet","2");
            edit("istoriya_obucheniya","uchebny_god","2026");edit("uspevaemost","ocenka","4");edit("itogovye_ocenki","godovaya","3","ekzamen",null);
            check(row("itogovye_ocenki",inserted.get("itogovye_ocenki")).get("itogovaya").equals("3"));
            check(row("uspevaemost",inserted.get("uspevaemost")).get("id_klass_label").equals("9Ю"));
            for(String key:inserted.keySet())repo(key).options("update");
        }finally{
            for(String name:inserted.reversed().keySet())repo(name).save("delete",row(name,inserted.get(name)),Map.of());
        }
    }
    private void teacherCaptions(String role,Map<String,String> teachers)throws Exception{
        var ids=new HashSet<String>();
        if(role.equals("admin") || role.equals("reader")){
            ids.addAll(teachers.keySet());
        } else if(role.equals("teacher") || role.equals("class_teacher")){
            for(var row:db.query("SELECT id_klassnogo_rukovoditelya AS id FROM public.klass").rows()){
                if(row.get("id")!=null)ids.add(row.get("id"));
            }
            check(!ids.isEmpty());
        }
        var labels=db.query("SELECT id,label,journal.caption('uchitel',id) AS caption FROM journal.teacher_labels").rows();
        var actual=new HashSet<String>();
        for(var row:labels){
            actual.add(row.get("id"));
            check(Objects.equals(teachers.get(row.get("id")),row.get("label")));
            check(Objects.equals(row.get("label"),row.get("caption")));
        }
        check(actual.equals(ids));
        for(var teacher:teachers.entrySet()){
            String caption=db.query("SELECT journal.caption('uchitel',?::integer) AS name",teacher.getKey()).rows().getFirst().get("name");
            check(Objects.equals(caption,ids.contains(teacher.getKey())?teacher.getValue():null));
        }
    }
    void run()throws Exception{
        denied(()->db.login("lr5_teacher_user","некорректный"));
        var loaded=new NativeModules();
        login("admin");
        var teachers=new HashMap<String,String>();
        for(var row:db.query("SELECT id,concat_ws(' ',familiya,imya,otchestvo) AS label FROM public.uchitel").rows()){
            teachers.put(row.get("id"),row.get("label"));
        }
        check(!teachers.isEmpty());
        db.logout();
        for(String r:List.of("admin","teacher","class_teacher","parent","student","reader")){
            var s=login(r);
            teacherCaptions(r,teachers);
            for(Menu m:s.menu())if(m.module()!=null){check(loaded.get(m)!=null);if(m.relation()!=null)repo(m.key()).list();}
            db.logout();
        }
        System.out.println("PASS: six logins, visible teacher names for six roles, database menu, real feature libraries, reading allowed tables");
        login("admin");crud();System.out.println("PASS: CRUD on all 12 tables, foreign keys, duplicate, conflict, nullable mark and exam");
        login("teacher");var table=repo("uspevaemost");var rows=table.list().rows();check(rows.stream().allMatch(r->r.get("id_predmet").equals("1")));
        var four=rows.stream().filter(r->"4".equals(r.get("ocenka"))).findFirst().orElseThrow();
        var data=new HashMap<>(four);data.put("ocenka","5");table.save("update",four,data);
        var five=row("uspevaemost",four.get("id"));check("5".equals(five.get("ocenka")));table.save("update",five,four);
        data.put("ocenka","7");denied(()->table.save("update",row("uspevaemost",four.get("id")),data));
        denied(()->table.save("delete",four,Map.of()));db.logout();
        for(String role:List.of("parent","student","class_teacher","reader")){
            login(role);var visible=table.list().rows();check(!visible.isEmpty());
            if(role.equals("parent")||role.equals("student"))check(visible.stream().allMatch(r->r.get("id_shkolnik").equals("1")));
            if(role.equals("class_teacher"))check(visible.stream().allMatch(r->r.get("id_klass").equals("1")));
            denied(()->table.save("update",four,four));db.logout();
        }
        login("parent");var report=db.report("sql","SELECT uchenik_id, ocenka FROM journal.uroki ORDER BY den DESC");
        check(report.rows().stream().allMatch(r->r.get("uchenik_id").equals("1")));
        check(db.report("sql","SELECT * FROM journal.itogi WHERE god = 1900").rows().isEmpty());
        denied(()->db.report("sql","DELETE FROM journal.uroki"));denied(()->db.report("sql","SELECT * FROM journal.accounts"));
        System.out.println("PASS: teacher 4 -> 5, RLS, rejected edits, parameterized report SQL");
        var p=login("reader").profile();
        try {
            db.preferences("dark","large","compact","en");
            var saved=login("reader").profile();
            check(saved.theme().equals("dark") && saved.language().equals("en"));
            denied(()->db.preferences("dark","large","compact","de"));
            db.preferences("light","normal","normal");
            check(login("reader").profile().language().equals("en"));
        } finally {
            db.preferences(Objects.requireNonNullElse(p.theme(),"light"),Objects.requireNonNullElse(p.size(),"normal"),
                    Objects.requireNonNullElse(p.density(),"normal"),p.language());
        }
        String user="lr5_reader_user",old=accounts.get(user),next=UUID.randomUUID().toString();
        denied(()->{db.password("wrong",next);return null;});
        db.password(old,next);db.logout();
        try{denied(()->db.login(user,old));db.login(user,next);}
        finally{db.login(user,next);db.password(next,old);}
        db.logout();login("reader");db.logout();
        System.out.println("PASS: saved settings, old password check, new login and logout");
    }
    public static void main(String[] args)throws Exception{
        if(args.length!=1)throw new IllegalArgumentException("DatabaseCheck <accounts.json> — только для отдельной демобазы");
        Map<String,String> passwords=new Gson().fromJson(Files.readString(Path.of(args[0])),new TypeToken<Map<String,String>>(){}.getType());
        try(Db db=new Db()){new DatabaseCheck(db,passwords).run();}
    }
}
