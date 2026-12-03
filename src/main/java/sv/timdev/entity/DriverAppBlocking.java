package sv.timdev.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDate;
import java.time.LocalDateTime;
import sv.timdev.enums.DriverAppStatus;

@Entity
@Table(name = "driver_app_blocking")
@Getter @Setter
public class DriverAppBlocking {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Version private Long version;
    @ManyToOne(optional = false)
    @JoinColumn(name = "truck_id", nullable = false, unique = true)
    private Truck truck;
    @Column(nullable = false) private LocalDate date;
    @Column(nullable = false, length = 1000) private String reason;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DriverAppStatus driverAppStatus = DriverAppStatus.BLOCKED;
    public enum BlockSource { API, FUEL_SYSTEM }
    @Enumerated(EnumType.STRING)
    @Column(name = "block_source", length = 20)
    private BlockSource blockSource;
    @Column(nullable = false, updatable = false) private LocalDateTime createdAt;
    @Column(nullable = false) private LocalDateTime updatedAt;
}
