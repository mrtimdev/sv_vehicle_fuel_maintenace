package sv.timdev.entity;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.envers.Audited;
@Entity @Audited @Table(name="fuel_shift_meters", uniqueConstraints=@UniqueConstraint(columnNames={"shift_id","cabinet_no","meter_no"})) @Getter @Setter
public class FuelShiftMeter {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="shift_id") private FuelShift shift;
    @Column(name="cabinet_no", nullable=false) private int cabinetNo;
    @Column(name="meter_no", nullable=false) private int meterNo;
    @Column(nullable=false, precision=19, scale=3) private BigDecimal startReading;
    @Column(precision=19, scale=3) private BigDecimal currentReading;
    @Column(name="usage_quantity", precision=19, scale=3) private BigDecimal usage;
    @Column(precision=19, scale=3) private BigDecimal carriedReading;
    @Column(length=36) private String openingPhotoKey;
    private String openingPhotoName;
    @Column(length=36) private String closingPhotoKey;
    private String closingPhotoName;
    private String previousShiftNo;
    @Column(length=120) private String cabinetName;
    @Column(nullable=false) private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
