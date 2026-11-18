package sv.timdev.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;
import sv.timdev.entity.TruckMaintenance;

public record TruckMonitoringStatusDTO(
        Long id,
        Long truckId,
        String licensePlate,
        String model,
        Integer year,
        String department,
        String maintenanceType,
        String maintenanceTypeDisplay,
        @JsonFormat(pattern = "yyyy-MM-dd")
        LocalDate requestDate,
        BigDecimal intervalKm,
        BigDecimal currentKm,
        @JsonFormat(pattern = "yyyy-MM-dd")
        LocalDate lastChangeDate,
        BigDecimal lastChangeKm,
        BigDecimal nextRange,
        BigDecimal kmBalance,
        String status,
        String openingReason,
        @JsonFormat(pattern = "yyyy-MM-dd")
        LocalDate openedDate,
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
        LocalDateTime changedAt,
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
        LocalDateTime createdAt,
        String createdBy,
        String openedBy,
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
        LocalDateTime garageArrivedAt
) {
    public static TruckMonitoringStatusDTO fromEntity(TruckMaintenance entity, LocalDateTime garageArrivedAt) {
        return new TruckMonitoringStatusDTO(
                entity.getId(),
                entity.getTruck() != null ? entity.getTruck().getId() : null,
                entity.getTruck() != null ? entity.getTruck().getLicensePlate() : null,
                entity.getModel(),
                entity.getYear(),
                entity.getDepartment(),
                entity.getMaintenanceType() != null ? entity.getMaintenanceType().name() : null,
                entity.getMaintenanceType() != null ? entity.getMaintenanceType().getDisplayName() : null,
                entity.getRequestDate(),
                entity.getIntervalKm(),
                entity.getCurrentKm(),
                entity.getLastChangeDate(),
                entity.getLastChangeKm(),
                entity.getNextRange(),
                entity.getKmBalance(),
                entity.getStatus() != null ? entity.getStatus().name() : null,
                entity.getOpeningReason(),
                entity.getOpenedDate(),
                entity.getChangedAt(),
                entity.getCreatedAt(),
                entity.getCreatedBy() != null ? entity.getCreatedBy().getUsername() : null,
                entity.getOpenedBy() != null ? entity.getOpenedBy().getUsername() : null,
                garageArrivedAt
        );
    }
}
