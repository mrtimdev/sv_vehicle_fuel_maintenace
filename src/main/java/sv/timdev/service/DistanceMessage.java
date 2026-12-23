package sv.timdev.service;

import static sv.timdev.service.TelegramHtml.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import sv.timdev.entity.TelegramSetting;
import sv.timdev.enums.TelegramNotificationType;

public final class DistanceMessage {
    private DistanceMessage() {}

    private static final String LEGACY_EN = """
            Distance of {plate} synced
            Current KM: {previousKm} + {distanceKm} = {currentKm} KM
            Remaining balance KM (overdue − / remaining +)
            Engine oil: {oilKm} KM
            Greasing: {greaseKm} KM
            Synced from: {url}""";
    private static final String LEGACY_KM = """
            បានធ្វើសមកាលកម្មចម្ងាយរថយន្ត {plate}
            គីឡូបច្ចុប្បន្ន៖ {previousKm} + {distanceKm} = {currentKm} KM
            គីឡូនៅសល់៖ លើស(-) / សល់(+)
            ប្តូរប្រេងម៉ាស៊ីន៖ {oilKm} KM
            បាញ់ខ្លាញ់៖ {greaseKm} KM
            ប្រភពទិន្នន័យ៖ {url}""";
    public static final String EN = """
            🔔 Distance of {plate} synced

            📌 Current KM: {previousKm} + {distanceKm} = {currentKm} KM

            ⚙️ Remaining balance KM (overdue − / remaining +)
            • Engine oil: {oilKm} KM
            • Greasing: {greaseKm} KM

            📋 Synced from: {url}""";
    public static final String KM = """
            🔔 បានធ្វើសមកាលកម្មចម្ងាយរថយន្ត {plate}

            📌 គីឡូបច្ចុប្បន្ន៖ {previousKm} + {distanceKm} = {currentKm} KM

            ⚙️ គីឡូនៅសល់៖ លើស(-) / សល់(+)
            • ប្តូរប្រេងម៉ាស៊ីន៖ {oilKm} KM
            • បាញ់ខ្លាញ់៖ {greaseKm} KM

            📋 ប្រភពទិន្នន័យ៖ {url}""";
    public static final String REMINDER_KM = """
            🔔 រំលឹកការថែទាំរថយន្ត {plate}
            📍 គីឡូបច្ចុប្បន្ន៖ {currentKm} KM

            {alerts}""";
    public static final String REMINDER_EN = """
            🔔 Maintenance reminder for {plate}
            📍 Current KM: {currentKm} KM

            {alerts}""";

    private static final DateTimeFormatter SENT = DateTimeFormatter.ofPattern("MMM dd, yyyy hh:mm a", Locale.ENGLISH);

    public static String template(TelegramSetting setting, boolean english) {
        String value = english ? setting.getMessageTemplateEn() : setting.getMessageTemplateKm();
        String legacy = english ? LEGACY_EN : LEGACY_KM;
        if (value == null || value.isBlank() || value.replace("\r\n", "\n").strip().equals(legacy))
            return english ? EN : KM;
        return value;
    }

    private static final Pattern FIELD = Pattern.compile("\\{([^{}]*)\\}");
    private static final Set<String> FIELDS = Set.of("plate","previousKm","distanceKm","currentKm","oilKm","greaseKm","url");

    public static void validate(TelegramSetting setting) {
        if (setting.getNotificationType() != TelegramNotificationType.TRUCK_DISTANCE_SYNC) return;
        if (setting.getBotToken() == null || !setting.getBotToken().matches("[0-9]+:[a-zA-Z0-9_-]+"))
            throw new IllegalArgumentException("Invalid Telegram bot token.");
        if (setting.getChatId() == null || setting.getChatId().isBlank())
            throw new IllegalArgumentException("Enter the Telegram chat ID for distance notifications.");
        if (setting.getMessageLanguage() == null) setting.setMessageLanguage(TelegramSetting.Language.KM);
        check(setting.getMessageTemplateKm(), false);
        check(setting.getMessageTemplateEn(), false);
        check(setting.getDistanceReminderKm(), true);
        check(setting.getDistanceReminderEn(), true);
    }

    private static void check(String text, boolean reminder) {
        if (text == null || text.isBlank()) return;
        if (text.length() > 2500) throw new IllegalArgumentException("Use at most 2500 characters per template.");
        var fields = FIELD.matcher(text);
        while (fields.find()) {
            if (!FIELDS.contains(fields.group(1)) && !(reminder && "alerts".equals(fields.group(1)))) throw new IllegalArgumentException("Unknown field " + fields.group());
        }
        if (FIELD.matcher(text).replaceAll("").matches("(?s).*[{}].*"))
            throw new IllegalArgumentException("Check the braces in the distance message.");
    }

    private static String km(BigDecimal value) {
        return value.setScale(3, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private static String signed(double value) {
        return (value > 0 ? "+" : "") + km(BigDecimal.valueOf(value));
    }

    // Same boundaries as Engine Oil & Greasing MaintenanceColor.forBalance.
    // The receipt already contains the rounded balance for each maintenance type.
    private static String alert(boolean english, String name, double balance, String url) {
        if (balance > 500) return "";
        name = "<a href=\"" + escape(url) + "\">" + escape(name) + "</a>";
        if (balance < 0) return "🔴 " + name + (english ? " · Danger · overdue by " : " · លើសគីឡូ ")
                + km(BigDecimal.valueOf(-balance)) + " KM";
        return "🟡 " + name + (english ? " · Warning · " : " · ជិតដល់គីឡូ · នៅសល់ ")
                + km(BigDecimal.valueOf(balance)) + (english ? " KM remaining" : " KM");
    }

    static String reminder(TelegramSetting setting, FuelDistanceSync.Trip trip,
                           FuelDistanceSync.Receipt receipt, String maintenanceBase) {
        boolean english = setting.getMessageLanguage() == TelegramSetting.Language.EN;
        String alerts = java.util.stream.Stream.of(
                alert(english, english ? "Greasing" : "បាញ់ខ្លាញ់", receipt.greaseRemainingKm(),
                        maintenanceUrl(maintenanceBase, "shoot/fats", trip.plate())),
                alert(english, english ? "Engine oil change" : "ប្ដូរប្រេងម៉ាស៊ីន", receipt.oilRemainingKm(),
                        maintenanceUrl(maintenanceBase, "change/oils", trip.plate())))
                .filter(line -> !line.isEmpty()).collect(java.util.stream.Collectors.joining("\n"));
        if (alerts.isEmpty()) return "";
        String template = english ? setting.getDistanceReminderEn() : setting.getDistanceReminderKm();
        if (template == null || template.isBlank()) template = english ? REMINDER_EN : REMINDER_KM;
        // Older saved reminder templates may still contain the Fuel quick-view footer.
        template = template.replace("📋 {url}", "").replace("{url}", "").strip();
        if (!template.contains("{alerts}")) template += "\n\n{alerts}";
        return format(template, english, trip.plate(), trip.km(), receipt.currentKm(),
                receipt.oilRemainingKm(), receipt.greaseRemainingKm(), null, alerts);
    }

    public static String maintenanceUrl(String base, String route, String plate) {
        var uri = java.net.URI.create(TruckQuickLinks.publicBase(base));
        if (uri.getHost() == null || uri.getRawUserInfo() != null || uri.getRawQuery() != null
                || uri.getRawFragment() != null || !Set.of("http", "https").contains(uri.getScheme()))
            throw new IllegalArgumentException("Invalid maintenance public URL");
        return uri.toASCIIString() + "/admin/trucks/" + route + "?page=0&licensePlate="
                + org.springframework.web.util.UriUtils.encode(plate, java.nio.charset.StandardCharsets.UTF_8)
                + "&truckStatus=&maintenanceStatus=&groupName=&size=100";
    }

    public static String render(TelegramSetting setting, String plate, double distance, double current,
                                double oil, double grease, String url) {
        boolean english = setting.getMessageLanguage() == TelegramSetting.Language.EN;
        return format(template(setting, english), english, plate, distance, current, oil, grease, url, null);
    }

    private static String format(String template, boolean english, String plate, double distance,
                                 double current, double oil, double grease, String url, String alerts) {
        var total = BigDecimal.valueOf(current);
        var added = BigDecimal.valueOf(distance);
        var fields = Map.of("alerts", alerts == null ? "" : alerts,
                "plate", alerts == null ? escape(plate) : "<code>" + escape(plate) + "</code>", "previousKm", km(total.subtract(added)),
                "distanceKm", km(added), "currentKm", km(total), "oilKm", signed(oil), "greaseKm", signed(grease),
                "url", alerts == null ? quickViewLink(url, english) : "");
        return FIELD.matcher(escape(template)).replaceAll(m ->
                java.util.regex.Matcher.quoteReplacement(fields.get(m.group(1))))
                + "\n\n<i>Sent at: " + SENT.format(ZonedDateTime.now(ZoneId.of("Asia/Phnom_Penh"))) + "</i>";
    }
}
