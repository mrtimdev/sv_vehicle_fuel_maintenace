package sv.timdev.entity;

import java.time.LocalDateTime;
import jakarta.persistence.*;

@Entity
@Table(name = "truck_revision_histories", indexes = @Index(name = "idx_revision_history_record", columnList = "truckType,recordId"))
public class TruckRevisionHistory {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(updatable = false)
    private String truckType;
    @Column(updatable = false)
    private Long recordId;
    @Column(updatable = false, columnDefinition = "TEXT")
    private String previousDestination;
    @Column(updatable = false)
    private Double previousTotalKm;
    @Column(updatable = false, columnDefinition = "TEXT")
    private String totalDestination;
    @Column(updatable = false)
    private Double totalKm;
    @Column(updatable = false)
    private Long revisedById;
    @Column(updatable = false)
    private String revisedBy;
    @Column(updatable = false)
    private LocalDateTime revisedAt;

    protected TruckRevisionHistory() {}

    public TruckRevisionHistory(String truckType, Long recordId, String previousDestination, Double previousTotalKm, String totalDestination, Double totalKm, Long revisedById, String revisedBy, LocalDateTime revisedAt) {
        this.truckType = truckType;
        this.recordId = recordId;
        this.previousDestination = previousDestination;
        this.previousTotalKm = previousTotalKm;
        this.totalDestination = totalDestination;
        this.totalKm = totalKm;
        this.revisedById = revisedById;
        this.revisedBy = revisedBy;
        this.revisedAt = revisedAt;
    }

    public Long getId() { return id; }
    public String getTruckType() { return truckType; }
    public Long getRecordId() { return recordId; }
    public String getPreviousDestination() { return previousDestination; }
    public Double getPreviousTotalKm() { return previousTotalKm; }
    public String getTotalDestination() { return totalDestination; }
    public Double getTotalKm() { return totalKm; }
    public Long getRevisedById() { return revisedById; }
    public String getRevisedBy() { return revisedBy; }
    public LocalDateTime getRevisedAt() { return revisedAt; }
}
