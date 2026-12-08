package ru.mirea.cyberclub.android.util;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

public final class BookingText {
    private static final DateTimeFormatter DISPLAY = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private BookingText() {}

    public static String time(String value) {
        return value == null ? "—" : LocalDateTime.parse(value).format(DISPLAY);
    }

    public static List<String> tags(String raw) {
        var tags = new LinkedHashSet<String>();
        for (String item : raw.split(",")) {
            String tag = item.strip().toLowerCase(Locale.ROOT);
            if (tag.isEmpty()) continue;
            if (tag.length() > 30) throw new IllegalArgumentException("Тег длиннее 30 символов");
            tags.add(tag);
        }
        if (tags.size() > 10) throw new IllegalArgumentException("Допустимо не больше 10 тегов");
        return new ArrayList<>(tags);
    }

    public static String status(String code) {
        return switch (code) {
            case "CREATED" -> "Создано";
            case "CONFIRMED" -> "Подтверждено";
            case "ACTIVE" -> "Активно";
            case "COMPLETED" -> "Завершено";
            case "CANCELLED" -> "Отменено";
            default -> code;
        };
    }
}
