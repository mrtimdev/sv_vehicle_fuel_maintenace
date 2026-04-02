package timdev.timdev.dto;
import timdev.timdev.enums.OilStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;


public class TruckFatsReportDTO {
    private Long id;
    private Long truckId;
    private String truckName; // optional, if you want to show truck info
    private Double literQuantityOfFats;
    private LocalDate date;
    private Double currentKm;
    private Double distanceKm;
    private Double nextRange;
    private Double kmForFatsShoot;
    private OilStatus status;
    private String note;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private String createdBy;
    private String updatedBy;

    // --- Getters and Setters ---
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getTruckId() { return truckId; }
    public void setTruckId(Long truckId) { this.truckId = truckId; }

    public String getTruckName() { return truckName; }
    public void setTruckName(String truckName) { this.truckName = truckName; }

    public Double getLiterQuantityOfFats() { return literQuantityOfFats; }
    public void setLiterQuantityOfFats(Double literQuantityOfFats) { this.literQuantityOfFats = literQuantityOfFats; }

    public LocalDate getDate() { return date; }
    public void setDate(LocalDate date) { this.date = date; }

    public Double getCurrentKm() { return currentKm; }
    public void setCurrentKm(Double currentKm) { this.currentKm = currentKm; }

    public Double getDistanceKm() { return distanceKm; }
    public void setDistanceKm(Double distanceKm) { this.distanceKm = distanceKm; }

    public Double getNextRange() { return nextRange; }
    public void setNextRange(Double nextRange) { this.nextRange = nextRange; }

    public Double getKmForFatsShoot() { return kmForFatsShoot; }
    public void setKmForFatsShoot(Double kmForFatsShoot) { this.kmForFatsShoot = kmForFatsShoot; }

    public OilStatus getStatus() { return status; }
    public void setStatus(OilStatus status) { this.status = status; }

    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }

    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }

    public String getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(String updatedBy) { this.updatedBy = updatedBy; }
}
