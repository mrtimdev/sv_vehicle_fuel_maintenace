package sv.timdev.enums;

public enum MenuPermission {
    FUEL_LOAN_MANAGE("Fuel Loans - Manage"),
    FUEL_SHIFT_MANAGE("Fuel Shifts and Cabinets - Manage"),
    TRUCK_MANAGE("Trucks and Models - Manage"),
    AVERAGE_MANAGE("Averages - Manage"),
    SESSION_MANAGE("User Sessions - Manage"),
    TELEGRAM_MANAGE("Telegram Settings - Manage"),
    PERMISSION_MANAGE("Permission Catalog - Manage"),
    DESTINATION_REPORTS("Destinations - Full Reports"),
    SUB_TRUCK_REPORTS("Sub Trucks - Reports"),
    FUEL_REQUEST_REPORTS("Fuel Requests - Reports"),
    DUPLICATE_DATA_REVIEW("Duplicate Data - Check and Clear"),
    DESTINATION_SETTINGS_VIEW_DETAILS("Destination Settings - View Details"),
    DUPLICATE_DATA_ACCESS("Duplicate Data"),
    TRUCK_REVISION_ACCESS("Truck Revisions"),
    TEMPORARY_COMPANY_TRUCK_ACCESS("Temporary Company Trucks"),
    TEMPORARY_COMPANY_SMALL_TRUCK_ACCESS("Temporary Company Small Trucks"),
    TEMPORARY_COMPANY_SMALL_TRUCK_UPDATE("Temporary Company Small Trucks - Edit"),
    TEMPORARY_COMPANY_SMALL_TRUCK_DELETE("Temporary Company Small Trucks - Delete"),
    TEMPORARY_COMPANY_TRUCK_UPDATE("Temporary Company Trucks - Edit"),
    TEMPORARY_COMPANY_TRUCK_DELETE("Temporary Company Trucks - Delete"),
    DRIVER_APP_BLOCKING_MANAGE("DriverApp Blocking Status - Manage"),
    TRUCK_MAINTENANCE_MANAGE("Truck Maintenance - Full Data Entry"),
    TRUCK_MAINTENANCE_ACCESS("Truck Maintenance Status"),
    TRUCK_MAINTENANCE_CHANGE_STATUS("Truck Maintenance - Open Status"),
    TRUCK_MAINTENANCE_OPENED_ACCESS("Truck Maintenance - Opened Records");

    private final String displayName;

    MenuPermission(String displayName) { this.displayName = displayName; }

    public String getDisplayName() { return displayName; }
}
