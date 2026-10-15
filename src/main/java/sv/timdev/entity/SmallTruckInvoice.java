package sv.timdev.entity;

import java.util.List;

import jakarta.persistence.*;
import org.hibernate.envers.Audited;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@Entity
@Audited
@EntityListeners(AuditingEntityListener.class)
@Table(name = "small_truck_invoices")
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class SmallTruckInvoice extends AuditableUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "company_small_truck_id", nullable = false, unique = true)
    @JsonBackReference
    private CompanySmallTruck companySmallTruck;

    @Column(name = "khb")
    private Integer khb;

    @Column(name = "coke")
    private Integer coke;

    @Column(name = "fsmcg")
    private Integer fsmcg;

    @Column(name = "other_ticket")
    private Integer other;

    @Column(name = "total")
    private Integer total;

    @OneToOne(mappedBy = "invoice", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    private SmallTruckInvoicesVerify verify;

    @Transient
    public List<String> getPositiveFields() {
        return List.of("khb", "coke", "fsmcg", "other")
                .stream().filter(field -> getFieldQuantity(field) > 0).toList();
    }

    @Transient
    public int getRequiredVerificationCount() {
        return getRequiredFields().size();
    }

    @Transient
    public boolean isCustomReasonRequired() { return getFieldQuantity("other") <= 0; }

    @Transient
    public List<String> getRequiredFields() {
        var fields = new java.util.ArrayList<>(getPositiveFields());
        if (isCustomReasonRequired()) fields.add("other");
        return fields;
    }

    public int getFieldQuantity(String field) {
        Integer quantity = switch (field) {
            case "khb" -> khb;
            case "coke" -> coke;
            case "fsmcg" -> fsmcg;
            case "other" -> other;
            default -> null;
        };
        return quantity == null ? 0 : quantity;
    }

    public int calculateTotal() {
        int sum = 0;
        if (khb != null) sum += khb;
        if (coke != null) sum += coke;
        if (fsmcg != null) sum += fsmcg;
        if (other != null) sum += other;
        return sum;
    }

    @PrePersist
    @PreUpdate
    public void syncTotal() {
        if (total == null || total == 0) {
            int calculated = calculateTotal();
            if (calculated > 0) {
                total = calculated;
            }
        }
    }

    // Getters and Setters

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public CompanySmallTruck getCompanySmallTruck() { return companySmallTruck; }
    public void setCompanySmallTruck(CompanySmallTruck companySmallTruck) { this.companySmallTruck = companySmallTruck; }

    public Integer getKhb() { return khb; }
    public void setKhb(Integer khb) { this.khb = khb; }

    public Integer getCoke() { return coke; }
    public void setCoke(Integer coke) { this.coke = coke; }

    public Integer getFsmcg() { return fsmcg; }
    public void setFsmcg(Integer fsmcg) { this.fsmcg = fsmcg; }

    public Integer getOther() { return other; }
    public void setOther(Integer other) { this.other = other; }

    public Integer getTotal() { return total; }
    public void setTotal(Integer total) { this.total = total; }

    public SmallTruckInvoicesVerify getVerify() { return verify; }
    public void setVerify(SmallTruckInvoicesVerify verify) { this.verify = verify; }
}
