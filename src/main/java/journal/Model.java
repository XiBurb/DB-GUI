package journal;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;
import com.google.gson.reflect.TypeToken;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public final class Model {
    private Model() {}
    public record Field(String key, String title, String type, String ref, List<String> values,
                        Integer min, Integer max, boolean optional, boolean computed,
                        @SerializedName("default") String initial) {}
    public record Table(String title, String group, List<Field> fields) {}
    public record Menu(String key, String parent, String title, String module, String entry,
                       String relation, boolean insert, boolean update, boolean delete) {}
    public record Profile(String login, String role, String display, String theme, String size, String density, String language) {}
    public record Session(Profile profile, List<Menu> menu) {}
    public record Rows(List<String> columns, List<Map<String,String>> rows) {}
    public record Option(String id, String label, String group) {
        @Override public String toString() { return label; }
    }
    public static final Path BIN = binaries();
    private static Path binaries() {
        try {
            Path source=Path.of(Model.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            return Files.isDirectory(source) ? source : source.getParent();
        } catch (URISyntaxException e) { throw new IllegalStateException(e); }
    }
    public static Path file(String relative) {
        String root=System.getProperty("journal.home", System.getenv("JOURNAL_HOME"));
        if(root!=null && !root.isBlank())return Path.of(root).resolve(relative);
        for(Path dir=BIN;dir!=null;dir=dir.getParent()){
            if(Files.isRegularFile(dir.resolve("config/catalog.json")) && Files.isRegularFile(dir.resolve("compose.yaml")))
                return dir.resolve(relative);
        }
        return BIN.resolve(relative);
    }
    public static Map<String,Table> catalog() throws IOException {
        try (Reader in=Files.newBufferedReader(file("config/catalog.json"), StandardCharsets.UTF_8)) {
            return new Gson().fromJson(in, new TypeToken<LinkedHashMap<String,Table>>() {}.getType());
        }
    }
    public static String display(Map<String,String> row, Field f) {
        String value=Objects.toString(row.get(f.key()+(f.type().equals("ref")?"_label":"")), "");
        return "choice".equals(f.type())?I18n.text(value):value;
    }
    public static String error(Throwable e) {
        while ((e instanceof java.util.concurrent.CompletionException ||
                e instanceof java.util.concurrent.ExecutionException) && e.getCause()!=null) e=e.getCause();
        if(e instanceof java.sql.SQLException sql) {
            String state=Objects.toString(sql.getSQLState(),"");
            if(state.startsWith("08") || state.startsWith("28")) return I18n.text("Не удалось войти или связаться с PostgreSQL. Проверьте логин, пароль и адрес базы.");
            return I18n.text(switch(state) {
                case "42501" -> "Недостаточно прав для этой операции.";
                case "23503" -> "Проверьте связанную запись. Удаление невозможно, пока на неё ссылаются другие строки.";
                case "23505" -> "Запись с таким сочетанием значений уже существует.";
                case "23502","23514","22P02","22001","22007","22008" -> "Проверьте обязательные поля, длину, даты и допустимые значения.";
                case "57014" -> "Превышено время выполнения запроса.";
                default -> I18n.format("PostgreSQL отклонил операцию (%s).",state);
            });
        }
        return I18n.text(Objects.toString(e.getMessage(),"Операция не выполнена."));
    }
}
