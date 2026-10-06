package sv.timdev.entity;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.envers.Audited;
import sv.timdev.enums.FuelShiftStatus;
@Entity @Audited @Table(name="fuel_shifts") @Getter @Setter
public class FuelShift {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @Column(nullable=false, unique=true) private String shiftNo;
    // Legacy station slot retained for existing data. New shifts use per-cabinet leases.
    @Column(unique=true) private Integer activeSlot;
    @ManyToOne(fetch=FetchType.LAZY, optional=false) private User operator;
    @Enumerated(EnumType.STRING) @Column(nullable=false) private FuelShiftStatus status;
    @Column(nullable=false) private LocalDateTime openedAt;
    private LocalDateTime closedAt;
    private LocalDateTime verifiedAt;
    @ManyToOne(fetch=FetchType.LAZY) private User closedBy;
    @ManyToOne(fetch=FetchType.LAZY) private User verifiedBy;
    @Column(nullable=false) private LocalDateTime createdAt;
    @Column(nullable=false) private String createdBy;
    private LocalDateTime updatedAt;
    private String updatedBy;
    private LocalDateTime deletedAt;
    private String deletedBy;
    @Transient public boolean isDeleted() { return deletedAt != null; }
    private String previousShiftNo;
    @Column(name="cabinet_1_total", precision=19, scale=3) private BigDecimal cabinet1Total;
    @Column(name="cabinet_2_total", precision=19, scale=3) private BigDecimal cabinet2Total;
    @Column(precision=19, scale=3) private BigDecimal grandTotal;
    @OneToMany(mappedBy="shift", cascade=CascadeType.ALL) @OrderBy("cabinetNo ASC, meterNo ASC")
    private List<FuelShiftMeter> meters = new ArrayList<>();
    @Transient public long getPhotoCount() { return meters.stream().mapToLong(m -> (m.getOpeningPhotoKey()==null?0:1)+(m.getClosingPhotoKey()==null?0:1)).sum(); }
    @Transient public List<Integer> getCabinetNos() { return meters.stream().map(FuelShiftMeter::getCabinetNo).distinct().sorted().toList(); }
    @Transient public BigDecimal cabinetTotal(int cabinet) {
        if(status==FuelShiftStatus.OPEN) return null;
        return meters.stream().filter(m -> m.getCabinetNo()==cabinet).map(FuelShiftMeter::getUsage).filter(java.util.Objects::nonNull).reduce(BigDecimal.ZERO,BigDecimal::add);
    }
    @Transient public String cabinetName(int cabinet) {
        return meters.stream().filter(m -> m.getCabinetNo()==cabinet).map(FuelShiftMeter::getCabinetName).filter(java.util.Objects::nonNull).findFirst().orElse(null);
    }
}
