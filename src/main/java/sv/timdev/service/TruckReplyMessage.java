package sv.timdev.service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import sv.timdev.entity.TelegramSetting;
import sv.timdev.entity.TruckNoFuleRecored;

public final class TruckReplyMessage {
    private TruckReplyMessage() {}

    @lombok.Getter
    @lombok.RequiredArgsConstructor
    public enum Step {
        DESTINATION("destination","📍","Destination recorded",
                "គោលដៅ #{destinationId} · {plate}\n🗺️ បានពិនិត្យ និងផ្ដល់គោលដៅ៖ {destination}\n🕒 {destinationTime}",
                "Destination #{destinationId} · {plate}\n🗺️ {destination}\n🕒 {destinationTime}",
                "{destinationId} {destination} {destinationTime}"),
        FUEL("fuel","⛽","Fuel record created",
                "កំណត់ត្រាប្រេង{fleet} #{recordId} · {plate}\n🕒 {fuelTime}\n\n🔗 {url}",
                "{fleet} fuel record #{recordId} · {plate}\n🕒 {fuelTime}\n\n🔗 {url}",
                "{recordId} {fuelTime} {url}"),
        DEDUCTION("deduction","✅","Deduction completed",
                "បានចាក់ប្រេងរួចរាល់ {recordId} · {plate}\n🕒 {deductedTime}\n⏱️ ម៉ោងសរុប៖ {totalHours}\n\n🔗 {url}",
                "Deducted · Complete #{recordId} · {plate}\n🕒 {deductedTime}\n⏱️ Final total hours: {totalHours}\n\n🔗 {url}",
                "{recordId} {fuelTime} {deductedTime} {totalHours} {url}");

        private final String key, icon, label, km, en, fields;

        String template(TelegramSetting setting, boolean english) {
            String value = switch (this) {
                case DESTINATION -> english ? setting.getDestinationTemplateEn() : setting.getDestinationTemplateKm();
                case FUEL -> english ? setting.getFuelTemplateEn() : setting.getFuelTemplateKm();
                case DEDUCTION -> english ? setting.getDeductionTemplateEn() : setting.getDeductionTemplateKm();
            };
            return value == null || value.isBlank() ? (english ? en : km) : value.strip();
        }
    }

    private static final Pattern FIELD = Pattern.compile("\\{(\\w+)\\}");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm:ss",Locale.ENGLISH);

    static void validate(TelegramSetting setting) {
        for (var step : Step.values()) {
            for (boolean english : new boolean[]{false,true}) {
                var text = step.template(setting,english);
                var allowed = "{plate} {fleet} {arrivalTime} " + step.fields;
                var plain = FIELD.matcher(text).replaceAll(m -> allowed.contains(m.group()) ? "" : m.group());
                if (text.length() > 2500 || plain.contains("{") || plain.contains("}")
                        || text.indexOf("{url}") != text.lastIndexOf("{url}"))
                    throw new IllegalArgumentException(step.label + (english ? " (EN)" : " (KM)")
                            + " accepts up to 2500 characters and these fields only: " + allowed + ". Use at most one link.");
            }
        }
    }

    static String render(TelegramSetting setting, TruckNoFuleRecored arrival, Step step,
                         TruckArrivals.Stop stop, TruckArrivals.Trip trip, String url, LocalDateTime now) {
        boolean en = setting.getMessageLanguage() == TelegramSetting.Language.EN;
        String text = step.template(setting,en);
        boolean small = "SMALL".equals(trip == null ? arrival.getFleet().name() : trip.source());
        var fields = new HashMap<String,String>();
        fields.put("plate",TruckArrivalMessage.copyablePlate(arrival.getTruck().getLicensePlate()));
        fields.put("fleet",en ? (small ? "Small truck" : "Big truck") : (small ? "រថយន្តតូច" : "រថយន្តធំ"));
        fields.put("arrivalTime",TIME.format(arrival.getArrivedAt()));
        if (step == Step.DESTINATION) {
            fields.put("destinationId",stop.id().toString());
            fields.put("destination",TelegramHtml.escape(stop.name()));
            fields.put("destinationTime",TIME.format(stop.createdAt()));
        } else {
            fields.put("recordId",trip.id().toString());
            fields.put("fuelTime",TIME.format(trip.createdAt()));
            if (step == Step.DEDUCTION) {
                fields.put("deductedTime",TIME.format(trip.deductedAt()));
                var span = Duration.between(arrival.getArrivedAt().withNano(0),trip.deductedAt().withNano(0));
                fields.put("totalHours",trip.deductedAt().isBefore(trip.createdAt()) ? "—" :
                        "%02d:%02d:%02d".formatted(span.toHours(),span.toMinutesPart(),span.toSecondsPart()));
                if (!text.contains("{totalHours}"))
                    text += en ? "\n⏱️ Final total hours: {totalHours}" : "\n⏱️ ម៉ោងសរុប៖ {totalHours}";
            }
            if (url != null) {
                fields.put("url",TelegramHtml.quickViewLink(url,en));
                if (!text.contains("{url}")) text += "\n\n🔗 {url}";
            } else {
                // Never fall back to an unencrypted record ID if the key is missing.
                text = text.replace("🔗 {url}","").replace("{url}","").strip();
            }
        }
        String body = FIELD.matcher(TelegramHtml.escape(text)).replaceAll(m -> Matcher.quoteReplacement(fields.get(m.group(1))));
        return step.icon + " " + body + TruckArrivalMessage.footer(en, now);
    }
}
