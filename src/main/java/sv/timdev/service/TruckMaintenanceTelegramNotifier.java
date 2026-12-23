package sv.timdev.service;

import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.client.RestTemplate;
import sv.timdev.enums.TelegramNotificationType;
import sv.timdev.enums.TruckMaintenanceStatus;
import sv.timdev.repository.TelegramSettingRepository;
import sv.timdev.repository.TruckMaintenanceRepository;
import sv.timdev.service.TruckMaintenanceService.StatusChanged;

@Service
@Slf4j
@RequiredArgsConstructor
public class TruckMaintenanceTelegramNotifier {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm:ss a", Locale.ENGLISH);
    private final TelegramSettingRepository settings;
    private final TruckMaintenanceRepository records;
    private final RestTemplate rest;

    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void statusChanged(StatusChanged event) {
        var record = records.lockById(event.id()).orElse(null);
        if (record == null) return;
        for (var setting : settings.findByIsActiveTrue()) {
            if (setting.getNotificationType() != TelegramNotificationType.TRUCK_MAINTENANCE
                    || setting.getChatId() == null || setting.getChatId().isBlank()) continue;
            Map<String,Object> body = new HashMap<>();
            body.put("chat_id", setting.getChatId());
            body.put("parse_mode", "HTML");
            body.put("text", message(event));
            if (Objects.equals(record.getTelegramSettingId(), setting.getId())
                    && Objects.equals(record.getTelegramChatId(), setting.getChatId())
                    && record.getTelegramMessageId() != null) {
                body.put("reply_parameters", Map.of("message_id", record.getTelegramMessageId(),
                        "allow_sending_without_reply", true));
            }
            try {
                Map<?,?> response = rest.postForObject("https://api.telegram.org/bot" + setting.getBotToken()
                        + "/sendMessage", body, Map.class);
                if (response != null && Boolean.TRUE.equals(response.get("ok"))
                        && response.get("result") instanceof Map<?,?> result && result.get("message_id") instanceof Number id) {
                    record.setTelegramSettingId(setting.getId());
                    record.setTelegramChatId(setting.getChatId());
                    record.setTelegramMessageId(id.intValue());
                    records.save(record);
                } else {
                    log.warn("Truck maintenance Telegram notification was not accepted for record {}", event.id());
                }
            } catch (Exception ex) {
                log.warn("Truck maintenance Telegram notification failed for record {}", event.id());
            }
        }
    }

    private static String message(StatusChanged event) {
        boolean opened = event.status() == TruckMaintenanceStatus.OPENED;
        String type = switch (event.type()) {
            case GREASING -> "បាញ់ខ្លាញ់";
            case ENGINE_OIL_CHANGE -> "ប្ដូរប្រេងម៉ាស៊ីន";
        };
        return "🚚 រថយន្ត <code>" + escape(event.plate()) + "</code>\n"
                + "🛠 ប្រភេទថែទាំ៖ " + type + " (" + event.type().getDisplayName() + ")\n"
                + (opened ? "🔓" : "🔒") + " ស្ថានភាព៖ " + event.previous() + " → <b>" + event.status() + "</b>\n"
                + (opened ? "📅 ថ្ងៃបើក៖ " + event.openedDate() + "\n📝 មូលហេតុ៖ " + escape(event.reason()) + "\n" : "")
                + "👤 អ្នកប្ដូរស្ថានភាព៖ " + escape(event.actor()) + "\n\n"
                + "🕒 <i>ពេលប្ដូរស្ថានភាព៖ " + TIME.format(event.changedAt()) + "</i>";
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
