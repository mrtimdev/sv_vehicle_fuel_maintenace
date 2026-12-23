package sv.timdev.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor
public class FuelDistanceDelivery {
    @Id
    private String recordKey;
    private String plate;
    private LocalDate tripDate;
    private double km;
    private Long distanceId;
    // A withheld import has no remote distance or attempt. Track which trip counts instead.
    @jakarta.persistence.Column(length = 64)
    private String duplicateOf;

    public static FuelDistanceDelivery duplicate(String key, String plate, LocalDate date, double km, String owner) {
        var row = new FuelDistanceDelivery(key, plate, date, km, null);
        row.duplicateOf = owner;
        row.lastAttemptAt = null;
        return row;
    }

    // Historical receipts still prevent duplicate posting, but have no display status.
    private LocalDateTime lastAttemptAt;

    public FuelDistanceDelivery(String recordKey, String plate, LocalDate tripDate, double km, Long distanceId) {
        this.recordKey = recordKey;
        this.plate = plate;
        this.tripDate = tripDate;
        this.km = km;
        this.distanceId = distanceId;
        this.lastAttemptAt = LocalDateTime.now();
    }
}
