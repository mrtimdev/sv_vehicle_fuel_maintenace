package sv.timdev.service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import sv.timdev.entity.TelegramSetting;
import sv.timdev.entity.TruckNoFuleRecored;
import sv.timdev.enums.TelegramNotificationType;

public final class TruckArrivalMessage {
    private TruckArrivalMessage() {}
    public static final String KM = "🚚 {heading}\n\nរថយន្តមិនទាន់មានតួលេខចាក់ប្រេង\nសូមប្រញាប់ពិនិត្យមើលជាបន្ទាន់\n\n🕒 ម៉ោងមកដល់៖ {arrivalTime}";
    public static final String EN = "Truck: {plate}\n\nArrival time: {arrivalTime}";
    private static final Pattern FIELD = Pattern.compile("\\{(heading|plate|arrivalTime|reminderNumber|sender)\\}");
    private static final DateTimeFormatter ARRIVAL = DateTimeFormatter.ofPattern("EEE, MMM dd yyyy hh:mm a", Locale.ENGLISH);
    private static final DateTimeFormatter SENT = DateTimeFormatter.ofPattern("MMM dd, yyyy hh:mm a", Locale.ENGLISH);

    public static String template(String value, boolean english) {
        return value == null || value.isBlank() ? (english ? EN : KM) : value;
    }

    public static void validate(TelegramSetting setting) {
        if (setting.getNotificationType() != TelegramNotificationType.TRUCK_NO_PENDING) return;
        if (setting.getChatId() == null || setting.getChatId().isBlank()
                || setting.getBotToken() == null || !setting.getBotToken().matches("[0-9]+:[a-zA-Z0-9_-]+"))
            throw new IllegalArgumentException("Enter a bot token and chat ID for truck arrivals.");
        check(template(setting.getMessageTemplateKm(), false));
        check(template(setting.getMessageTemplateEn(), true));
        TruckReplyMessage.validate(setting);
    }

    private static void check(String text) {
        String plain = FIELD.matcher(text).replaceAll("");
        if (text.length() > 2500 || plain.contains("{") || plain.contains("}")
                || !text.contains("{arrivalTime}") || !(text.contains("{plate}") || text.contains("{heading}")))
            throw new IllegalArgumentException("Use {arrivalTime} with {plate} or {heading}. Optional fields are {reminderNumber} and {sender}.");
    }

    public static String render(TelegramSetting setting, TruckNoFuleRecored arrival, LocalDateTime sent, String sender) {
        boolean en = setting.getMessageLanguage() == TelegramSetting.Language.EN;
        String text = template(en ? setting.getMessageTemplateEn() : setting.getMessageTemplateKm(), en);
        check(text);
        String plate = arrival.getTruck().getLicensePlate();
        String heading = arrival.getHeading();
        if (heading.equals("លេខរថយន្ត៖ " + plate)) heading = "រថយន្ត៖ " + plate;
        var digits = java.text.NumberFormat.getIntegerInstance(Locale.forLanguageTag("km-KH-u-nu-khmr"));
        digits.setGroupingUsed(false);
        String number = digits.format(arrival.notificationTimes().size() + 1);
        String copy = copyablePlate(plate);
        var fields = java.util.Map.of("plate", copy, "heading", TelegramHtml.escape(heading).replace(TelegramHtml.escape(plate), copy),
                "arrivalTime", ARRIVAL.format(arrival.getArrivedAt()), "reminderNumber",number,"sender",TelegramHtml.escape(sender));
        String body = FIELD.matcher(TelegramHtml.escape(text.replace("\r\n","\n")))
                .replaceAll(m -> Matcher.quoteReplacement(fields.get(m.group(1))));
        if (body.startsWith("🚚")) body = body.substring("🚚".length()).stripLeading();
        int newline = body.indexOf('\n');
        // Telegram code entities cannot be nested inside bold text.
        String title = newline < 0 ? body : body.substring(0, newline);
        String formatted = ("<b>" + title.replace(copy,"</b>" + copy + "<b>") + "</b>").replace("<b></b>", "");
        if (newline >= 0) formatted += body.substring(newline);
        if (!text.contains("{reminderNumber}")) formatted += "\n\n🔔 <b>ជូនដំណឹងលើកទី " + number + "</b>";
        if (!text.contains("{sender}")) formatted += "\n👤 អ្នកជូនដំណឹង៖ " + TelegramHtml.escape(sender);
        return "🚚 " + formatted + footer(en, sent);
    }

    static String copyablePlate(String plate) {
        return "<code>" + TelegramHtml.escape(plate) + "</code>";
    }

    static String footer(boolean en, LocalDateTime sent) {
        return "\n\n<i>" + (en ? "Sent at: " : "📨 ផ្ញើនៅ៖ ") + SENT.format(sent) + "</i>";
    }
}
