package sv.timdev.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import sv.timdev.enums.FuelLoanStatus;

public record FuelLoanUsageViewDTO(Long loanId, String licensePlate, LocalDate date,
        BigDecimal quantity, BigDecimal balance, BigDecimal totalUsed, FuelLoanStatus status,
        boolean deleteBlocked, List<Usage> usages) {
    public record Usage(Long companyTruckId, String licensePlate, LocalDate date, String destination,
            Status companyTruckStatus, BigDecimal quantity, String createdBy, LocalDateTime createdAt) {}
}
