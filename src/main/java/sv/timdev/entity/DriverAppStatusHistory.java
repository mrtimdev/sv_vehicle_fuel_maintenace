package sv.timdev.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;
import sv.timdev.enums.DriverAppStatus;

@Entity
@Table(name = "driver_app_status_history", indexes = @Index(name = "idx_driver_app_history", columnList = "blocking_id,id"))
@Getter @Setter
public class DriverAppStatusHistory {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(optional = false)
    @JoinColumn(name = "blocking_id", nullable = false)
    private DriverAppBlocking blocking;
    @Enumerated(EnumType.STRING) @Column(length = 20) private DriverAppStatus fromStatus;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) private DriverAppStatus toStatus;
    @Column(nullable = false, length = 1000) private String reason;
    @Column(nullable = false) private String changedBy;
    @Column(nullable = false) private LocalDateTime changedAt;
}
