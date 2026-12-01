package journal;

import java.util.*;
import java.util.regex.*;

public record SelectQuery(String sql,List<String> values) {
    private static final Map<String,Set<String>> VIEWS=Map.of(
            "uroki",Set.of("den","uchenik","uchenik_id","klass","predmet","tema","ocenka","prisutstvie"),
            "itogi",Set.of("god","uchenik","uchenik_id","klass","predmet","godovaya","ekzamen","itogovaya"),
            "uspehi",Set.of("god","klass","uchenik","uchenik_id","srednyaya","kategoriya"));
    private static final Pattern TOKEN=Pattern.compile("\\s*('(?:''|[^'])*'|[a-zA-Z_][a-zA-Z_0-9]*|[0-9]+|<>|!=|<=|>=|[=><.,*;])");
    public static SelectQuery parse(String text) {
        if(text.length()>12000)throw new IllegalArgumentException("Запрос слишком длинный.");
        return new Parser(text.strip()).parse();
    }
    private static final class Parser {
        final List<String> tokens=new ArrayList<>(),values=new ArrayList<>();
        String view;int pos;
        Parser(String input) {
            Matcher m=TOKEN.matcher(input);int start=0;
            while(start<input.length()){
                m.region(start,input.length());
                if(!m.lookingAt())throw new IllegalArgumentException(I18n.format("Проверьте синтаксис запроса около позиции %s.",start+1));
                String t=m.group(1);tokens.add(t.startsWith("'")?t:t.toLowerCase(Locale.ROOT));start=m.end();
            }
        }
        String next(){if(pos>=tokens.size())throw new IllegalArgumentException("Запрос не закончен.");return tokens.get(pos++);}
        boolean take(String t){if(pos<tokens.size() && t.equals(tokens.get(pos))){pos++;return true;}return false;}
        void need(String t){if(!take(t))throw new IllegalArgumentException(I18n.format("Ожидалось %s.",t.toUpperCase(Locale.ROOT)));}
        String field(String f){if(!VIEWS.get(view).contains(f))throw new IllegalArgumentException(I18n.format("Неизвестное поле «%s».",f));return f;}
        SelectQuery parse(){
            need("select");
            var columns=new ArrayList<String>();
            if(take("*"))columns.add("*");else do{columns.add(next());}while(take(","));
            need("from");if(take("journal"))need(".");view=next();
            if(!VIEWS.containsKey(view))throw new IllegalArgumentException("Доступны journal.uroki, journal.itogi и journal.uspehi.");
            if(!columns.equals(List.of("*")))columns.forEach(this::field);
            if(new HashSet<>(columns).size()!=columns.size())throw new IllegalArgumentException("Столбец повторяется.");
            String sql="SELECT "+String.join(",",columns)+" FROM journal."+view;
            if(take("where")){
                var conditions=new ArrayList<String>();
                do{
                    String f=field(next()),op=next(),v=next();
                    if(!Set.of("=","!=","<>",">","<",">=","<=","like","ilike").contains(op))throw new IllegalArgumentException("Неизвестный оператор.");
                    if(v.startsWith("'"))v=v.substring(1,v.length()-1).replace("''","'");
                    else if(!v.matches("[0-9]+"))throw new IllegalArgumentException("Строки и даты заключайте в одинарные кавычки.");
                    conditions.add(f+" "+op+" ?");values.add(v);
                }while(take("and"));
                sql+=" WHERE "+String.join(" AND ",conditions);
            }
            if(take("order")){
                need("by");var order=new ArrayList<String>();
                do{String f=field(next());if(take("desc"))f+=" DESC";else if(take("asc"))f+=" ASC";order.add(f);}while(take(","));
                sql+=" ORDER BY "+String.join(",",order);
            }
            int limit=1000;
            if(take("limit")){
                try{limit=Integer.parseInt(next());}catch(NumberFormatException e){throw new IllegalArgumentException("LIMIT должен быть целым.");}
                if(limit<1 || limit>5000)throw new IllegalArgumentException("LIMIT должен быть от 1 до 5000.");
            }
            take(";");
            if(pos!=tokens.size())throw new IllegalArgumentException("Проверьте остаток запроса. Разрешён один SELECT.");
            return new SelectQuery(sql+" LIMIT "+limit,List.copyOf(values));
        }
    }
}
