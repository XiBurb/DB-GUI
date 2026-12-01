package journal;

import static journal.Model.*;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;

public final class RecordsDb {
    private final Db db;
    private final String key;
    private final Table table;
    public RecordsDb(Db db,String key) {
        this.db=db;this.key=key;this.table=db.tables.get(key);
        if(table==null)throw new IllegalArgumentException("Неизвестная таблица.");
    }
    public Rows list() throws Exception {
        db.access(key,"read");
        var fields=new ArrayList<>(List.of("t.id","t.xmin::text AS version"));
        for(Field f:table.fields()) {
            String column="t."+f.key();fields.add(column);
            if(!"ref".equals(f.type()))continue;
            String label=Set.of("shkolnik","roditel").contains(f.ref())
                    ? "(SELECT concat_ws(' ',r.familiya,r.imya,r.otchestvo) FROM public."+f.ref()+" r WHERE r.id="+column+")"
                    : "journal.caption('"+f.ref()+"',"+column+")";
            fields.add(label+" AS "+f.key()+"_label");
        }
        return db.query("SELECT "+String.join(",",fields)+" FROM public."+key+" t ORDER BY t.id");
    }
    public Map<String,List<Option>> options(String action) throws Exception {
        db.access(key,action);
        var result=new LinkedHashMap<String,List<Option>>();
        for(Field f:table.fields()) if("ref".equals(f.type())){
            String source=f.ref();
            String label=switch(source){
                case "shkolnik","roditel","uchitel"->"concat_ws(' ',familiya,imya,otchestvo)";
                case "klass"->"nomer_klassa"; default->"nazvanie";
            };
            String group=source.equals("shkolnik")?",id_klass":"";
            String filter=source.equals("predmet") && db.role().equals("lr5_teacher")?" WHERE lr5.teacher_subject(id)":"";
            result.put(f.key(),db.query("SELECT id,"+label+" AS label"+group+" FROM public."+source+filter+" ORDER BY label,id").rows()
                    .stream().map(r->new Option(r.get("id"),r.get("label"),r.get("id_klass"))).toList());
        }
        return result;
    }
    private String value(Field f,String raw){
        String v=raw==null?"":raw.strip();
        if(v.isEmpty()){
            if(f.optional())return null;
            throw new IllegalArgumentException(I18n.format("Заполните поле «%s».",I18n.text(f.title())));
        }
        try {
            switch(f.type()){
                case "date" -> LocalDate.parse(v);
                case "ref","integer" -> {
                    int n=Integer.parseInt(v);
                    if(n<Objects.requireNonNullElse(f.min(),1) || n>Objects.requireNonNullElse(f.max(),Integer.MAX_VALUE))
                        throw new NumberFormatException();
                }
                case "choice" -> {if(!f.values().contains(v))throw new IllegalArgumentException();}
                case "text" -> {if(f.max()!=null && v.codePointCount(0,v.length())>f.max())throw new IllegalArgumentException();}
                default -> throw new IllegalArgumentException();
            }
        }catch(DateTimeParseException|IllegalArgumentException e){throw new IllegalArgumentException(I18n.format("Проверьте значение поля «%s».",I18n.text(f.title())));}
        return v;
    }
    public String save(String op, Map<String,String> row, Map<String,String> data) throws Exception {
        if(!Set.of("create","update","delete").contains(op))throw new IllegalArgumentException("Неизвестное действие.");
        return db.change(key,op,()->{
            var names=new ArrayList<String>();var args=new ArrayList<String>();
            if(!op.equals("delete")){
                for(Field f:table.fields())if(!f.computed()){names.add(f.key());args.add(value(f,data.get(f.key())));}
                if(key.equals("itogovye_ocenki")){
                    int annual=Integer.parseInt(data.get("godovaya"));String exam=data.get("ekzamen");
                    if(exam!=null && !exam.isBlank()){
                        var check=db.query("SELECT p.ekzamen::text='да' AND k.nomer_klassa ~ '^(9|11)([^0-9]|$)' AS ok FROM public.predmet p,public.klass k WHERE p.id=? AND k.id=?",data.get("id_predmet"),data.get("id_klass")).rows();
                        if(check.isEmpty() || !Db.yes(check.getFirst().get("ok")))throw new IllegalArgumentException("Экзамен доступен для экзаменационного предмета в 9 или 11 классе.");
                        annual=(annual+Integer.parseInt(exam)+1)/2;
                    }
                    names.add("itogovaya");args.add(Integer.toString(annual));
                }
            }
            String relation="public."+key;
            String sql=switch(op){
                case "create" -> "INSERT INTO "+relation+" ("+String.join(",",names)+") VALUES ("+String.join(",",Collections.nCopies(names.size(),"?"))+")";
                case "update" -> "UPDATE "+relation+" SET "+String.join(",",names.stream().map(k->k+"=?").toList());
                default -> "DELETE FROM "+relation;
            };
            if(!op.equals("create")){
                sql+=" WHERE id=? AND xmin::text=?";args.add(row.get("id"));args.add(row.get("version"));
            }
            var saved=db.query(sql+" RETURNING id",args.toArray(String[]::new)).rows();
            if(saved.isEmpty())throw new IllegalStateException("Строка изменилась, удалена или недоступна. Обновите таблицу.");
            return saved.getFirst().get("id");
        });
    }
}
