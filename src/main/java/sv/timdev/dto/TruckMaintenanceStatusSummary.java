package sv.timdev.dto;

public record TruckMaintenanceStatusSummary(
        TruckMaintenanceStatus fats,
        TruckMaintenanceStatus oils) {

    public String groupName() {
        if (fats != null && fats.groupName() != null) {
            return fats.groupName();
        }
        return oils == null ? null : oils.groupName();
    }

    public Double currentKm() {
        if (oils != null && oils.currentKm() != null) {
            return oils.currentKm();
        }
        return fats == null ? null : fats.currentKm();
    }
}
