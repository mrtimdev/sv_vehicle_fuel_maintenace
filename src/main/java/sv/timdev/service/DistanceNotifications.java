package sv.timdev.service;

import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import sv.timdev.entity.DistanceSyncLog;
import sv.timdev.enums.TelegramNotificationType;
import sv.timdev.repository.DistanceSyncLogRepository;
import sv.timdev.repository.TelegramSettingRepository;
import sv.timdev.service.FuelDistanceSync.Receipt;
import sv.timdev.service.FuelDistanceSync.Trip;

@Service
@Slf4j
public class DistanceNotifications {
    private final TelegramSettingRepository settings;
    private final DistanceSyncLogRepository logs;
    private final RestClient telegram;
    private final String publicUrl;
    private final String maintenanceBase;
    private final TruckQuickLinks links;

    public DistanceNotifications(TelegramSettingRepository settings, DistanceSyncLogRepository logs,
            RestClient.Builder builder, @Value("${fuel.public-url}") String publicUrl, TruckQuickLinks links,
            @Value("${maintenance.public-url:http://127.0.0.1:8082}") String maintenanceBase) {
        this.maintenanceBase = maintenanceBase;
        this.links = links;
        this.settings = settings;
        this.logs = logs;
        this.publicUrl = TruckQuickLinks.publicBase(publicUrl);
        var transport = new SimpleClientHttpRequestFactory();
        transport.setConnectTimeout(2000);
        transport.setReadTimeout(5000);
        telegram = builder.requestFactory(transport).baseUrl("https://api.telegram.org").build();
    }

    public void issue(String key, String plate, String message) {
        log.warn("Distance sync {} ({}): {}", key, plate, message);
        try {
            logs.save(new DistanceSyncLog(key, plate, message));
        } catch (RuntimeException ex) {
            log.error("Cannot save distance issue for {} ({})", key, ex.getClass().getSimpleName());
        }
    }

    // Called only after Fuel saves a confirmed receipt. Telegram cannot change that outcome.
    void confirmed(Trip trip, Receipt receipt) {
        notifySync(trip, receipt, false);
    }

    void confirmedTrip(Trip trip, Receipt receipt) {
        notifySync(trip, receipt, true);
    }

    private void notifySync(Trip trip, Receipt receipt, boolean fuelTrip) {
        if (Boolean.FALSE.equals(receipt.created())) return;
        try {
            var target = settings.findByIsActiveTrue().stream()
                    .filter(s -> s.getNotificationType() == TelegramNotificationType.TRUCK_DISTANCE_SYNC)
                    .findFirst().orElse(null);
            if (target == null) return;
            if (receipt.currentKm() == null || receipt.oilRemainingKm() == null || receipt.greaseRemainingKm() == null) {
                issue(trip.recordKey(), trip.plate(), "Distance synced. Engine Oil returned no maintenance totals for Telegram.");
                return;
            }
            var key = trip.recordKey();
            if (!links.configured()) {
                issue(key, trip.plate(), "Distance synced. Configure FUEL_QUICK_VIEW_KEY to send Telegram links.");
                return;
            }
            long id = Long.parseLong(key.substring(key.indexOf('-') + 1));
            var url = publicUrl + links.path(key.startsWith("SMALL-"), id);
            var text = DistanceMessage.render(target, trip.plate(), trip.km(), receipt.currentKm(),
                    receipt.oilRemainingKm(), receipt.greaseRemainingKm(), url);
            var result = telegram.post().uri(uri -> uri.pathSegment("bot" + target.getBotToken(), "sendMessage").build())
                    .body(Map.of("chat_id", target.getChatId(), "text", text, "parse_mode", "HTML",
                            "disable_web_page_preview", true))
                    .retrieve().body(Map.class);
            if (result == null || !Boolean.TRUE.equals(result.get("ok"))) {
                issue(key, trip.plate(), "Distance synced. Telegram did not confirm delivery. Check the bot and chat.");
                return;
            }
            if (!fuelTrip || !target.isDistanceReminderEnabled() || !Boolean.TRUE.equals(receipt.created())) return;
            String reminder = DistanceMessage.reminder(target, trip, receipt, maintenanceBase);
            if (reminder.isEmpty()) return;
            if (!(result.get("result") instanceof Map<?,?> sent)
                    || !(sent.get("message_id") instanceof Number idSent) || idSent.longValue() <= 0) {
                issue(key, trip.plate(), "Maintenance reply skipped. Telegram returned no message ID.");
                return;
            }
            var reply = telegram.post().uri(uri -> uri.pathSegment("bot" + target.getBotToken(), "sendMessage").build())
                    .body(Map.of("chat_id", target.getChatId(), "text", reminder, "parse_mode", "HTML",
                            "disable_web_page_preview", true, "reply_parameters", Map.of(
                                    "message_id", idSent.longValue(), "allow_sending_without_reply", false)))
                    .retrieve().body(Map.class);
            if (reply == null || !Boolean.TRUE.equals(reply.get("ok")))
                issue(key, trip.plate(), "Distance synced. Telegram did not confirm the maintenance reply.");
        } catch (RestClientResponseException ex) {
            issue(trip.recordKey(), trip.plate(), "Distance synced. Telegram returned HTTP " + ex.getStatusCode().value()
                    + ". Check the bot token, chat permissions and rate limits.");
        } catch (RuntimeException ex) {
            // Telegram request URLs contain bot tokens. Never include the exception message.
            issue(trip.recordKey(), trip.plate(), "Distance synced. Telegram notification failed (" + ex.getClass().getSimpleName() + ").");
        }
    }
}
