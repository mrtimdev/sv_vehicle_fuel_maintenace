package sv.timdev.enums;

import java.util.Locale;

public enum TruckMaintenanceType {
    GREASING("GREASING"),
    ENGINE_OIL_CHANGE("ENGINE OIL CHANGE");

    private final String displayName;
    TruckMaintenanceType(String displayName) { this.displayName = displayName; }
    public String getDisplayName() { return displayName; }

    public static TruckMaintenanceType fromExcel(String value) {
        String normalized = value.trim().toUpperCase(Locale.ROOT).replace(' ', '_');
        try { return valueOf(normalized); }
        catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Maintenance Type must be GREASING or ENGINE OIL CHANGE.");
        }
    }
}
