package sv.timdev.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import lombok.Getter;
import lombok.Setter;
import sv.timdev.enums.TruckSize;

/** A truck arrival reported before a fuel record exists. */
@Entity
@Getter @Setter
@Table(name = "truck_no_fule_recored", indexes = {
    @Index(name = "arrival_truck_fleet", columnList = "truck_id,fleet,id"),
    @Index(name = "arrival_time", columnList = "arrived_at")
})
public class TruckNoFuleRecored extends AuditableUser {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "truck_id", nullable = false)
    private Truck truck;

    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 8)
    private TruckSize fleet;

    @Column(name = "arrived_at", nullable = false)
    private LocalDateTime arrivedAt;

    @Column(nullable = false, length = 240)
    private String heading;

    private LocalDateTime notifiedAt;
    // Keep the original notification and reply target intact, including pre-existing arrivals.
    @ElementCollection
    @CollectionTable(name = "truck_arrival_reminders", joinColumns = @JoinColumn(name = "arrival_id"))
    @OrderColumn(name = "reminder_index")
    @Column(name = "sent_at", nullable = false)
    @org.hibernate.annotations.BatchSize(size = 50)
    private List<LocalDateTime> reminderTimes = new ArrayList<>();

    // One-based Telegram sequence, including the first notification. Legacy entries may be missing.
    @ElementCollection
    @CollectionTable(name = "truck_arrival_senders", joinColumns = @JoinColumn(name = "arrival_id"))
    @MapKeyColumn(name = "notification_number")
    @Column(name = "sender_username", nullable = false)
    @org.hibernate.annotations.BatchSize(size = 50)
    private Map<Integer, String> notificationSenders = new HashMap<>();

    public List<LocalDateTime> notificationTimes() {
        if (notifiedAt == null) return List.of();
        var times = new ArrayList<LocalDateTime>();
        times.add(notifiedAt);
        times.addAll(reminderTimes);
        return List.copyOf(times);
    }

    private Long telegramMessageId;
    private Long latestReminderMessageId;
    private String telegramChatId;
    private Long destinationReplyId;
    private Long fuelReplyId;
    private Long deductionReplyId;
}
