package sv.timdev.service;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Consumer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;
import sv.timdev.dto.Status;
import sv.timdev.entity.TelegramSetting;
import sv.timdev.entity.Truck;
import sv.timdev.enums.DriverAppStatus;
import sv.timdev.enums.TelegramNotificationType;
import sv.timdev.repository.CompanySmallTruckRepository;
import sv.timdev.repository.CompanyTruckRepository;
import sv.timdev.repository.DriverAppBlockingRepository;
import sv.timdev.repository.TelegramSettingRepository;
import sv.timdev.service.TruckMaintenanceGarageNotificationService.Notice;

@Service
@Slf4j
@RequiredArgsConstructor
public class DriverAppBlockingNotificationService {
    private static final DateTimeFormatter BLOCK_DATE = DateTimeFormatter.ofPattern("d MMM uuuu", Locale.ENGLISH);
    private static final DateTimeFormatter NOTICE_TIME = DateTimeFormatter.ofPattern("d MMM uuuu, hh:mm a",
            Locale.ENGLISH);
    private final CompanyTruckRepository big;
    private final CompanySmallTruckRepository small;
    private final DriverAppBlockingRepository blockings;
    private final TelegramSettingRepository telegram;
    private final RestTemplate rest;

    @TransactionalEventListener
    public void onRecordChanged(DriverAppBlockingService.RecordChanged change) {
        var targets = blockingTargets();
        if (targets.isEmpty()) {
            log.warn("No active DriverApp blocking Telegram chat for truck {}", change.plate());
            return;
        }
        String title = switch (change.action()) {
            case CREATED -> "🔒 *Truck blocked in DriverApp*";
            case UPDATED -> "✏️ *DriverApp record edited*";
            case STATUS_CHANGED -> change.status() == DriverAppStatus.OPENED
                    ? "🔓 *Truck reopened in DriverApp*"
                    : "🔒 *Truck reblocked in DriverApp*";
        };
        String actorLabel = switch (change.action()) {
            case CREATED -> "Blocked by";
            case UPDATED -> "Edited by";
            case STATUS_CHANGED -> "Changed by";
        };
        String status = change.previousStatus() == null ? statusLabel(change.status())
                : "~" + statusLabel(change.previousStatus()) + "~ \\-\\> " + statusLabel(change.status());
        String text = title + truckAndDate(change.plate(), change.date())
                + "\n📊 *Status:* " + status
                + "\n\n📝 *Reason:* " + escapeMarkdown(change.reason())
                + "\n\n👤 *" + actorLabel + ":* " + escapeMarkdown(change.actor());
        sendToTargets(targets, text);
    }

    @Transactional
    public Notice notifyBigBlocked(Long recordId) {
        var record = big.lockForGarageArrival(recordId)
                .orElseThrow(
                        () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "maintenance.gate.record_missing"));
        return notifyBlockedRecord(record.getTruck(), record.getStatus(), record.getDriverAppNotifiedAt(),
                at -> {
                    record.setDriverAppNotifiedAt(at);
                    big.saveAndFlush(record);
                });
    }

    @Transactional
    public Notice notifySmallBlocked(Long recordId) {
        var record = small.lockForGarageArrival(recordId)
                .orElseThrow(
                        () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "maintenance.gate.record_missing"));
        return notifyBlockedRecord(record.getTruck(), record.getStatus(), record.getDriverAppNotifiedAt(),
                at -> {
                    record.setDriverAppNotifiedAt(at);
                    small.saveAndFlush(record);
                });
    }

    private Notice notifyBlockedRecord(Truck truck, Status status, LocalDateTime existingNotifiedAt,
            Consumer<LocalDateTime> persistNotifiedAt) {
        if (existingNotifiedAt != null) {
            return new Notice(existingNotifiedAt, false);
        }
        if (status != Status.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "maintenance.gate.record_changed");
        }
        var blocking = blockings.findByTruck_Id(truck.getId())
                .filter(b -> b.getDriverAppStatus() == DriverAppStatus.BLOCKED)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "driverapp.gate.stale"));

        var targets = blockingTargets();
        if (targets.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "driverapp.gate.no_target");
        }

        var notifiedAt = LocalDateTime.now(ZoneId.of("Asia/Phnom_Penh"));
        String actor = resolveNotifiedBy();
        String text = "🔔 *DriverApp block reminder from Fuel Team*"
                + truckAndDate(truck.getLicensePlate(), blocking.getDate())
                + "\n\n📝 *Reason:* " + escapeMarkdown(blocking.getReason())
                + "\n\n🕒 *Notified at:* " + notifiedAt.format(NOTICE_TIME) + " ICT"
                + (actor != null ? "\n👤 *Notified by:* " + escapeMarkdown(actor) : "");

        int sent = sendToTargets(targets, text);
        if (sent == 0) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "maintenance.gate.failed");
        }
        persistNotifiedAt.accept(notifiedAt);
        return new Notice(notifiedAt, sent < targets.size());
    }

    private static String statusLabel(DriverAppStatus status) {
        return status == DriverAppStatus.BLOCKED ? "BLOCK" : status.name();
    }

    private static String truckAndDate(String plate, LocalDate date) {
        String plateCode = plate.replace("\\", "\\\\").replace("`", "\\`");
        return "\n\n🚚 *Truck:* `" + plateCode + "`\n📅 *Block date:* " + date.format(BLOCK_DATE);
    }

    private static String escapeMarkdown(String text) {
        StringBuilder escaped = new StringBuilder(text.length());
        for (char ch : text.toCharArray()) {
            if ("\\_*[]()~`>#+-=|{}.!".indexOf(ch) >= 0) {
                escaped.append('\\');
            }
            escaped.append(ch);
        }
        return escaped.toString();
    }

    private List<TelegramSetting> blockingTargets() {
        return telegram.findByIsActiveTrue().stream()
                .filter(t -> t.getNotificationType() == TelegramNotificationType.DRIVER_APP_BLOCKING
                        && t.getChatId() != null && !t.getChatId().isBlank())
                .toList();
    }

    private int sendToTargets(List<TelegramSetting> targets, String text) {
        int sent = 0;
        for (var target : targets) {
            try {
                var response = rest.postForObject(
                        "https://api.telegram.org/bot" + target.getBotToken() + "/sendMessage",
                        Map.of("chat_id", target.getChatId(), "text", text, "parse_mode", "MarkdownV2"),
                        Map.class);
                if (response != null && Boolean.TRUE.equals(response.get("ok"))) {
                    sent++;
                } else {
                    log.warn("Telegram did not accept DriverApp block notification for setting {}", target.getId());
                }
            } catch (RestClientResponseException ex) {
                log.warn("DriverApp block notification failed for Telegram setting {} (HTTP {})",
                        target.getId(), ex.getStatusCode().value());
            } catch (Exception ex) {
                log.warn("DriverApp block notification failed for Telegram setting {} ({})",
                        target.getId(), ex.getClass().getSimpleName());
            }
        }
        return sent;
    }

    private String resolveNotifiedBy() {
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated())
            return null;
        String name = auth.getName();
        return (name != null && !name.isBlank() && !"anonymousUser".equals(name)) ? name : null;
    }
}
