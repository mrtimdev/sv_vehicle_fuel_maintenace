package sv.timdev.dto;

import java.time.LocalDateTime;

public record TruckMaintenanceRequest(
        boolean requested,
        Long id,
        String status,
        String type,
        Long latestReportId,
        LocalDateTime createdAt,
        TruckMaintenanceRequester requester,
        String reason) {
}
