package sv.timdev.entity;

import jakarta.persistence.*;
import org.hibernate.envers.Audited;
import com.fasterxml.jackson.annotation.JsonBackReference;
import lombok.Getter;
import lombok.Setter;

@Entity
@Audited
@Getter
@Setter
@Table(name = "temporary_small_truck_invoices")
public class TemporarySmallTruckInvoice extends AuditableUser {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "temporary_company_small_truck_id", nullable = false, unique = true)
    @JsonBackReference
    private TemporaryCompanySmallTruck temporaryCompanySmallTruck;

    @Column(name = "khb")
    private Integer khb;

    @Column(name = "coke")
    private Integer coke;

    @Column(name = "fsmcg")
    private Integer fsmcg;

    @Column(name = "other_ticket")
    private Integer other;

    public int getTotal() {
        return (khb == null ? 0 : khb) + (coke == null ? 0 : coke)
                + (fsmcg == null ? 0 : fsmcg) + (other == null ? 0 : other);
    }
}
