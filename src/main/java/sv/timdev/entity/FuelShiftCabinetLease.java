package sv.timdev.entity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
@Entity @Table(name="fuel_shift_cabinet_leases") @Getter @Setter
public class FuelShiftCabinetLease {
    @Id private Integer cabinetNo;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="active_shift_id") private FuelShift activeShift;
}
