package ua.kpi.simpleeditor.common;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

/**
 * Спільна конфігурація для перетворення
 * Java-об'єктів у JSON та навпаки.
 */
public final class Json {

    public static final Gson GSON = new GsonBuilder()
            .disableHtmlEscaping()
            .create();

    private Json() {
    }
}
