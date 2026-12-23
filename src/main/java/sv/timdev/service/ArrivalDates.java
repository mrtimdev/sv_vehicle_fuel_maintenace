package sv.timdev.service;

import java.time.LocalDate;
import java.time.LocalDateTime;

// Arrival and activity timestamps are stored in local Phnom Penh time.
public record ArrivalDates(
        LocalDate fromDate, LocalDate toDate) {
    public static final ArrivalDates ALL = new ArrivalDates(null,null);

    public boolean reversed() {
        return fromDate != null && toDate != null && fromDate.isAfter(toDate);
    }

    public LocalDateTime start() { return fromDate == null ? null : fromDate.atStartOfDay(); }
    public LocalDateTime end() { return toDate == null ? null : toDate.plusDays(1).atStartOfDay(); }
}
