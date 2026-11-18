package sv.timdev.controller;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import sv.timdev.dto.TruckMonitoringPageResponse;
import sv.timdev.entity.DriverAppBlocking;
import sv.timdev.enums.DriverAppStatus;
import sv.timdev.repository.DriverAppBlockingRepository;
import sv.timdev.service.DriverAppBlockingService;

@RestController
@RequestMapping("/api/v1/all/driver-app-blocking")
@RequiredArgsConstructor
public class DriverAppBlockingApiController {
    private final DriverAppBlockingRepository records;
    private final DriverAppBlockingService service;

    @Value("${truck-status.api-key:TIMDEV19962026}")
    private String expectedApiKey;

    public record DriverAppBlockingDTO(
            Long id,
            Long version,
            Long truckId,
            String licensePlate,
            LocalDate date,
            String reason,
            DriverAppStatus status,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        public static DriverAppBlockingDTO from(DriverAppBlocking record) {
            return new DriverAppBlockingDTO(
                    record.getId(),
                    record.getVersion(),
                    record.getTruck() != null ? record.getTruck().getId() : null,
                    record.getTruck() != null ? record.getTruck().getLicensePlate() : null,
                    record.getDate(),
                    record.getReason(),
                    record.getDriverAppStatus(),
                    record.getCreatedAt(),
                    record.getUpdatedAt()
            );
        }
    }

    public record ApplyBlockRequest(
            String licensePlate,
            LocalDate date,
            String reason,
            String actor
    ) {}

    @GetMapping
    public ResponseEntity<?> list(
            @RequestHeader(value = "x-api-key", required = false) String apiKeyHeader,
            @RequestHeader(value = "truck-status.api-key", required = false) String altApiKeyHeader,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "desc") String direction,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String licensePlate,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {

        if (!isAuthorized(apiKeyHeader, altApiKeyHeader)) {
            return unauthorized();
        }

        LocalDate targetStart = startDate != null ? startDate : from;
        LocalDate targetEnd = endDate != null ? endDate : to;
        if (targetStart != null && targetEnd != null && targetStart.isAfter(targetEnd)) {
            return error(HttpStatus.BAD_REQUEST, "Start date must not be after end date.");
        }

        DriverAppStatus targetStatus = null;
        if (status != null && !status.isBlank()) {
            String normalized = status.trim().toUpperCase(Locale.ROOT);
            if ("BLOCKED".equals(normalized) || "BLOCK".equals(normalized)) {
                targetStatus = DriverAppStatus.BLOCKED;
            } else if ("OPENED".equals(normalized) || "OPEN".equals(normalized)) {
                targetStatus = DriverAppStatus.OPENED;
            } else {
                return error(HttpStatus.BAD_REQUEST, "Invalid status: " + status + ". Allowed values: BLOCKED, OPENED.");
            }
        }

        Specification<DriverAppBlocking> spec = (root, query, cb) -> cb.conjunction();
        String plateQuery = (licensePlate != null && !licensePlate.isBlank()) ? licensePlate : q;
        if (plateQuery != null && !plateQuery.isBlank()) {
            String term = "%" + plateQuery.trim().toLowerCase(Locale.ROOT)
                    .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            spec = spec.and((root, query, cb) -> cb.like(cb.lower(root.get("truck").get("licensePlate")), term, '\\'));
        }
        if (targetStatus != null) {
            DriverAppStatus finalStatus = targetStatus;
            spec = spec.and((root, query, cb) -> cb.equal(root.get("driverAppStatus"), finalStatus));
        }
        if (date != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("date"), date));
        }
        if (targetStart != null) {
            spec = spec.and((root, query, cb) -> cb.greaterThanOrEqualTo(root.get("date"), targetStart));
        }
        if (targetEnd != null) {
            spec = spec.and((root, query, cb) -> cb.lessThanOrEqualTo(root.get("date"), targetEnd));
        }

        int safePage = Math.max(0, page);
        int safeSize = Math.min(200, Math.max(1, size));
        String sortField = resolveSortField(sortBy);
        Sort.Direction sortDir = "asc".equalsIgnoreCase(direction) ? Sort.Direction.ASC : Sort.Direction.DESC;
        var pageable = PageRequest.of(safePage, safeSize, Sort.by(sortDir, sortField));

        var result = records.findAll(spec, pageable).map(DriverAppBlockingDTO::from);
        return ResponseEntity.ok(TruckMonitoringPageResponse.fromPage(
                result, sortBy, sortDir.name().toLowerCase(Locale.ROOT)));
    }

    @PostMapping("/block")
    public ResponseEntity<?> applyBlock(
            @RequestHeader(value = "x-api-key", required = false) String apiKeyHeader,
            @RequestHeader(value = "truck-status.api-key", required = false) String altApiKeyHeader,
            @RequestBody(required = false) ApplyBlockRequest request) {

        if (!isAuthorized(apiKeyHeader, altApiKeyHeader)) {
            return unauthorized();
        }
        if (request == null) {
            return error(HttpStatus.BAD_REQUEST, "Request body is required.");
        }
        try {
            var result = service.applyBlockByLicensePlate(
                    request.licensePlate(), request.date(), request.reason(), request.actor());
            HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
            String message = result.created()
                    ? "DriverApp record created as BLOCKED."
                    : "DriverApp status updated to BLOCKED.";
            return ResponseEntity.status(status).body(Map.of(
                    "success", true,
                    "message", message,
                    "data", DriverAppBlockingDTO.from(result.record())));
        } catch (NoSuchElementException e) {
            return error(HttpStatus.NOT_FOUND, e.getMessage());
        } catch (IllegalArgumentException e) {
            return error(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (IllegalStateException e) {
            return error(HttpStatus.CONFLICT, e.getMessage());
        }
    }

    private boolean isAuthorized(String primary, String fallback) {
        String provided = (primary != null && !primary.isBlank()) ? primary : fallback;
        return provided != null && expectedApiKey.equals(provided.trim());
    }

    private String resolveSortField(String sortBy) {
        if (sortBy == null) return "id";
        return switch (sortBy.trim()) {
            case "date" -> "date";
            case "licensePlate" -> "truck.licensePlate";
            case "status", "driverAppStatus" -> "driverAppStatus";
            case "createdAt" -> "createdAt";
            case "updatedAt" -> "updatedAt";
            default -> "id";
        };
    }

    private ResponseEntity<Map<String, Object>> unauthorized() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                "timestamp", LocalDateTime.now(),
                "status", HttpStatus.UNAUTHORIZED.value(),
                "error", "Unauthorized",
                "message", "Invalid or missing x-api-key header."));
    }

    private ResponseEntity<Map<String, Object>> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of(
                "timestamp", LocalDateTime.now(),
                "status", status.value(),
                "error", status.getReasonPhrase(),
                "message", message));
    }
}
