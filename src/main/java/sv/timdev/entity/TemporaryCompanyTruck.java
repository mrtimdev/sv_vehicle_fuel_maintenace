package sv.timdev.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.hibernate.envers.Audited;
import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import sv.timdev.dto.Measurement;
import sv.timdev.dto.Status;

/** Independent fuel entries: no dated destination or approval workflow. */
@Entity
@Table(name = "temporary_company_trucks")
@Audited
@Getter
@Setter
public class TemporaryCompanyTruck {
    @jakarta.persistence.Column(name = "deduction_date", nullable = false)
    private java.time.LocalDate deductionDate;
    public java.time.LocalDate getDeductionDate() { return deductionDate; }
    public void setDeductionDate(java.time.LocalDate value) { deductionDate = value; }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private LocalDate date;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "truck_id", nullable = false)
    private Truck truck;

    @Column(name = "total_destination", nullable = false, columnDefinition = "TEXT")
    private String totalDestination;

    @Column(name = "total_km")
    private Double totalKm;

    private Double average;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Measurement measurement;

    @Column(name = "litre_quantity", nullable = false)
    private Double litreQuantity;

    @Column(name = "total_oils_change")
    private Double totalOilsChange;

    @Column(name = "other_oils", columnDefinition = "TEXT")
    private String otherOils;

    @Column(columnDefinition = "TEXT")
    private String note;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, columnDefinition = "varchar(20) default 'PENDING'")
    private Status status = Status.PENDING;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "company_truck_id", unique = true,
            foreignKey = @ForeignKey(name = "fk_temporary_company_truck_company"))
    @JsonIgnore
    private CompanyTruck companyTruck;

    public void setCompanyTruck(CompanyTruck companyTruck) {
        if (this.companyTruck != null) {
            this.companyTruck.setTemporaryCompanyTruck(null);
        }
        this.companyTruck = companyTruck;
        if (companyTruck != null) {
            companyTruck.setTemporaryCompanyTruck(this);
        }
    }

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by", updatable = false)
    private User createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by")
    private User updatedBy;

    @Column(name = "created_at", updatable = false, nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
