package sv.timdev.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "application_settings")
public class ApplicationSetting {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, columnDefinition = "boolean default true")
    private boolean fuelDistanceSync = true;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean fuelTripSync;

    public boolean isFuelTripSync() { return fuelTripSync; }
    public void setFuelTripSync(boolean enabled) { fuelTripSync = enabled; }

    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean arrivalAutoReply;

    @Column(nullable = false, columnDefinition = "integer default 5")
    private int arrivalReminderMinutes = 5;

    public int getArrivalReminderMinutes() { return arrivalReminderMinutes; }
    public void setArrivalReminderMinutes(int minutes) { arrivalReminderMinutes = minutes; }

    public boolean isArrivalAutoReply() { return arrivalAutoReply; }
    public void setArrivalAutoReply(boolean enabled) { arrivalAutoReply = enabled; }

    public boolean isFuelDistanceSync() { return fuelDistanceSync; }
    public void setFuelDistanceSync(boolean enabled) { fuelDistanceSync = enabled; }

    @Column(name="require_fuel_shift", nullable=false)
    private boolean requireFuelShift = false;

    public boolean isRequireFuelShift() { return requireFuelShift; }
    public void setRequireFuelShift(boolean value) { requireFuelShift = value; }

    @Column(name="require_fuel_cabinet_setup", nullable=false, columnDefinition="boolean default false")
    private boolean requireFuelCabinetSetup = false;

    public boolean isRequireFuelCabinetSetup() { return requireFuelCabinetSetup; }
    public void setRequireFuelCabinetSetup(boolean value) { requireFuelCabinetSetup = value; }

    @Column(name="allow_truck_maintenance_status",nullable=false,columnDefinition="boolean default false")
    private boolean allowTruckMaintenanceStatus=false;
    public boolean isAllowTruckMaintenanceStatus(){return allowTruckMaintenanceStatus;}
    public void setAllowTruckMaintenanceStatus(boolean value){allowTruckMaintenanceStatus=value;}

    @Column(name="truck_maintenance_duplicate_fields",nullable=false,length=255)
    private String truckMaintenanceDuplicateFields="REQUEST_DATE,TRUCK,DEPARTMENT,INTERVAL_KM,CURRENT_KM,LAST_CHANGE_DATE,LAST_CHANGE_KM,NEXT_RANGE,MAINTENANCE_TYPE";
    public String getTruckMaintenanceDuplicateFields(){return truckMaintenanceDuplicateFields;}
    public void setTruckMaintenanceDuplicateFields(String value){truckMaintenanceDuplicateFields=value;}
    public java.util.Set<sv.timdev.enums.TruckMaintenanceDuplicateField> getDuplicateFields(){
        var result=java.util.EnumSet.noneOf(sv.timdev.enums.TruckMaintenanceDuplicateField.class);
        if(checkTruckMaintenanceDuplicates && truckMaintenanceDuplicateFields!=null && !truckMaintenanceDuplicateFields.isBlank())
            for(String field:truckMaintenanceDuplicateFields.split(",")) result.add(sv.timdev.enums.TruckMaintenanceDuplicateField.valueOf(field));
        return result;
    }

    @Column(name="check_truck_maintenance_duplicates",nullable=false,columnDefinition="boolean default true")
    private boolean checkTruckMaintenanceDuplicates=true;
    public boolean isCheckTruckMaintenanceDuplicates(){return checkTruckMaintenanceDuplicates;}
    public void setCheckTruckMaintenanceDuplicates(boolean value){checkTruckMaintenanceDuplicates=value;}

    @Column(name = "show_fats_and_oil_maintenance", nullable = false)
    private boolean showFatsAndOilMaintenance = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by")
    private User updatedBy;

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public boolean isShowFatsAndOilMaintenance() {
        return showFatsAndOilMaintenance;
    }

    public void setShowFatsAndOilMaintenance(boolean showFatsAndOilMaintenance) {
        this.showFatsAndOilMaintenance = showFatsAndOilMaintenance;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public User getUpdatedBy() {
        return updatedBy;
    }

    public void setUpdatedBy(User updatedBy) {
        this.updatedBy = updatedBy;
    }
}
