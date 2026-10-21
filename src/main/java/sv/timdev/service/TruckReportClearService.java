package sv.timdev.service;

import java.time.LocalDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sv.timdev.dto.Status;
import sv.timdev.entity.User;
import sv.timdev.enums.ClearStatus;
import sv.timdev.repository.CompanyTruckRepository;
import sv.timdev.repository.CompanySmallTruckRepository;
import sv.timdev.repository.TruckRepository;

@Service
public class TruckReportClearService {
    private final CompanyTruckRepository big;
    private final CompanySmallTruckRepository small;
    private final TruckRepository trucks;
    private final FuelLoanService loans;
    private final TruckMaintenanceOperationGate gate;

    public TruckReportClearService(CompanyTruckRepository big, CompanySmallTruckRepository small,
            TruckRepository trucks, FuelLoanService loans, TruckMaintenanceOperationGate gate) {
        this.big = big; this.small = small; this.trucks = trucks; this.loans = loans; this.gate = gate;
    }

    @Transactional
    public void clearBig(Long id, User user) {
        // Use the same truck lock as fuel-loan allocation before reading the balance.
        Long truckId = big.findGarageArrivalTruckId(id).orElseThrow(() -> new IllegalArgumentException("Record not found."));
        trucks.lockForFuelLoanCalculation(List.of(truckId));
        var record = big.findById(id).orElseThrow(() -> new IllegalArgumentException("Record not found."));
        if (record.getClearStatus() == ClearStatus.CLEARED) return;
        requireMaintenanceOpen(truckId);
        var invoice = record.getDestination() == null ? null : record.getDestination().getInvoice();
        if (invoice != null && (invoice.getVerify() == null || !invoice.getVerify().isAllActioned()))
            throw new IllegalArgumentException("Complete invoice verification before clearing this record.");
        var balance = loans.companyTruckBalances(List.of(record)).get(id);
        requireClearable(record.getStatus(), balance != null && balance.isDepleted());
        record.setClearStatus(ClearStatus.CLEARED); record.setClearSource(sv.timdev.enums.ClearSource.FUEL_DEDUCTION); record.setClearedBy(user); record.setClearedAt(LocalDateTime.now());
        big.save(record);
        loans.calculateForTruck(truckId, user.getUsername());
    }

    @Transactional
    public void clearSmall(Long id, User user) {
        Long truckId = small.findGarageArrivalTruckId(id).orElseThrow(() -> new IllegalArgumentException("Record not found."));
        trucks.lockForFuelLoanCalculation(List.of(truckId));
        var record = small.findById(id).orElseThrow(() -> new IllegalArgumentException("Record not found."));
        if (record.getClearStatus() == ClearStatus.CLEARED) return;
        requireMaintenanceOpen(truckId);
        var invoice = record.getSmallTruckInvoice();
        if (invoice != null && (invoice.getVerify() == null || !invoice.getVerify().isAllActioned()))
            throw new IllegalArgumentException("Complete invoice verification before clearing this record.");
        var balance = loans.companySmallTruckBalances(List.of(record)).get(id);
        requireClearable(record.getStatus(), balance != null && balance.isDepleted());
        record.setClearStatus(ClearStatus.CLEARED); record.setClearSource(sv.timdev.enums.ClearSource.FUEL_DEDUCTION); record.setClearedBy(user); record.setClearedAt(LocalDateTime.now());
        small.save(record);
        loans.calculateForTruck(truckId, user.getUsername());
    }

    private void requireMaintenanceOpen(Long truckId) {
        if (gate.blockedForOperation(truckId))
            throw new IllegalArgumentException("Maintenance must be opened before clearing this record.");
    }

    private void requireClearable(Status status, boolean depleted) {
        if (status != Status.PENDING || !depleted)
            throw new IllegalArgumentException("Only pending records with no remaining fuel can be cleared.");
    }
}
