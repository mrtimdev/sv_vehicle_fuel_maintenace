package sv.timdev.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record DuplicateDataPage(List<Group> groups, long totalGroups, long totalRecords, int page, int size, int totalPages) {
    public record Group(Long truckId, String licensePlate, LocalDate date, String route, List<Row> records) {}
    public record Row(Long id, LocalDate date, LocalDate deductionDate, String destination,
            Double totalKm, Double fuel, String status, String checkStatus, String clearStatus, String clearSource,
            String checkedBy, LocalDateTime checkedAt, String clearedBy, LocalDateTime clearedAt) {}
}
