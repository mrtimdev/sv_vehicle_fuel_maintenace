package sv.timdev.service;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Consumer;
import lombok.RequiredArgsConstructor;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;
import sv.timdev.dto.Status;
import sv.timdev.entity.Truck;
import sv.timdev.enums.DriverAppStatus;
import sv.timdev.enums.TelegramNotificationType;
import sv.timdev.repository.CompanySmallTruckRepository;
import sv.timdev.repository.CompanyTruckRepository;
import sv.timdev.repository.DriverAppBlockingRepository;
import sv.timdev.repository.TelegramSettingRepository;
import sv.timdev.service.TruckMaintenanceGarageNotificationService.Notice;

@Service
@RequiredArgsConstructor
public class DriverAppBlockingNotificationService {
    private final CompanyTruckRepository big;
    private final CompanySmallTruckRepository small;
    private final DriverAppBlockingRepository blockings;
    private final TelegramSettingRepository telegram;
    private final RestTemplate rest;

    @Transactional
    public Notice notifyBigBlocked(Long recordId) {
        var record = big.lockForGarageArrival(recordId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "maintenance.gate.record_missing"));
        return notifyBlockedRecord(record.getTruck(), record.getStatus(), record.getDriverAppNotifiedAt(),
                at -> {
                    record.setDriverAppNotifiedAt(at);
                    big.saveAndFlush(record);
                });
    }

    @Transactional
    public Notice notifySmallBlocked(Long recordId) {
        var record = small.lockForGarageArrival(recordId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "maintenance.gate.record_missing"));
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

        var targets = telegram.findByIsActiveTrue().stream()
                .filter(t -> t.getNotificationType() == TelegramNotificationType.DRIVER_APP_BLOCKING
                        && t.getChatId() != null && !t.getChatId().isBlank())
                .toList();
        if (targets.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "driverapp.gate.no_target");
        }

        var notifiedAt = LocalDateTime.now(ZoneId.of("Asia/Phnom_Penh"));
        String time = notifiedAt.format(DateTimeFormatter.ofPattern("yyyy-MM-dd hh:mm a", Locale.ENGLISH));
        String actor = resolveNotifiedBy();
        String text = "DriverApp Block Alert — " + time
                + "\nTruck: " + truck.getLicensePlate()
                + "\nDate: " + blocking.getDate()
                + "\nReason: " + blocking.getReason()
                + (actor != null ? "\nNotified by: " + actor : "");

        int sent = 0;
        for (var target : targets) {
            try {
                var response = rest.postForObject(
                        "https://api.telegram.org/bot" + target.getBotToken() + "/sendMessage",
                        Map.of("chat_id", target.getChatId(), "text", text),
                        Map.class);
                if (response != null && Boolean.TRUE.equals(response.get("ok"))) sent++;
            } catch (Exception ex) {
                LoggerFactory.getLogger(getClass()).warn("DriverApp block notification failed for truck {}", truck.getId());
            }
        }
        if (sent == 0) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "maintenance.gate.failed");
        }
        persistNotifiedAt.accept(notifiedAt);
        return new Notice(notifiedAt, sent < targets.size());
    }

    private String resolveNotifiedBy() {
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) return null;
        String name = auth.getName();
        return (name != null && !name.isBlank() && !"anonymousUser".equals(name)) ? name : null;
    }
}
