package sv.timdev.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.hibernate.envers.Audited;
import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import sv.timdev.dto.Status;

/** Independent fuel entries: no dated destination or approval workflow. */
@Entity
@Table(name = "temporary_company_small_trucks")
@Audited
@Getter
@Setter
public class TemporaryCompanySmallTruck {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private LocalDate date;

    @Column(name = "deduction_date", nullable = false)
    private LocalDate deductionDate;

    @OneToOne(mappedBy = "temporaryCompanySmallTruck", cascade = CascadeType.ALL, orphanRemoval = true)
    private TemporarySmallTruckInvoice invoice;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "truck_id", nullable = false)
    private Truck truck;

    @Column(name = "total_destination", nullable = false, columnDefinition = "TEXT")
    private String totalDestination;

    @Column(name = "total_km")
    private Double totalKm;

    private String measurement;

    @Column(name = "litre_quantity")
    private Double litreQuantity;

    @Column(name = "total_oils_change", nullable = false)
    private Double totalOilsChange;

    @Column(columnDefinition = "TEXT")
    private String note;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, columnDefinition = "varchar(20) default 'PENDING'")
    private Status status = Status.PENDING;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "company_small_truck_id", unique = true,
            foreignKey = @ForeignKey(name = "fk_temporary_company_small_truck_company"))
    @JsonIgnore
    private CompanySmallTruck companySmallTruck;

    public void setCompanySmallTruck(CompanySmallTruck companySmallTruck) {
        if (this.companySmallTruck != null) {
            this.companySmallTruck.setTemporaryCompanySmallTruck(null);
        }
        this.companySmallTruck = companySmallTruck;
        if (companySmallTruck != null) {
            companySmallTruck.setTemporaryCompanySmallTruck(this);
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
