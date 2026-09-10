package sv.timdev.dto;

import java.time.LocalDate;

public record TruckRevisionItemDTO(
                Long id,
                String truckType,
                LocalDate date,
                Long truckId,
                String licensePlate,
                String totalDestination,
                Double totalKm,
                Double average,
                String measurement,
                Double litreQuantity,
                Double totalOilsChange,
                String otherOils,
                String note,
                String reviseStatus,
                String duplicateStatus,
                int groupSize, java.util.List<TruckRevisionHistoryDTO> histories, String status) {
}
