package sv.timdev.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sv.timdev.dto.FuelShiftDetailReport;
import sv.timdev.dto.FuelShiftDetailReport.*;
import sv.timdev.entity.User;
import sv.timdev.repository.*;

@Service @RequiredArgsConstructor
public class FuelShiftDetailReportService {
    private final FuelShiftService shifts;
    private final CompanyTruckRepository trucks;
    private final CompanySmallTruckRepository smallTrucks;
    private final FuelLoanService loans;

    @Transactional(readOnly = true)
    public FuelShiftDetailReport details(Long id, User admin) {
        var shift = shifts.details(id, admin);
        var company = trucks.findByFuelShift_IdOrderByIdAsc(id);
        var small = smallTrucks.findByFuelShift_IdOrderByIdAsc(id);
        var companyBalances = loans.companyTruckBalances(company);
        var smallBalances = loans.companySmallTruckBalances(small);
        var companyRows = company.stream().map(record -> {
            var balance = companyBalances.get(record.getId());
            return new Row(record.getId(), record.getDate(), record.getTruck().getLicensePlate(), record.getStatus(),
                    fuel(record.getTotalOilsChange()), balance.loanQuantity(), balance.remainingQuantity(),
                    record.getDestination() == null ? null : record.getDestination().getName(), record.getTotalKm(), record.getNote());
        }).toList();
        var smallRows = small.stream().map(record -> {
            var balance = smallBalances.get(record.getId());
            return new Row(record.getId(), record.getDate(), record.getTruck().getLicensePlate(), record.getStatus(),
                    fuel(record.getTotalOilsChange()), balance.loanQuantity(), balance.remainingQuantity(),
                    record.getDestination() == null ? null : record.getDestination().getName(), record.getTotalKm(), record.getNote());
        }).toList();
        return new FuelShiftDetailReport(shift, Group.from(companyRows), Group.from(smallRows));
    }
    private BigDecimal fuel(Double value) {
        return value != null && Double.isFinite(value) ? BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO;
    }
}
