package sv.timdev.service;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import sv.timdev.entity.CompanySmallTruck;
import sv.timdev.entity.DuplicateTrip;
import sv.timdev.entity.FuelDistanceDelivery;
import sv.timdev.enums.ClearStatus;
import sv.timdev.repository.FuelDistanceDeliveryRepository;
import sv.timdev.repository.TruckRepository;
import org.springframework.transaction.annotation.Isolation;
import sv.timdev.repository.CompanySmallTruckRepository;
import sv.timdev.repository.CompanyTruckRepository;

/** Re-read the committed row under lock so a late edit cannot overwrite a newer trip. */
@Service
@RequiredArgsConstructor
public class FuelTripSync {
    public record Change(boolean small, Long id, Long previousTruck) {
        public Change(boolean small, Long id) { this(small, id, null); }
        String key() { return (small ? "SMALL-" : "BIG-") + id; }
    }

    private final CompanyTruckRepository big;
    private final CompanySmallTruckRepository small;
    private final FuelLoanService loans;
    private final TruckRepository trucks;
    private final FuelDistanceDeliveryRepository deliveries;
    private final FuelDistanceSync sync;

    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED)
    public void committed(Change change) {
        reconcile(change, false);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED)
    public FuelDistanceSync.Result retry(Change change) {
        return reconcile(change, true);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED)
    public FuelDistanceSync.Result retryDeletion(Change change) {
        if (!sync.tripsActive()) return FuelDistanceSync.Result.DISABLED;
        if ((change.small() ? small.existsById(change.id()) : big.existsById(change.id())) || !sync.failed(change.key()))
            return FuelDistanceSync.Result.ALREADY_SYNCED;
        return reconcile(change, true);
    }

    private FuelDistanceSync.Result reconcile(Change change, boolean retry) {
        if (!sync.tripsActive()) return FuelDistanceSync.Result.DISABLED;
        // Serialize even when two imports commit concurrently with different record IDs.
        var current = change.small() ? small.findGarageArrivalTruckId(change.id()) : big.findGarageArrivalTruckId(change.id());
        var ids = java.util.stream.Stream.of(current.orElse(null), change.previousTruck())
                .filter(java.util.Objects::nonNull).distinct().sorted().toList();
        if (!ids.isEmpty()) trucks.lockForFuelLoanCalculation(ids);
        if (retry && !sync.failed(change.key())) return FuelDistanceSync.Result.ALREADY_SYNCED;

        var copies = deliveries.findByDuplicateOfOrderByRecordKey(change.key());
        var result = apply(change);
        // Never promote a copy until the old distance has been removed or updated successfully.
        if (result != FuelDistanceSync.Result.FAILED) {
            for (var copy : copies) {
                var key = copy.getRecordKey();
                apply(new Change(change.small(), Long.valueOf(key.substring(key.indexOf('-') + 1))));
            }
        }
        return result;
    }

    private FuelDistanceSync.Result apply(Change change) {
        String key = change.key();
        DuplicateTrip row = change.small() ? small.lockForGarageArrival(change.id()).orElse(null)
                : big.lockForGarageArrival(change.id()).orElse(null);
        if (row == null || row.getClearStatus() == ClearStatus.CLEARED) return sync.withdraw(key);
        Double km = row.getTotalKm();
        if (row instanceof CompanySmallTruck trip && (km == null || km == 0)) {
            var balance = loans.companySmallTruckBalances(List.of(trip)).get(row.getId());
            km = FuelDistanceSync.smallTruckKm(km, balance == null ? null : balance.remainingQuantity());
        }
        String plate = row.getTruck().getLicensePlate();
        String destination = row.getTotalDestination();
        if (FuelDistanceSync.valid(plate, row.getDate(), km) && destination != null && !destination.isBlank()
                && deliveries.wasImported(change.small() ? "SMALL" : "BIG", row.getId())) {
            var truckId = row.getTruck().getId();
            var owners = change.small()
                    ? deliveries.ownersSmall(truckId, row.getDate(), row.getId(), destination, km)
                    : deliveries.ownersBig(truckId, row.getDate(), row.getId(), destination, km);
            if (!owners.isEmpty()) {
                var previous = deliveries.findById(key).orElse(null);
                if (previous != null && previous.getDuplicateOf() == null
                        && sync.withdraw(key) == FuelDistanceSync.Result.FAILED) return FuelDistanceSync.Result.FAILED;
                deliveries.save(FuelDistanceDelivery.duplicate(key, plate, row.getDate(), km, owners.get(0)));
                return FuelDistanceSync.Result.ALREADY_SYNCED;
            }
        }
        return sync.reconcile(key, plate, row.getDate(), km);
    }
}
