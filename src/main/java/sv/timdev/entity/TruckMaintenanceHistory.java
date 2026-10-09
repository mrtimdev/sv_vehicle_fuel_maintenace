package sv.timdev.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import sv.timdev.enums.TruckMaintenanceType;

@Entity
@Table(name = "truck_maintenance_history", uniqueConstraints = {
        @UniqueConstraint(name = "uq_maintenance_history_record", columnNames = "truck_maintenance_id"),
        @UniqueConstraint(name = "uq_maintenance_history_active_type", columnNames = { "active_truck_id",
                "maintenance_type" })
})
@Getter
@Setter
public class TruckMaintenanceHistory {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(optional = false)
    @JoinColumn(name = "truck_maintenance_id", nullable = false, foreignKey = @ForeignKey(name = "fk_history_maintenance"))
    private TruckMaintenance truckMaintenance;
    @ManyToOne(optional = false)
    @JoinColumn(name = "truck_id", nullable = false, foreignKey = @ForeignKey(name = "fk_history_truck"))
    private Truck truck;
    @Enumerated(EnumType.STRING)
    @Column(name = "maintenance_type", nullable = false, length = 30)
    private TruckMaintenanceType maintenanceType;
    @Column(nullable = false)
    private boolean active = true;
    @Column(name="garage_arrived_at")
    private java.time.LocalDateTime garageArrivedAt;
    @org.hibernate.annotations.GeneratedColumn("case when active then truck_id else null end")
    @Column(name = "active_truck_id", insertable = false, updatable = false)
    private Long activeTruckId;
}
