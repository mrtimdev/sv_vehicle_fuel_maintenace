package sv.timdev.entity;


import jakarta.persistence.*;
import sv.timdev.dto.ApproveStatus;
import sv.timdev.listener.AuditListener;

import java.time.LocalDateTime;

import org.hibernate.envers.Audited;
import org.springframework.format.annotation.DateTimeFormat;

import com.fasterxml.jackson.annotation.JsonBackReference;

import java.time.LocalDate;

import sv.timdev.dto.FillingStatus;

@Entity
@Table(name = "fuel_requests")
@Audited
@EntityListeners(AuditListener.class)
public class FuelRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Embedded
    private DeliveryOrderDetails deliveryOrder;

    @DateTimeFormat(pattern = "MMM dd, yyyy")
    private LocalDate date;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "truck_id", nullable = true)
    @JsonBackReference
    private Truck truck;

    private String truckOwner;
    private Double oilsQuantity;
    private Double kmQuantity;
    private String requester;
    private String position;
    private String purpose;
    private String note;
    private String approvedNote;
    private String rejectedNote;
    
    

    private LocalDateTime approvedAt;

    @Enumerated(EnumType.STRING)
    private ApproveStatus status = ApproveStatus.PENDING;

    @Enumerated(EnumType.STRING)
    private FillingStatus fillingStatus = FillingStatus.PENDING;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approved_by", nullable = true)
    private User approvedBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by", nullable = false)
    private User createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by", nullable = true)
    private User updatedBy;

    private LocalDateTime changedAt;
    

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "changed_by", nullable = true)
    private User changedBy;

    private LocalDateTime filledAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "filled_by", nullable = true)
    private User filledBy; // for fill the km

    @PrePersist
    public void onCreate() {
        createdAt = LocalDateTime.now();
    }

    @PreUpdate
    public void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public DeliveryOrderDetails getDeliveryOrder() {
        return deliveryOrder;
    }

    public void setDeliveryOrder(DeliveryOrderDetails deliveryOrder) {
        this.deliveryOrder = deliveryOrder;
    }

    public LocalDate getDate() {
        return date;
    }

    public void setDate(LocalDate date) {
        this.date = date;
    }

    public Truck getTruck() {
        return truck;
    }

    public void setTruck(Truck truck) {
        this.truck = truck;
    }

    public String getTruckOwner() {
        return truckOwner;
    }

    public void setTruckOwner(String truckOwner) {
        this.truckOwner = truckOwner;
    }

    public Double getOilsQuantity() {
        return oilsQuantity;
    }

    public void setOilsQuantity(Double oilsQuantity) {
        this.oilsQuantity = oilsQuantity;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public String getApprovedNote() {
        return approvedNote;
    }

    public void setApprovedNote(String approvedNote) {
        this.approvedNote = approvedNote;
    }

    public String getRejectedNote() {
        return rejectedNote;
    }

    public void setRejectedNote(String rejectedNote) {
        this.rejectedNote = rejectedNote;
    }

    public LocalDateTime getApprovedAt() {
        return approvedAt;
    }

    public void setApprovedAt(LocalDateTime approvedAt) {
        this.approvedAt = approvedAt;
    }

    public ApproveStatus getStatus() {
        return status;
    }

    public void setStatus(ApproveStatus status) {
        this.status = status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }


    public String getRequester() {
        return requester;
    }

    public void setRequester(String requester) {
        this.requester = requester;
    }

    public String getPosition() {
        return position;
    }

    public void setPosition(String position) {
        this.position = position;
    }

    public String getPurpose() {
        return purpose;
    }

    public void setPurpose(String purpose) {
        this.purpose = purpose;
    }

    public User getApprovedBy() {
        return approvedBy;
    }

    public void setApprovedBy(User approvedBy) {
        this.approvedBy = approvedBy;
    }

    public User getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(User createdBy) {
        this.createdBy = createdBy;
    }

    public User getUpdatedBy() {
        return updatedBy;
    }

    public void setUpdatedBy(User updatedBy) {
        this.updatedBy = updatedBy;
    }

    public LocalDateTime getChangedAt() {
        return changedAt;
    }

    public void setChangedAt(LocalDateTime changedAt) {
        this.changedAt = changedAt;
    }

    public User getChangedBy() {
        return changedBy;
    }

    public void setChangedBy(User changedBy) {
        this.changedBy = changedBy;
    }

    public Double getKmQuantity() {
        return kmQuantity;
    }

    public void setKmQuantity(Double kmQuantity) {
        this.kmQuantity = kmQuantity;
    }

    public FillingStatus getFillingStatus() {
        return fillingStatus;
    }

    public void setFillingStatus(FillingStatus fillingStatus) {
        this.fillingStatus = fillingStatus;
    }

    public LocalDateTime getFilledAt() {
        return filledAt;
    }

    public void setFilledAt(LocalDateTime filledAt) {
        this.filledAt = filledAt;
    }

    public User getFilledBy() {
        return filledBy;
    }

    public void setFilledBy(User filledBy) {
        this.filledBy = filledBy;
    }
}
