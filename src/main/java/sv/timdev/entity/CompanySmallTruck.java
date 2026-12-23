package sv.timdev.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;

import org.hibernate.envers.Audited;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.format.annotation.DateTimeFormat;

import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import sv.timdev.dto.RequestStatus;
import sv.timdev.dto.Status;
import sv.timdev.enums.DuplicateStatus;
import sv.timdev.enums.HasRevise;
import sv.timdev.enums.ReviseStatus;
import sv.timdev.listener.AuditListener;

@Entity
@Table(name = "company_small_trucks")
@Audited
@EntityListeners(AuditListener.class)
public class CompanySmallTruck implements DuplicateTrip {
    @jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
    @org.hibernate.annotations.ColumnDefault("'PENDING'")
    @jakarta.persistence.Column(name = "check_status", nullable = false)
    private sv.timdev.enums.CheckStatus checkStatus = sv.timdev.enums.CheckStatus.PENDING;
    @jakarta.persistence.ManyToOne(fetch = jakarta.persistence.FetchType.LAZY)
    @jakarta.persistence.JoinColumn(name = "checked_by")
    private User checkedBy;
    @jakarta.persistence.Column(name = "checked_at")
    private java.time.LocalDateTime checkedAt;
    public sv.timdev.enums.CheckStatus getCheckStatus() { return checkStatus; }
    public void setCheckStatus(sv.timdev.enums.CheckStatus value) { checkStatus = value; }
    public User getCheckedBy() { return checkedBy; }
    public void setCheckedBy(User value) { checkedBy = value; }
    public java.time.LocalDateTime getCheckedAt() { return checkedAt; }
    public void setCheckedAt(java.time.LocalDateTime value) { checkedAt = value; }


    @jakarta.persistence.Transient
    private boolean imported;
    public void markImported() { imported = true; }
    public boolean fromImport() { return imported; }


    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fuel_shift_id")
    @JsonIgnore
    private FuelShift fuelShift;

    public FuelShift getFuelShift() { return fuelShift; }
    public void setFuelShift(FuelShift shift) { fuelShift = shift; }

    @jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
    @jakarta.persistence.Column(name = "clear_status", nullable = false)
    private sv.timdev.enums.ClearStatus clearStatus = sv.timdev.enums.ClearStatus.PENDING;

    @jakarta.persistence.ManyToOne(fetch = jakarta.persistence.FetchType.LAZY)
    @jakarta.persistence.JoinColumn(name = "cleared_by")
    private User clearedBy;

    @jakarta.persistence.Column(name = "cleared_at")
    private java.time.LocalDateTime clearedAt;

    public sv.timdev.enums.ClearStatus getClearStatus() { return clearStatus; }
    public void setClearStatus(sv.timdev.enums.ClearStatus value) { clearStatus = value; }
    public User getClearedBy() { return clearedBy; }
    public void setClearedBy(User value) { clearedBy = value; }
    public java.time.LocalDateTime getClearedAt() { return clearedAt; }
    public void setClearedAt(java.time.LocalDateTime value) { clearedAt = value; }

    @jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
    @jakarta.persistence.Column(name = "clear_source")
    private sv.timdev.enums.ClearSource clearSource;
    public sv.timdev.enums.ClearSource getClearSource() { return clearSource; }
    public void setClearSource(sv.timdev.enums.ClearSource value) { clearSource = value; }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name="garage_arrived_at")
    private LocalDateTime garageArrivedAt;
    public LocalDateTime getGarageArrivedAt(){return garageArrivedAt;}
    public void setGarageArrivedAt(LocalDateTime value){garageArrivedAt=value;}

    @Column(name="driver_app_notified_at")
    private LocalDateTime driverAppNotifiedAt;
    public LocalDateTime getDriverAppNotifiedAt(){return driverAppNotifiedAt;}
    public void setDriverAppNotifiedAt(LocalDateTime value){driverAppNotifiedAt=value;}

    @Embedded
    private DeliveryOrderDetails deliveryOrder;

    public DeliveryOrderDetails getDeliveryOrder() { return deliveryOrder; }
    public void setDeliveryOrder(DeliveryOrderDetails deliveryOrder) { this.deliveryOrder = deliveryOrder; }

    @OneToOne(mappedBy = "companySmallTruck", fetch = FetchType.LAZY)
    @JsonIgnore
    private TemporaryCompanySmallTruck temporaryCompanySmallTruck;

    public TemporaryCompanySmallTruck getTemporaryCompanySmallTruck() {
        return temporaryCompanySmallTruck;
    }

    public void setTemporaryCompanySmallTruck(TemporaryCompanySmallTruck temporaryCompanySmallTruck) {
        this.temporaryCompanySmallTruck = temporaryCompanySmallTruck;
    }

    @DateTimeFormat(pattern = "MMM dd, yyyy")
    private LocalDate date;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "truck_id", nullable = false)
    @JsonBackReference
    private Truck truck;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "destination_id", nullable = true)
    @JsonBackReference
    private Destination destination;

    @Column(name = "total_destination")
    private String totalDestination;

    @Column(name = "total_km", nullable = true)
    private Double totalKm;

    private Double average;

    @Column(nullable = true)
    private String measurement;

    @Enumerated(EnumType.STRING)
    private RequestStatus requestStatus = RequestStatus.NONE;

    @Column(columnDefinition = "TEXT")
    private String requestNote;

    private boolean isRequested = false;

    private LocalDateTime approvedAt;
    private LocalDateTime rejectedAt;
    private LocalDateTime requestedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approved_by", nullable = true)
    private User approvedBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "rejected_by", nullable = true)
    private User rejectedBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "requested_by", nullable = true)
    private User requestedBy;

    @Column(name = "litre_quantity", nullable = true)
    private Double litreQuantity;

    @Column(name = "total_oils_change", nullable = true)
    private Double totalOilsChange;

    @Column(columnDefinition = "TEXT", name = "other_oils", nullable = true)
    private String otherOils;

    @Column(columnDefinition = "TEXT", nullable = true)
    private String note;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private User createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by")
    private User updatedBy;

    // -----------------------
    // New fields for status
    // -----------------------
    @Enumerated(EnumType.STRING)
    private Status status = Status.PENDING; // default to PENDING

    @Enumerated(EnumType.STRING)
    @Column(name = "revise_status", nullable = false)
    private ReviseStatus reviseStatus = ReviseStatus.PENDING;

    @Enumerated(EnumType.STRING)
    @Column(name = "duplicate_status", nullable = false)
    private DuplicateStatus duplicateStatus = DuplicateStatus.NONE;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "deducted_by")
    private User deductedBy;

    @Column(name = "deducted_at")
    private LocalDateTime deductedAt;

    @Column(name = "telegram_message_id")
    private Integer telegramMessageId;

    // when user back to pending after admin approved to pending
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pending_by")
    private User pendingBy;

    @Column(name = "pending_at")
    private LocalDateTime pendingAt;

    @Column(name = "created_at", updatable = false, nullable = false)
    @CreatedDate
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    @LastModifiedDate
    private LocalDateTime updatedAt;

    @Column(name = "deduction_date")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate deductionDate;

    @OneToOne(mappedBy = "companySmallTruck", cascade = jakarta.persistence.CascadeType.ALL,
            orphanRemoval = true, fetch = FetchType.LAZY)
    @JsonIgnore
    private SmallTruckInvoice smallTruckInvoice;

    public LocalDate getDeductionDate() { return deductionDate; }
    public void setDeductionDate(LocalDate value) { deductionDate = value; }
    public SmallTruckInvoice getSmallTruckInvoice() { return smallTruckInvoice; }
    public void setSmallTruckInvoice(SmallTruckInvoice value) { smallTruckInvoice = value; }

    // Constructors
    public CompanySmallTruck() {
    }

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

    public LocalDate getDate() {
        return date;
    }

    public void setDate(LocalDate date) {
        this.date = date;
    }

    public String getTotalDestination() {
        return totalDestination;
    }

    public void setTotalDestination(String totalDestination) {
        this.totalDestination = totalDestination;
    }

    public Double getTotalKm() {
        return totalKm;
    }

    public void setTotalKm(Double totalKm) {
        this.totalKm = totalKm;
    }

    public Double getAverage() {
        return average;
    }

    public void setAverage(Double average) {
        this.average = average;
    }

    public String getMeasurement() {
        return measurement;
    }

    public void setMeasurement(String measurement) {
        this.measurement = measurement;
    }

    public Double getLitreQuantity() {
        return litreQuantity;
    }

    public void setLitreQuantity(Double litreQuantity) {
        this.litreQuantity = litreQuantity;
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

    public Truck getTruck() {
        return truck;
    }

    public void setTruck(Truck truck) {
        this.truck = truck;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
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

    @Transient
    public String getTotalKmFormat() {
        if (totalKm != null)
            return String.format("%,.0f km", totalKm);
        return "0 Km";
    }

    @Transient
    public String getAverageFormat() {
        if (average != null)
            return String.format("%,.2f", average);
        return "0";
    }

    public Double getTotalOilsChange() {
        return totalOilsChange;
    }

    public void setTotalOilsChange(Double totalOilsChange) {
        this.totalOilsChange = totalOilsChange;
    }

    public String getOtherOils() {
        return otherOils;
    }

    public void setOtherOils(String otherOils) {
        this.otherOils = otherOils;
    }

    public Status getStatus() {
        return status;
    }

    public void setStatus(Status status) {
        this.status = status;
    }

    public ReviseStatus getReviseStatus() {
        return reviseStatus;
    }

    public void setReviseStatus(ReviseStatus reviseStatus) {
        this.reviseStatus = reviseStatus;
    }

    public DuplicateStatus getDuplicateStatus() {
        return duplicateStatus;
    }

    public void setDuplicateStatus(DuplicateStatus duplicateStatus) {
        this.duplicateStatus = duplicateStatus;
    }

    public User getDeductedBy() {
        return deductedBy;
    }

    public void setDeductedBy(User deductedBy) {
        this.deductedBy = deductedBy;
    }

    public LocalDateTime getDeductedAt() {
        return deductedAt;
    }

    public void setDeductedAt(LocalDateTime deductedAt) {
        this.deductedAt = deductedAt;
    }

    public Integer getTelegramMessageId() {
        return telegramMessageId;
    }

    public void setTelegramMessageId(Integer telegramMessageId) {
        this.telegramMessageId = telegramMessageId;
    }

    public User getPendingBy() {
        return pendingBy;
    }

    public void setPendingBy(User pendingBy) {
        this.pendingBy = pendingBy;
    }

    public LocalDateTime getPendingAt() {
        return pendingAt;
    }

    public void setPendingAt(LocalDateTime pendingAt) {
        this.pendingAt = pendingAt;
    }

    public RequestStatus getRequestStatus() {
        return requestStatus;
    }

    public void setRequestStatus(RequestStatus requestStatus) {
        this.requestStatus = requestStatus;
    }

    public String getRequestNote() {
        return requestNote;
    }

    public void setRequestNote(String requestNote) {
        this.requestNote = requestNote;
    }

    public boolean isRequested() {
        return isRequested;
    }

    public void setRequested(boolean isRequested) {
        this.isRequested = isRequested;
    }

    public LocalDateTime getApprovedAt() {
        return approvedAt;
    }

    public void setApprovedAt(LocalDateTime approvedAt) {
        this.approvedAt = approvedAt;
    }

    public LocalDateTime getRejectedAt() {
        return rejectedAt;
    }

    public void setRejectedAt(LocalDateTime rejectedAt) {
        this.rejectedAt = rejectedAt;
    }

    public User getApprovedBy() {
        return approvedBy;
    }

    public void setApprovedBy(User approvedBy) {
        this.approvedBy = approvedBy;
    }

    public User getRejectedBy() {
        return rejectedBy;
    }

    public void setRejectedBy(User rejectedBy) {
        this.rejectedBy = rejectedBy;
    }

    public LocalDateTime getRequestedAt() {
        return requestedAt;
    }

    public void setRequestedAt(LocalDateTime requestedAt) {
        this.requestedAt = requestedAt;
    }

    public User getRequestedBy() {
        return requestedBy;
    }

    public void setRequestedBy(User requestedBy) {
        this.requestedBy = requestedBy;
    }

    private String formatLitre(Number value) {
        return String.format("%,.0f L", value == null ? 0 : value.doubleValue());
    }

    @Transient
    public String getLitreQuantityFormat() {
        return formatLitre(litreQuantity);
    }

    @Transient
    public String getTotalOilsChangeFormat() {
        return formatLitre(totalOilsChange);
    }

    public Destination getDestination() {
        return destination;
    }

    public void setDestination(Destination destination) {
        this.destination = destination;
    }

}
