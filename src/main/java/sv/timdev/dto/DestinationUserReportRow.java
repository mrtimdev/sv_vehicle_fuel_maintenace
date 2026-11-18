package sv.timdev.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Read-only projection: no user entities, credentials, or invoice verification graphs. */
public record DestinationUserReportRow(Long id, LocalDate date, String truck, Double distance, Status status,
        String code, String destination, Integer khb, Integer generalCargo, Integer blSoNo, Integer eirOut,
        Integer eirIn, Integer deliveryNote, Integer receipt, Integer other, Integer total, String note, LocalDateTime createdAt,
        String createdBy) {
    public DestinationUserReportRow {
        if (total == null) total = value(khb)+value(generalCargo)+value(blSoNo)+value(eirOut)+value(eirIn)+value(deliveryNote)+value(receipt)+value(other);
        if (createdBy != null) createdBy = createdBy.isBlank() ? null : createdBy.trim();
    }
    private static int value(Integer value) { return value == null ? 0 : value; }
}
