package sv.timdev.enums;

public enum MenuPermission {
    DESTINATION_SETTINGS_VIEW_DETAILS("Destination Settings - View Details"),
    DUPLICATE_DATA_ACCESS("Duplicate Data"),
    TRUCK_REVISION_ACCESS("Truck Revisions"),
    TEMPORARY_COMPANY_TRUCK_ACCESS("Temporary Company Trucks"),
    TEMPORARY_COMPANY_SMALL_TRUCK_ACCESS("Temporary Company Small Trucks"),
    TEMPORARY_COMPANY_SMALL_TRUCK_UPDATE("Temporary Company Small Trucks - Edit"),
    TEMPORARY_COMPANY_SMALL_TRUCK_DELETE("Temporary Company Small Trucks - Delete"),
    TEMPORARY_COMPANY_TRUCK_UPDATE("Temporary Company Trucks - Edit"),
    TEMPORARY_COMPANY_TRUCK_DELETE("Temporary Company Trucks - Delete"),
    TRUCK_MAINTENANCE_MANAGE("Truck Maintenance - Full Data Entry"),
    TRUCK_MAINTENANCE_ACCESS("Truck Maintenance Status"),
    TRUCK_MAINTENANCE_CHANGE_STATUS("Truck Maintenance - Open Status"),
    TRUCK_MAINTENANCE_OPENED_ACCESS("Truck Maintenance - Opened Records");

    private final String displayName;

    MenuPermission(String displayName) { this.displayName = displayName; }

    public String getDisplayName() { return displayName; }
}
