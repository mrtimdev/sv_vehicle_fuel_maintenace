package sv.timdev.entity;

import jakarta.persistence.*;
import org.hibernate.envers.Audited;
import sv.timdev.enums.FuelLoanStatus;

@Entity
@Audited
@Table(name = "fuel_loans")
public class FuelLoan {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Version
    @Column(nullable = false, columnDefinition = "bigint default 0")
    private Long version;
    @Column(nullable = false)
    private java.time.LocalDate date;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "truck_id", nullable = false)
    private Truck truck;
    @Column(precision = 12, scale = 2)
    private java.math.BigDecimal quantity;
    @Column(precision = 12, scale = 2)
    private java.math.BigDecimal balance;
    @Enumerated(EnumType.STRING)
    private FuelLoanStatus status = FuelLoanStatus.PENDING;
    @Column(nullable = false)
    private java.time.LocalDateTime createdAt;
    @Column(nullable = false)
    private String createdBy;
    @Column(nullable = false)
    private String source;

    public java.math.BigDecimal getQuantity() {
        return quantity;
    }

    public void setQuantity(java.math.BigDecimal quantity) {
        this.quantity = quantity;
    }

    public java.math.BigDecimal getBalance() {
        return balance == null ? quantity : balance;
    }

    public void setBalance(java.math.BigDecimal balance) {
        this.balance = balance;
    }

    public FuelLoanStatus getStatus() {
        return status;
    }

    public void setStatus(FuelLoanStatus status) {
        this.status = status;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public java.time.LocalDate getDate() {
        return date;
    }

    public void setDate(java.time.LocalDate date) {
        this.date = date;
    }

    public Truck getTruck() {
        return truck;
    }

    public void setTruck(Truck truck) {
        this.truck = truck;
    }

    public java.time.LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(java.time.LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }
}
