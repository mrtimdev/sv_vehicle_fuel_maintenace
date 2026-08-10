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

    public boolean hasFatsRequest() {
        return fats != null && fats.request() != null && fats.request().requested();
    }

    public boolean hasOilsRequest() {
        return oils != null && oils.request() != null && oils.request().requested();
    }

    public boolean hasAnyRequest() {
        return hasFatsRequest() || hasOilsRequest();
    }

    public boolean hasApprovedFatsRequest() {
        return isApproved(fats);
    }

    public boolean hasApprovedOilsRequest() {
        return isApproved(oils);
    }

    public boolean hasAnyApprovedRequest() {
        return hasApprovedFatsRequest() || hasApprovedOilsRequest();
    }

    public boolean hasBothApprovedRequests() {
        return hasApprovedFatsRequest() && hasApprovedOilsRequest();
    }

    private boolean isApproved(TruckMaintenanceStatus maintenanceStatus) {
        return maintenanceStatus != null
                && maintenanceStatus.request() != null
                && maintenanceStatus.request().requested()
                && "APPROVED".equalsIgnoreCase(maintenanceStatus.request().status());
    }
}
