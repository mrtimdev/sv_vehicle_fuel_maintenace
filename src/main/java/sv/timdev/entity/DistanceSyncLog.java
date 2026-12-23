package sv.timdev.entity;

import java.time.LocalDateTime;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor
public class DistanceSyncLog {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private LocalDateTime loggedAt;
    private String recordKey;
    private String plate;
    private String issue;

    public DistanceSyncLog(String recordKey, String plate, String issue) {
        this.loggedAt = LocalDateTime.now();
        this.recordKey = recordKey;
        this.plate = plate;
        this.issue = issue;
    }
}
