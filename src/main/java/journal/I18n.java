package journal;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Russian interface text is the source language. Database values and SQL keep their original form. */
public final class I18n {
    private static final Map<String,String> ENGLISH = translations();
    private static volatile String language = "ru";

    private I18n() {}

    private static Map<String,String> translations() {
        var stream = Objects.requireNonNull(I18n.class.getResourceAsStream("english.json"));
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return Map.copyOf(new Gson().fromJson(reader, new TypeToken<Map<String,String>>() {}));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static String language() { return language; }

    public static void select(String code) {
        language = "en".equals(code) ? "en" : "ru";
        Locale.setDefault(Locale.forLanguageTag(language));
    }

    public static String text(String russian) {
        return text(russian,language);
    }

    public static String text(String russian,String code) {
        return "en".equals(code) ? ENGLISH.getOrDefault(russian, russian) : russian;
    }

    public static String format(String pattern, Object... arguments) {
        return String.format(Locale.getDefault(), text(pattern), arguments);
    }
}
