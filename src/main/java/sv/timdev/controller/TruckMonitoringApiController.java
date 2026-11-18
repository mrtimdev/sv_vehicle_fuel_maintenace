package sv.timdev.controller;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import sv.timdev.dto.TruckMonitoringPageResponse;
import sv.timdev.dto.TruckMonitoringStatusDTO;
import sv.timdev.enums.TruckMaintenanceStatus;
import sv.timdev.enums.TruckMaintenanceType;
import sv.timdev.service.TruckMaintenanceService;

@RestController
@RequestMapping("/api/v1/all/truck-statuses")
@RequiredArgsConstructor
public class TruckMonitoringApiController {

    private final TruckMaintenanceService service;

    @Value("${truck-status.api-key:TIMDEV19962026}")
    private String expectedApiKey;

    @GetMapping
    public ResponseEntity<?> getTruckStatuses(
            @RequestHeader(value = "x-api-key", required = false) String apiKeyHeader,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "licensePlate") String sortBy,
            @RequestParam(defaultValue = "asc") String direction,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate requestedDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate requestDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String department,
            @RequestParam(required = false) String maintenanceType,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String licensePlate,
            @RequestParam(required = false) String q) {

        if (apiKeyHeader == null || !expectedApiKey.equals(apiKeyHeader.trim())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                    "timestamp", LocalDateTime.now(),
                    "status", HttpStatus.UNAUTHORIZED.value(),
                    "error", "Unauthorized",
                    "message", "Invalid or missing x-api-key header."));
        }

        LocalDate targetRequestDate = requestedDate != null ? requestedDate
                : requestDate != null ? requestDate : date;
        LocalDate targetStartDate = startDate != null ? startDate : from;
        LocalDate targetEndDate = endDate != null ? endDate : to;

        if (targetStartDate != null && targetEndDate != null && targetStartDate.isAfter(targetEndDate)) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of(
                    "timestamp", LocalDateTime.now(),
                    "status", HttpStatus.BAD_REQUEST.value(),
                    "error", "Bad Request",
                    "message", "Start date must not be after end date."));
        }

        String rawType = maintenanceType != null ? maintenanceType : type;
        TruckMaintenanceType targetType = null;
        if (rawType != null && !rawType.isBlank()) {
            String normalized = rawType.trim().toUpperCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
            if ("GREASING".equals(normalized)) {
                targetType = TruckMaintenanceType.GREASING;
            } else if ("ENGINE_OIL_CHANGE".equals(normalized) || "ENGINE_OIL".equals(normalized)
                    || "OIL".equals(normalized) || "OILS".equals(normalized)) {
                targetType = TruckMaintenanceType.ENGINE_OIL_CHANGE;
            } else {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of(
                        "timestamp", LocalDateTime.now(),
                        "status", HttpStatus.BAD_REQUEST.value(),
                        "error", "Bad Request",
                        "message", "Invalid maintenance type: " + rawType + ". Allowed values: GREASING, ENGINE_OIL_CHANGE."));
            }
        }

        TruckMaintenanceStatus targetStatus = null;
        if (status != null && !status.isBlank()) {
            String normalized = status.trim().toUpperCase(Locale.ROOT);
            if ("CLOSED".equals(normalized)) {
                targetStatus = TruckMaintenanceStatus.CLOSED;
            } else if ("OPENED".equals(normalized) || "OPEN".equals(normalized)) {
                targetStatus = TruckMaintenanceStatus.OPENED;
            } else {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of(
                        "timestamp", LocalDateTime.now(),
                        "status", HttpStatus.BAD_REQUEST.value(),
                        "error", "Bad Request",
                        "message", "Invalid status: " + status + ". Allowed values: CLOSED, OPENED."));
            }
        }

        String targetPlate = licensePlate != null && !licensePlate.isBlank() ? licensePlate : q;

        TruckMonitoringPageResponse<TruckMonitoringStatusDTO> response = service.getMonitoringStatuses(
                targetRequestDate,
                targetStartDate,
                targetEndDate,
                department,
                targetType,
                targetStatus,
                targetPlate,
                sortBy,
                direction,
                page,
                size);

        return ResponseEntity.ok(response);
    }
}
