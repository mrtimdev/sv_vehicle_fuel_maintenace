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

    @Column(name="require_fuel_shift", nullable=false)
    private boolean requireFuelShift = false;

    public boolean isRequireFuelShift() { return requireFuelShift; }
    public void setRequireFuelShift(boolean value) { requireFuelShift = value; }

    @Column(name="require_fuel_cabinet_setup", nullable=false, columnDefinition="boolean default false")
    private boolean requireFuelCabinetSetup = false;

    public boolean isRequireFuelCabinetSetup() { return requireFuelCabinetSetup; }
    public void setRequireFuelCabinetSetup(boolean value) { requireFuelCabinetSetup = value; }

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
