package sv.timdev.entity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
@Entity @Table(name="fuel_shift_stations") @Getter @Setter
public class FuelShiftStation {
    @Id private Long id = 1L;
    @Column(nullable=false) private long sequenceNumber;
    @Column(name="cabinet_assignments_initialized", nullable=false) private boolean cabinetAssignmentsInitialized;
}
