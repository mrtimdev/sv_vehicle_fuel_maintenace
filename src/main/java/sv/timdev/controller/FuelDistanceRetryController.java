package sv.timdev.controller;

import java.util.List;
import java.util.Map;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import sv.timdev.dto.Status;
import sv.timdev.repository.CompanySmallTruckRepository;
import sv.timdev.repository.CompanyTruckRepository;
import sv.timdev.service.FuelDistanceSync;
import sv.timdev.service.FuelLoanService;
import sv.timdev.service.FuelTripSync;

@RestController
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN') or hasAuthority('COMPANY_TRUCK_UPDATE')")
public class FuelDistanceRetryController {
    private final CompanyTruckRepository big;
    private final CompanySmallTruckRepository small;
    private final FuelLoanService loans;
    private final FuelDistanceSync sync;
    private final FuelTripSync trips;

    @PostMapping("/company-trucks/ajax/distance-sync/{id}")
    public ResponseEntity<?> retryBig(@PathVariable Long id) {
        if (sync.tripsActive()) return response(trips.retry(new FuelTripSync.Change(false, id)));
        var record = big.findById(id).orElse(null);
        if (record == null || record.getStatus() != Status.DEDUCTED || !sync.failed("BIG-" + id)) return ineligible();
        return response(sync.syncDeduction(record));
    }

    @PostMapping("/company-small-trucks/ajax/distance-sync/{id}")
    public ResponseEntity<?> retrySmall(@PathVariable Long id) {
        if (sync.tripsActive()) return response(trips.retry(new FuelTripSync.Change(true, id)));
        var record = small.findById(id).orElse(null);
        if (record == null || record.getStatus() != Status.DEDUCTED || !sync.failed("SMALL-" + id)) return ineligible();
        var balance = loans.companySmallTruckBalances(List.of(record)).get(id);
        return response(sync.syncDeduction(record, balance == null ? null : balance.remainingQuantity()));
    }

    private ResponseEntity<?> ineligible() {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", "Only failed distance syncs on deducted records can be retried."));
    }

    private ResponseEntity<?> response(FuelDistanceSync.Result result) {
        var status = switch (result) {
            case SYNCED -> HttpStatus.OK;
            case FAILED -> HttpStatus.BAD_GATEWAY;
            case INVALID -> HttpStatus.UNPROCESSABLE_ENTITY;
            case DISABLED, ALREADY_SYNCED -> HttpStatus.CONFLICT;
        };
        String message = result == FuelDistanceSync.Result.DISABLED ? "Distance sync is disabled." : result.message;
        return ResponseEntity.status(status).body(Map.of("message", message));
    }
}
