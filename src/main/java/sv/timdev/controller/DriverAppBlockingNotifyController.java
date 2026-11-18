package sv.timdev.controller;

import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import sv.timdev.service.DriverAppBlockingNotificationService;
import sv.timdev.service.TruckMaintenanceGarageNotificationService.Notice;

@RestController
@RequiredArgsConstructor
public class DriverAppBlockingNotifyController {
    private final DriverAppBlockingNotificationService notifications;
    private final MessageSource messages;

    @PostMapping("/company-trucks/user-record/{id}/driver-app-notify")
    @PreAuthorize("hasAuthority('COMPANY_TRUCK_VIEW')")
    public Map<String, Object> notifyBigBlocked(@PathVariable Long id, Locale locale) {
        return response(notifications.notifyBigBlocked(id), locale);
    }

    @PostMapping("/company-small-trucks/user-record/{id}/driver-app-notify")
    @PreAuthorize("hasAuthority('COMPANY_TRUCK_VIEW')")
    public Map<String, Object> notifySmallBlocked(@PathVariable Long id, Locale locale) {
        return response(notifications.notifySmallBlocked(id), locale);
    }

    private Map<String, Object> response(Notice notice, Locale locale) {
        var formatted = notice.arrivedAt().format(DateTimeFormatter.ofPattern("yyyy-MM-dd hh:mm a", Locale.ENGLISH));
        return Map.of(
                "message", messages.getMessage(notice.partial() ? "maintenance.gate.partial" : "driverapp.gate.sent", null, locale),
                "notified", true,
                "arrival", messages.getMessage("driverapp.gate.notified_at", new Object[]{formatted}, locale)
        );
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<?> error(ResponseStatusException failure, Locale locale) {
        return ResponseEntity.status(failure.getStatusCode())
                .body(Map.of("message", messages.getMessage(failure.getReason(), null, failure.getReason(), locale)));
    }
}
