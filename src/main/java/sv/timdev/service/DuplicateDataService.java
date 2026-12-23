package sv.timdev.service;

import java.time.LocalDateTime;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import sv.timdev.dto.DuplicateDataPage;
import sv.timdev.entity.DuplicateTrip;
import sv.timdev.repository.DuplicateDataRepository.Fleet;
import sv.timdev.entity.User;
import sv.timdev.enums.*;
import sv.timdev.repository.*;

@Service
@Transactional(readOnly = true)
public class DuplicateDataService {
    private final DuplicateDataRepository duplicates;
    private final CompanyTruckRepository records;
    private final CompanySmallTruckRepository smallRecords;
    private final TruckRepository trucks;
    private final FuelLoanService loans;
    public DuplicateDataService(DuplicateDataRepository duplicates, CompanyTruckRepository records, TruckRepository trucks,
                                FuelLoanService loans, CompanySmallTruckRepository smallRecords) {
        this.smallRecords = smallRecords;
        this.duplicates = duplicates; this.records = records; this.trucks = trucks; this.loans = loans;
    }
    public DuplicateDataPage list(DuplicateDataRepository.Filter filter, int page, int size) {
        validate(filter, page, size);
        var result = duplicates.groups(filter, page, size);
        var groups = result.keys().stream().map(key -> {
            var rows = duplicates.members(filter, key);
            String plate = rows.isEmpty() ? "—" : rows.get(0).getTruck().getLicensePlate();
            return new DuplicateDataPage.Group(key.truckId(), plate, key.date(), key.route(), rows.stream().map(this::row).toList());
        }).toList();
        return new DuplicateDataPage(groups, result.totalGroups(), result.totalRecords(), page, size,
                (int) Math.ceil(result.totalGroups() / (double) size));
    }
    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public void exportExcel(DuplicateDataRepository.Filter filter, int page, int size, String scope,
            java.io.OutputStream output) throws java.io.IOException {
        validate(filter, page, size);
        if (!List.of("page", "all").contains(scope)) bad("Choose current page or all filtered groups.");
        int batchSize = "all".equals(scope) ? 50 : size;
        int batchPage = "all".equals(scope) ? 0 : page;
        long groupNumber = "all".equals(scope) ? 0L : (long) page * size;
        try (var writer = new DuplicateDataExcelWriter(filter, scope, page, size)) {
            DuplicateDataPage batch;
            do {
                batch = list(filter, batchPage++, batchSize);
                for (var group : batch.groups()) writer.group(group, ++groupNumber, filter.mode());
            } while ("all".equals(scope) && batchPage < batch.totalPages());
            writer.write(output);
        }
    }

    private void validate(DuplicateDataRepository.Filter f, int page, int size) {
        requireMode(f.mode());
        if (page < 0 || page > 1_000_000 || size < 1 || size > 50) bad("Invalid pagination. Use 1–50 groups per page.");
        if (f.start() != null && f.end() != null && f.start().isAfter(f.end())) bad("Start date cannot be after end date.");
        if ((f.query() != null && f.query().length() > 500) || (f.licensePlate() != null && f.licensePlate().length() > 100)) bad("Search is too long.");
        if (!List.of("ALL", "PENDING", "DEDUCTED", "COMPLETED").contains(f.status())
                || !List.of("ALL", "PENDING", "CHECKED").contains(f.checkStatus())
                || !List.of("ALL", "PENDING", "CLEARED").contains(f.clearStatus())) bad("Invalid status filter.");
    }
    @Transactional
    public DuplicateDataPage.Row review(Long id, int mode, boolean clear, User user) {
        return review(id, mode, clear, user, Fleet.BIG);
    }

    @Transactional
    public DuplicateDataPage.Row review(Long id, int mode, boolean clear, User user, Fleet fleet) {
        requireMode(mode);
        boolean small = fleet == Fleet.SMALL;
        Long truckId = (small ? smallRecords.findGarageArrivalTruckId(id) : records.findGarageArrivalTruckId(id))
                .orElseThrow(this::missing);
        trucks.lockForFuelLoanCalculation(List.of(truckId));
        DuplicateTrip record = small ? smallRecords.lockForGarageArrival(id).orElseThrow(this::missing)
                : records.findForDeliveryOrderUpdate(id).orElseThrow(this::missing);
        if (!truckId.equals(record.getTruck().getId())) conflict("This record changed. Reload the list.");
        if (clear && record.getClearStatus() == ClearStatus.CLEARED) return row(record);
        if (clear && !duplicates.hasPeer(record, mode, fleet)) conflict("No uncleared duplicate remains. Keep this record or refresh the list.");
        LocalDateTime now = LocalDateTime.now();
        if (record.getCheckStatus() != CheckStatus.CHECKED) {
            record.setCheckStatus(CheckStatus.CHECKED); record.setCheckedBy(user); record.setCheckedAt(now);
        }
        if (clear) {
            record.setClearStatus(ClearStatus.CLEARED); record.setClearSource(ClearSource.DUPLICATE_CHECKED);
            record.setClearedBy(user); record.setClearedAt(now);
        }
        // Both locked entities are managed until this transaction commits.
        if (clear) loans.calculateForTruck(truckId, user.getUsername());
        return row(record);
    }
    public DuplicateDataPage.Row row(DuplicateTrip c) {
        return new DuplicateDataPage.Row(c.getId(), c.getDate(), c.getDeductionDate(), c.getTotalDestination(),
                c.getTotalKm(), c.getTotalOilsChange(), c.getStatus() == null ? null : c.getStatus().name(),
                c.getCheckStatus() == null ? "PENDING" : c.getCheckStatus().name(),
                c.getClearStatus() == null ? "PENDING" : c.getClearStatus().name(),
                c.getClearSource() == null ? null : c.getClearSource().name(),
                name(c.getCheckedBy()), c.getCheckedAt(), name(c.getClearedBy()), c.getClearedAt());
    }
    private String name(User user) {
        if (user == null) return null;
        String full = ((user.getFirstName() == null ? "" : user.getFirstName()) + " " + (user.getLastName() == null ? "" : user.getLastName())).trim();
        return full.isBlank() ? user.getUsername() : full;
    }
    private void requireMode(int mode) { if (mode < 1 || mode > 4) bad("Choose one of the four duplicate checks."); }
    private void bad(String message) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message); }
    private void conflict(String message) { throw new ResponseStatusException(HttpStatus.CONFLICT, message); }
    private ResponseStatusException missing() { return new ResponseStatusException(HttpStatus.NOT_FOUND, "Record not found."); }
}
