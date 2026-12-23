package sv.timdev.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import org.hibernate.annotations.Immutable;

/** Scalar snapshots intentionally survive deletion of the source record. */
@Entity
@Immutable
@Getter
@Table(name="truck_activity", indexes={
    @Index(name="activity_truck_time",columnList="truck_id,event_time"),
    @Index(name="activity_previous_time",columnList="previous_truck_id,event_time"),
    @Index(name="activity_source_row",columnList="source_type,record_id")
})
public class TruckActivity {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
    private Long id;
    @Column(name="source_type",nullable=false,length=16)
    private String source;
    @Column(name="record_id",nullable=false)
    private Long recordId;
    @Column(name="truck_id")
    private Long truckId;
    @Column(name="previous_truck_id")
    private Long previousTruckId;
    private String plate;
    private String previousPlate;
    @Column(name="event_time",nullable=false)
    private LocalDateTime time;
    @Column(name="event_action",nullable=false,length=16)
    private String action;
    private String actor;
    @Column(columnDefinition="TEXT")
    private String description;
    private String status;
}
