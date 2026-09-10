package sv.timdev.dto;

import java.time.LocalDateTime;
import sv.timdev.entity.TruckRevisionHistory;

public record TruckRevisionHistoryDTO(Long id, String previousDestination, Double previousTotalKm,
        String totalDestination, Double totalKm, Long revisedById, String revisedBy, LocalDateTime revisedAt) {
    public static TruckRevisionHistoryDTO from(TruckRevisionHistory history) {
        return new TruckRevisionHistoryDTO(history.getId(), history.getPreviousDestination(),
                history.getPreviousTotalKm(), history.getTotalDestination(), history.getTotalKm(),
                history.getRevisedById(), history.getRevisedBy(), history.getRevisedAt());
    }
}
