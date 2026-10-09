package sv.timdev.enums;

public enum TruckMaintenanceDuplicateField {
    REQUEST_DATE("requestDate", "maintenance.modal.requested"),
    TRUCK("truck", "maintenance.column.truck"),
    DEPARTMENT("department", "maintenance.department"),
    INTERVAL_KM("intervalKm", "maintenance.interval"),
    CURRENT_KM("currentKm", "maintenance.current"),
    LAST_CHANGE_DATE("lastChangeDate", "maintenance.last_date"),
    LAST_CHANGE_KM("lastChangeKm", "maintenance.last_km"),
    NEXT_RANGE("nextRange", "maintenance.next"),
    MAINTENANCE_TYPE("maintenanceType", "maintenance.type");

    private final String property;
    private final String labelKey;
    TruckMaintenanceDuplicateField(String property,String labelKey){this.property=property;this.labelKey=labelKey;}
    public String getProperty(){return property;}
    public String getLabelKey(){return labelKey;}
}
