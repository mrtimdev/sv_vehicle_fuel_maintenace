package sv.timdev.service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import sv.timdev.entity.TelegramSetting;
import sv.timdev.enums.TelegramNotificationType;

public final class GarageMessage {
    private GarageMessage() {}

    public static final String KM = """
            🚚 រថយន្ត {plate} បានមកដល់ហ្គារ៉ាសចាក់ប្រេង
            🛠 ប្រភេទថែទាំ៖ {maintenanceType}
            🕒 ម៉ោងមកដល់៖ {arrivalTime}
            👤 អ្នកជូនដំណឹង៖ {sender}

            📨 ផ្ញើនៅ៖ {sentAt}""";
    private static final Pattern FIELD = Pattern.compile("\\{(plate|maintenanceType|arrivalTime|sentAt|sender|reminderNumber)\\}");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm:ss a", Locale.ENGLISH);

    public static String template(TelegramSetting setting) {
        String value = setting.getMessageTemplateKm();
        return value == null || value.isBlank() ? KM : value.strip().replace("\r\n","\n");
    }

    public static void validate(TelegramSetting setting) {
        if (setting.getNotificationType() != TelegramNotificationType.TRUCK_MAINTENANCE) return;
        String text = template(setting);
        String plain = FIELD.matcher(text).replaceAll("");
        if (text.length() > 2500 || plain.contains("{") || plain.contains("}") || !text.contains("{plate}"))
            throw new IllegalArgumentException("Include {plate} and use only the listed garage fields (maximum 2500 characters).");
        setting.setMessageLanguage(TelegramSetting.Language.KM);
        setting.setMessageTemplateKm(text);
    }

    public record Rendered(String text, List<Map<String,Object>> entities) {}

    public static Rendered render(TelegramSetting setting, String plate, String types, LocalDateTime arrival,
                                LocalDateTime sent, String sender, int number) {
        var digits = java.text.NumberFormat.getIntegerInstance(Locale.forLanguageTag("km-KH-u-nu-khmr"));
        digits.setGroupingUsed(false);
        var fields = Map.of("plate", plate, "maintenanceType", types, "arrivalTime", TIME.format(arrival),
                "sentAt", TIME.format(sent), "sender", Objects.requireNonNullElse(sender, "មិនមានទិន្នន័យ"),
                "reminderNumber", digits.format(number));
        var text = new StringBuilder();
        var entities = new ArrayList<Map<String,Object>>();
        for (String line : template(setting).split("\n")) {
            if (!text.isEmpty()) text.append('\n');
            int start = text.length();
            var matcher = FIELD.matcher(line);
            int cursor = 0;
            while (matcher.find()) {
                text.append(line, cursor, matcher.start());
                String key = matcher.group(1);
                String value = fields.get(key);
                if ("plate".equals(key)) {
                    // Telegram code entities cannot overlap italics.
                    addItalics(entities, line, start, text.length());
                    entities.add(Map.of("type", "code", "offset", text.length(), "length", value.length()));
                    start = text.length() + value.length();
                }
                text.append(value);
                cursor = matcher.end();
            }
            text.append(line, cursor, line.length());
            // Telegram entity offsets and Java String indices both use UTF-16 code units.
            addItalics(entities, line, start, text.length());
        }
        return new Rendered(text.toString(), entities);
    }

    private static void addItalics(List<Map<String,Object>> entities, String line, int start, int end) {
        if (line.contains("{sentAt}") && end > start) {
            entities.add(Map.of("type", "italic", "offset", start, "length", end - start));
        }
    }
}
