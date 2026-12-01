package journal;

import static journal.Model.*;
import java.io.*;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import java.time.Instant;
import org.postgresql.PGConnection;

/** Одно окно журнала владеет одним соединением под личным логином PostgreSQL. */
public final class Db implements AutoCloseable {
    private final Properties config=new Properties();
    public final Map<String,Table> tables;
    private Connection connection;
    private Profile profile;
    public Db() throws IOException {
        String override=System.getenv("JOURNAL_CONFIG");
        Path file=override==null ? Model.file("config/journal.properties") : Path.of(override);
        try(Reader in=Files.newBufferedReader(file)) { config.load(in); }
        tables=Collections.unmodifiableMap(Model.catalog());
    }
    private Connection connect(String login, String password) throws SQLException {
        if(login.isBlank() || password.isEmpty()) throw new IllegalArgumentException("Введите логин и пароль.");
        org.postgresql.ds.PGSimpleDataSource ds=new org.postgresql.ds.PGSimpleDataSource();
        ds.setServerNames(new String[]{config.getProperty("host","127.0.0.1")});
        ds.setPortNumbers(new int[]{Integer.parseInt(config.getProperty("port","55432"))});
        ds.setDatabaseName(config.getProperty("database","school_journal"));
        ds.setSslMode(config.getProperty("sslmode","prefer"));
        ds.setConnectTimeout(7); ds.setSocketTimeout(25);
        ds.setApplicationName("SchoolJournal-Java");
        ds.setProperty("stringtype","unspecified");
        ds.setProperty("requireAuth","scram-sha-256");
        return ds.getConnection(login,password);
    }
    public Session login(String login,String password) throws Exception {
        close();
        try {
            connection=connect(login.strip(),password);
            var users=query("""
                SELECT a.login,a.display_name,g.rolname AS role,
                       a.preferences->>'theme' AS theme,a.preferences->>'size' AS size,a.preferences->>'density' AS density,
                       a.preferences->>'language' AS language
                FROM journal.accounts a JOIN pg_roles me ON me.rolname=session_user
                JOIN pg_roles g ON pg_has_role(me.oid,g.oid,'USAGE')
                WHERE a.login=session_user AND a.enabled AND NOT me.rolsuper AND NOT me.rolbypassrls
                AND g.rolname IN ('lr5_admin','lr5_teacher','lr5_class_teacher','lr5_parent','lr5_student','lr5_readonly')
                """).rows();
            if(users.size()!=1) throw new IllegalArgumentException("Требуется активный профиль с одной прикладной ролью ЛР5.");
            var p=users.getFirst();
            String language=p.get("language");
            profile=new Profile(p.get("login"),p.get("role"),p.get("display_name"),p.get("theme"),p.get("size"),p.get("density"),
                    language==null ? I18n.language() : ("en".equals(language) ? "en" : "ru"));
            try(Statement st=connection.createStatement()){st.execute("SET statement_timeout='12s'");}
            var menu=menu();
            audit("login","session","ok");
            return new Session(profile,menu);
        } catch(Exception e) {
            close();
            try {
                Path dir=Path.of(System.getProperty("user.home"),".school-journal-java");
                Files.createDirectories(dir);
                Files.writeString(dir.resolve("access.log"),Instant.now()+" login failed\n",StandardOpenOption.CREATE,StandardOpenOption.APPEND);
            } catch(IOException ignored) {}
            throw e;
        }
    }
    private List<Menu> menu() throws SQLException {
        var rows=query("""
            SELECT key,parent,title,module,entry,relation,
              coalesce(has_table_privilege('public.'||relation,'INSERT'),false) AS ins,
              coalesce(has_table_privilege('public.'||relation,'UPDATE'),false) AS upd,
              coalesce(has_table_privilege('public.'||relation,'DELETE'),false) AS del
            FROM journal.menu WHERE relation IS NULL OR has_table_privilege('public.'||relation,'SELECT') ORDER BY position
            """).rows();
        return rows.stream().map(r->new Menu(r.get("key"),r.get("parent"),r.get("title"),r.get("module"),r.get("entry"),
                r.get("relation"),yes(r.get("ins")),yes(r.get("upd")),yes(r.get("del")))).toList();
    }
    public static boolean yes(String s) { return "t".equals(s)||"true".equals(s); }
    public Menu access(String key,String action) throws SQLException {
        if(profile==null) throw new IllegalStateException("Войдите в журнал.");
        Menu m=menu().stream().filter(x->x.key().equals(key) && x.module()!=null).findFirst()
                .orElseThrow(()->new IllegalArgumentException("Раздел недоступен."));
        boolean allowed=switch(action){case "create"->m.insert(); case "update"->m.update(); case "delete"->m.delete(); default->true;};
        if(!allowed) throw new IllegalArgumentException("Нет права изменять эту таблицу.");
        return m;
    }
    public String role(){return profile.role();}
    public Rows query(String sql,String... args) throws SQLException {
        if(connection==null) throw new IllegalStateException("Войдите в журнал.");
        try(PreparedStatement st=connection.prepareStatement(sql)) {
            for(int i=0;i<args.length;i++)st.setString(i+1,args[i]);
            if(!st.execute())return new Rows(List.of(),List.of());
            try(ResultSet rs=st.getResultSet()){
                var cols=new ArrayList<String>(); var data=new ArrayList<Map<String,String>>();
                var meta=rs.getMetaData();
                for(int j=1;j<=meta.getColumnCount();j++)cols.add(meta.getColumnLabel(j));
                while(rs.next()){
                    var row=new LinkedHashMap<String,String>();
                    for(int j=0;j<cols.size();j++)row.put(cols.get(j),rs.getString(j+1));
                    data.add(row);
                }
                return new Rows(List.copyOf(cols),data);
            }
        }
    }
    @FunctionalInterface public interface Work<T>{T run() throws Exception;}
    private void audit(String op,String key,String outcome)throws SQLException{
        query("SELECT journal.record_event(?,?,?)",op,key,outcome);
    }
    public <T> T change(String key,String op,Work<T> work) throws Exception {
        try {
            access(key,op);
            connection.setAutoCommit(false);
            try {
                T result=work.run(); audit(op,key,"ok"); connection.commit(); return result;
            } catch(Exception e){connection.rollback();throw e;}
            finally {connection.setAutoCommit(true);}
        }catch(Exception e){try{audit(op,key,"error");}catch(Exception ignored){}throw e;}
    }
    /** All reads in a report see the same committed grades and run as the signed-in user. */
    public <T> T readSnapshot(String menuKey, Work<T> work) throws Exception {
        access(menuKey,"read");
        connection.setAutoCommit(false);
        try {
            try (Statement st=connection.createStatement()) {
                st.execute("SET TRANSACTION ISOLATION LEVEL REPEATABLE READ, READ ONLY");
            }
            T result=work.run();
            connection.commit();
            return result;
        } catch(Exception e) {
            connection.rollback();
            throw e;
        } finally {
            connection.setAutoCommit(true);
        }
    }
    private Rows report(String key,SelectQuery select) throws Exception {
        return readSnapshot(key,()->query(select.sql(),select.values().toArray(String[]::new)));
    }
    public Rows report(String key,String sql) throws Exception {
        try {Rows data=report(key,SelectQuery.parse(sql));audit("run",key,"ok");return data;}
        catch(Exception e){try{audit("run",key,"error");}catch(Exception ignored){}throw e;}
    }
    public void preferences(String theme,String size,String density) throws Exception {
        preferences(theme,size,density,profile.language());
    }
    public Profile preferences(String theme,String size,String density,String language) throws Exception {
        if(!Set.of("light","dark").contains(theme) || !Set.of("normal","large").contains(size) || !Set.of("normal","compact").contains(density)
                || !Set.of("ru","en").contains(language))
            throw new IllegalArgumentException("Проверьте настройки.");
        change("preferences","preferences",()->query("""
                UPDATE journal.accounts SET preferences = preferences || jsonb_build_object(
                    'theme',?::text,'size',?::text,'density',?::text,'language',?::text)
                WHERE login=session_user
                """,theme,size,density,language));
        profile=new Profile(profile.login(),profile.role(),profile.display(),theme,size,density,language);
        return profile;
    }
    public void password(String old,String next) throws Exception {
        if(next.codePointCount(0,next.length())<8 || next.length()>256 || next.equals(old))
            throw new IllegalArgumentException("Введите новый пароль длиной от 8 до 256 символов, отличный от прежнего.");
        change("password","password",()->{
            try(Connection proof=connect(profile.login(),old)) {
                char[] chars=next.toCharArray();
                try {connection.unwrap(PGConnection.class).alterUserPassword(profile.login(),chars,"scram-sha-256");}
                finally{Arrays.fill(chars,'\0');}
            }
            return null;
        });
    }
    public void logout() throws SQLException {try{if(profile!=null)audit("logout","session","ok");}finally{close();}}
    @Override public void close() throws SQLException {
        profile=null;
        if(connection!=null){try{connection.close();}finally{connection=null;}}
    }
}
