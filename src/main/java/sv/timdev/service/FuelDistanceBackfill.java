package sv.timdev.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import sv.timdev.dto.CompanyTruckFuelBalance;
import sv.timdev.service.FuelDistanceSync.Trip;

@Service
@RequiredArgsConstructor
public class FuelDistanceBackfill {
    private final JdbcTemplate jdbc;
    private final FuelDistanceSync sync;

    public enum Fleet { BOTH, BIG, SMALL }

    public record Summary(String fleet, int deducted, int synced, int invalid, int eligible,
                          BigDecimal km) {}

    // Use the same source key as automatic deductions, even when both tables have the same numeric ID.
    private static final String BIG = """
            select concat('BIG-', c.id) as source_key, c.date as trip_date, t.license_plate, c.total_km,
                   d.distance_id
            from company_trucks c
            left join trucks t on t.id = c.truck_id
            left join fuel_distance_delivery d on d.record_key = concat('BIG-', c.id)
            where c.status = 'DEDUCTED' and coalesce(c.clear_status,'PENDING') <> 'CLEARED' and c.date between ? and ?
            order by c.id
            """;
    private static final String SMALL = """
            select concat('SMALL-', c.id) as source_key, c.date as trip_date, t.license_plate, c.total_km,
                   d.distance_id, c.total_oils_change,
                   coalesce((select sum(u.quantity) from small_truck_fuel_loan_usages u
                             where u.company_small_truck_id = c.id), 0) as used_fuel
            from company_small_trucks c
            left join trucks t on t.id = c.truck_id
            left join fuel_distance_delivery d on d.record_key = concat('SMALL-', c.id)
            where c.status = 'DEDUCTED' and coalesce(c.clear_status,'PENDING') <> 'CLEARED' and c.date between ? and ?
            order by c.id
            """;

    @Transactional(readOnly = true)
    public List<Summary> preview(LocalDate from, LocalDate to, Fleet fleet) {
        return scan(from, to, fleet, null);
    }

    public record Report(int synced, int failed, int remaining) {}

    public Report syncNow(LocalDate from, LocalDate to, Fleet fleet) {
        if (!sync.active()) throw new IllegalStateException("Enable distance sync before sending trips.");
        var trips = new ArrayList<Trip>();
        scan(from, to, fleet, trips);
        int synced = 0, failed = 0, processed = 0;
        for (var trip : trips) {
            if (!sync.active()) break;
            var result = sync.send(trip);
            processed++;
            if (result == FuelDistanceSync.Result.SYNCED) synced++;
            if (result == FuelDistanceSync.Result.FAILED) failed++;
        }
        return new Report(synced, failed, trips.size() - processed);
    }

    private List<Summary> scan(LocalDate from, LocalDate to, Fleet fleet, List<Trip> trips) {
        if (from == null || to == null || from.isAfter(to)) {
            throw new IllegalArgumentException("Choose a start date on or before the end date.");
        }
        var results = new ArrayList<Summary>();
        if (fleet != Fleet.SMALL) results.add(scanFleet(from, to, false, trips));
        if (fleet != Fleet.BIG) results.add(scanFleet(from, to, true, trips));
        return results;
    }

    private Summary scanFleet(LocalDate from, LocalDate to, boolean small, List<Trip> trips) {
        class Totals {
            int synced, invalid, eligible;
            BigDecimal km = BigDecimal.ZERO;
        }
        var totals = new Totals();
        jdbc.query(small ? SMALL : BIG, (RowCallbackHandler) rs -> {
            if (rs.getObject("distance_id") != null) {
                totals.synced++;
                return;
            }
            var plate = rs.getString("license_plate");
            var date = rs.getDate("trip_date").toLocalDate();
            Double km = rs.getObject("total_km", Double.class);
            if (small) {
                var used = rs.getBigDecimal("used_fuel");
                var balance = CompanyTruckFuelBalance.from(rs.getObject("total_oils_change", Double.class), used, used);
                km = FuelDistanceSync.smallTruckKm(km, balance.remainingQuantity());
            }
            if (!FuelDistanceSync.valid(plate, date, km)) {
                totals.invalid++;
                return;
            }
            totals.eligible++;
            totals.km = totals.km.add(BigDecimal.valueOf(km));
            if (trips != null) trips.add(new Trip(rs.getString("source_key"), plate.strip(), date, km));
        }, from, to);
        int deducted = totals.synced + totals.invalid + totals.eligible;
        return new Summary(small ? "Small trucks" : "Big trucks", deducted, totals.synced,
                totals.invalid, totals.eligible, totals.km);
    }
}
