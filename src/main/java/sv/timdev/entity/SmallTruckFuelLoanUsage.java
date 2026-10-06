package sv.timdev.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.persistence.*;
import org.hibernate.envers.Audited;

@Entity
@Audited
@Table(name = "small_truck_fuel_loan_usages", indexes = {
        @Index(name = "idx_small_fuel_loan_usage_loan", columnList = "fuel_loan_id"),
        @Index(name = "idx_small_fuel_loan_usage_company_truck", columnList = "company_small_truck_id")
})
public class SmallTruckFuelLoanUsage {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fuel_loan_id", nullable = false)
    private FuelLoan fuelLoan;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "company_small_truck_id", nullable = false)
    private CompanySmallTruck companySmallTruck;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal quantity;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private String createdBy;

    protected SmallTruckFuelLoanUsage() {}

    public SmallTruckFuelLoanUsage(FuelLoan loan, CompanySmallTruck record, BigDecimal quantity, String username) {
        this.fuelLoan = loan;
        this.companySmallTruck = record;
        this.quantity = quantity;
        this.createdAt = LocalDateTime.now();
        this.createdBy = username;
    }

    public Long getId() { return id; }
    public FuelLoan getFuelLoan() { return fuelLoan; }
    public CompanySmallTruck getCompanySmallTruck() { return companySmallTruck; }
    public BigDecimal getQuantity() { return quantity; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public String getCreatedBy() { return createdBy; }
}
