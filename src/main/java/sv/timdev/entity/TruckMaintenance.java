package sv.timdev.entity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDate;
import java.math.BigDecimal;
import sv.timdev.enums.TruckMaintenanceStatus;
@Entity @Table(name="truck_maintenance") @Getter @Setter
public class TruckMaintenance {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @Version private Long version;
 @Column(name="duplicate_key",nullable=false,length=64)
 private String duplicateKey;
 @PreUpdate
 public void refreshDuplicateKey() { duplicateKey=sv.timdev.util.TruckMaintenanceDuplicateKey.of(this); }
 @Enumerated(EnumType.STRING) @Column(name="maintenance_type",nullable=false,length=30)
 private sv.timdev.enums.TruckMaintenanceType maintenanceType=sv.timdev.enums.TruckMaintenanceType.GREASING;
 @org.springframework.format.annotation.DateTimeFormat(iso=org.springframework.format.annotation.DateTimeFormat.ISO.DATE)
 @Column(nullable=false) private LocalDate requestDate;
 @ManyToOne(optional=false)
 @JoinColumn(name="truck_id",nullable=false,foreignKey=@ForeignKey(name="fk_maintenance_truck"))
 private Truck truck;
 private String model;
 @Column(name="vehicle_year") private Integer year;
 private String department;
 @Column(precision=16,scale=3,nullable=false) private BigDecimal intervalKm;
 @Column(precision=16,scale=3,nullable=false) private BigDecimal currentKm;
 @org.springframework.format.annotation.DateTimeFormat(iso=org.springframework.format.annotation.DateTimeFormat.ISO.DATE)
 private LocalDate lastChangeDate;
 @Column(precision=16,scale=3,nullable=false) private BigDecimal lastChangeKm;
 @Column(precision=16,scale=3,nullable=false) private BigDecimal nextRange;
 @Enumerated(EnumType.STRING) @Column(nullable=false) private TruckMaintenanceStatus status=TruckMaintenanceStatus.CLOSED;
 @Column(length=1000) private String openingReason;
 private LocalDate openedDate;
 private java.time.LocalDateTime changedAt;
 @ManyToOne
 @JoinColumn(name="created_by_id",updatable=false,foreignKey=@ForeignKey(name="fk_maintenance_created_by"))
 private User createdBy;
 @Column(updatable=false)
 private java.time.LocalDateTime createdAt;
 @PrePersist
 private void initializeCreatedAt() {refreshDuplicateKey();if(createdAt==null) createdAt=java.time.LocalDateTime.now(java.time.ZoneId.of("Asia/Phnom_Penh"));}
 @ManyToOne
 @JoinColumn(name="opened_by_id",foreignKey=@ForeignKey(name="fk_maintenance_opened_by"))
 private User openedBy;
 private Long telegramSettingId;
 private String telegramChatId;
 private Integer telegramMessageId;
 public BigDecimal getKmBalance() { return nextRange.subtract(currentKm); }
}
