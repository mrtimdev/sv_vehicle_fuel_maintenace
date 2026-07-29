package sv.timdev.dto;

public record TruckMaintenanceStatus(
        String type,
        String status,
        String statusColor,
        String licensePlate,
        String groupName,
        Double serviceIntervalKm,
        Double currentKm,
        Double remainingKm,
        TruckMaintenanceRequest request) {
}
