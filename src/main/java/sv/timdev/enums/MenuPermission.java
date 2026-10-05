package sv.timdev.enums;

public enum MenuPermission {
    TRUCK_REVISION_ACCESS("Truck Revisions"),
    TEMPORARY_COMPANY_TRUCK_ACCESS("Temporary Company Trucks"),
    TEMPORARY_COMPANY_SMALL_TRUCK_ACCESS("Temporary Company Small Trucks"),
    TEMPORARY_COMPANY_TRUCK_UPDATE("Temporary Company Trucks - Edit"),
    TEMPORARY_COMPANY_TRUCK_DELETE("Temporary Company Trucks - Delete");

    private final String displayName;

    MenuPermission(String displayName) { this.displayName = displayName; }

    public String getDisplayName() { return displayName; }
}
