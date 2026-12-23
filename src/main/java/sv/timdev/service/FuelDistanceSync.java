package sv.timdev.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.extern.slf4j.Slf4j;
import sv.timdev.dto.Status;
import sv.timdev.entity.CompanySmallTruck;
import sv.timdev.entity.CompanyTruck;
import sv.timdev.entity.FuelDistanceDelivery;
import sv.timdev.repository.FuelDistanceDeliveryRepository;

@Service
@Slf4j
public class FuelDistanceSync {
    private final FuelDistanceDeliveryRepository deliveries;
    private final ApplicationSettingService settings;
    private final boolean enabled;
    private final RestClient client;
    private final DistanceNotifications notifications;

    public FuelDistanceSync(FuelDistanceDeliveryRepository deliveries, ApplicationSettingService settings,
            DistanceNotifications notifications,
            @Value("${distance.sync.enabled:false}") boolean enabled,
            @Value("${distance.sync.key:}") String key,
            @Value("${distance.sync.url:http://localhost:8082}") String url) {
        this.settings = settings;
        this.notifications = notifications;
        this.deliveries = deliveries;
        this.enabled = enabled && !key.isBlank();
        if (enabled && key.isBlank()) log.warn("Distance sync disabled because its key is missing");
        var transport = new SimpleClientHttpRequestFactory();
        transport.setConnectTimeout(2000);
        transport.setReadTimeout(5000);
        client = RestClient.builder().requestFactory(transport).baseUrl(url)
                .defaultHeader("X-Distance-Key", key).build();
    }

    public boolean active() {
        return enabled && settings.getSetting().isFuelDistanceSync();
    }

    public boolean tripsActive() {
        return enabled && settings.getSetting().isFuelTripSync();
    }

    public enum State {
        NONE("None"), SYNCED("Synced"), FAILED("Failed"), NOT_SYNCED("Not synced");

        public final String label;
        State(String label) { this.label = label; }

        public Status fuelStatus() {
            return this == NOT_SYNCED ? Status.PENDING : this == NONE ? Status.DEDUCTED : null;
        }
    }

    public record PageStatus(Map<Long, State> states, boolean enabled, boolean tripsEnabled) {
        public State state(Long id, Status status) {
            State state = states.getOrDefault(id, State.NONE);
            return state == State.NONE && status == Status.PENDING ? State.NOT_SYNCED : state;
        }
    }

    public PageStatus pageStatus(String prefix, List<Long> ids) {
        var states = new HashMap<Long, State>();
        var keys = new HashMap<String, Long>();
        for (Long id : ids) {
            states.put(id, State.NONE);
            keys.put(prefix + id, id);
        }
        if (!keys.isEmpty()) {
            for (var delivery : deliveries.findAllById(keys.keySet())) {
                if (delivery.getLastAttemptAt() == null) continue;
                states.put(keys.get(delivery.getRecordKey()),
                        delivery.getDistanceId() == null ? State.FAILED : State.SYNCED);
            }
        }
        return new PageStatus(states, active(), tripsActive());
    }

    public boolean failed(String recordKey) {
        return deliveries.findById(recordKey).filter(d -> d.getLastAttemptAt() != null && d.getDistanceId() == null).isPresent();
    }

    public enum Result {
        DISABLED(""), ALREADY_SYNCED("Distance already synced."), SYNCED("Distance synced."),
        INVALID("Distance skipped. Check the plate and KM."),
        FAILED("Distance sync was not confirmed. Use manual sync to try again.");

        public final String message;
        Result(String message) { this.message = message; }
    }

    public Result syncDeduction(CompanyTruck truck) {
        if (!active()) return Result.DISABLED;
        return send("BIG-" + truck.getId(), truck.getTruck().getLicensePlate(), truck.getDate(), truck.getTotalKm());
    }

    public Result syncDeduction(CompanySmallTruck truck, BigDecimal totalFuel) {
        if (!active()) return Result.DISABLED;
        return send("SMALL-" + truck.getId(), truck.getTruck().getLicensePlate(), truck.getDate(),
                smallTruckKm(truck.getTotalKm(), totalFuel));
    }

    static Double smallTruckKm(Double km, BigDecimal totalFuel) {
        // The spreadsheet importer stores blank KM as null and the record page displays it as 0 Km.
        if ((km == null || km == 0) && totalFuel != null) {
            km = totalFuel.divide(new BigDecimal("0.3"), 2, RoundingMode.HALF_UP).doubleValue();
        }
        return km;
    }

    static boolean valid(String plate, LocalDate date, Double km) {
        return km != null && Double.isFinite(km) && km > 0 && plate != null && !plate.isBlank() && date != null;
    }

    record Trip(String recordKey, String plate, @JsonFormat(shape = JsonFormat.Shape.STRING) LocalDate date, double km) {}
    record Receipt(String recordKey, Long distanceId, Boolean created, Double currentKm,
                   Double oilRemainingKm, Double greaseRemainingKm) {}

    private Result send(String key, String plate, LocalDate date, Double km) {
        if (!valid(plate, date, km)) {
            if (deliveries.existsByRecordKeyAndDistanceIdIsNotNull(key)) return Result.ALREADY_SYNCED;
            recordFailure(key, plate, date, 0);
            notifications.issue(key, plate, "Invalid trip. Check the license plate, date and positive distance.");
            return Result.INVALID;
        }
        return send(new Trip(key, plate.strip(), date, km));
    }

    Result reconcile(String key, String plate, LocalDate date, Double km) {
        if (!valid(plate, date, km)) {
            if (withdraw(key) == Result.FAILED) return Result.FAILED;
            recordFailure(key, plate, date, 0);
            notifications.issue(key, plate, "Invalid fuel trip. Check the license plate, date and positive KM.");
            return Result.INVALID;
        }
        var trip = new Trip(key, plate.strip(), date, km);
        var old = deliveries.findById(key).orElse(null);
        if (old != null && old.getDistanceId() != null && trip.plate().equals(old.getPlate())
                && date.equals(old.getTripDate()) && old.getKm() == km) return Result.ALREADY_SYNCED;
        return deliver(trip, true);
    }

    Result withdraw(String key) {
        var old = deliveries.findById(key).orElse(null);
        if (old == null) return Result.ALREADY_SYNCED;
        if (old.getDuplicateOf() != null) {
            deliveries.delete(old);
            return Result.ALREADY_SYNCED;
        }
        var trip = new Trip(key, old.getPlate(), old.getTripDate(), old.getKm());
        try {
            var receipt = postTrip(trip, true);
            if (receipt == null || !key.equals(receipt.recordKey()) || receipt.distanceId() != null)
                throw new RestClientException("Invalid removal receipt");
            deliveries.delete(old);
            return Result.SYNCED;
        } catch (RestClientException ex) {
            tripFailure(trip, "Distance removal failed. " + reason(ex));
            return Result.FAILED;
        }
    }

    private void tripFailure(Trip trip, String message) {
        deliveries.save(new FuelDistanceDelivery(trip.recordKey(), trip.plate(), trip.date(), trip.km(), null));
        notifications.issue(trip.recordKey(), trip.plate(), message);
    }

    Receipt postTrip(Trip trip, boolean remove) {
        return client.post().uri("/api/v1/truck-distances/fuel/trip?remove={remove}", remove)
                .body(trip).retrieve().body(Receipt.class);
    }

    Receipt post(Trip trip) {
        return client.post().uri("/api/v1/truck-distances/fuel")
                .body(trip).retrieve().body(Receipt.class);
    }

    Result send(Trip trip) {
        return deliver(trip, false);
    }

    private Result deliver(Trip trip, boolean correction) {
        Receipt receipt;
        try {
            if (!correction && (deliveries.existsByRecordKeyAndDistanceIdIsNotNull(trip.recordKey())
                    || deliveries.existsByRecordKeyAndDuplicateOfIsNotNull(trip.recordKey()))) {
                return Result.ALREADY_SYNCED;
            }
            receipt = correction ? postTrip(trip, false) : post(trip);
            if (receipt == null || !trip.recordKey().equals(receipt.recordKey()) || receipt.distanceId() == null) {
                throw new RestClientException("Missing or mismatched distance receipt");
            }
            deliveries.save(new FuelDistanceDelivery(trip.recordKey(), trip.plate(), trip.date(),
                    trip.km(), receipt.distanceId()));
        } catch (RestClientException ex) {
            if (correction) {
                tripFailure(trip, reason(ex));
                return Result.FAILED;
            }
            recordFailure(trip.recordKey(), trip.plate(), trip.date(), trip.km());
            notifications.issue(trip.recordKey(), trip.plate(), reason(ex));
            return Result.FAILED;
        } catch (DataAccessException ex) {
            notifications.issue(trip.recordKey(), trip.plate(), "Fuel could not read or store the sync receipt. Check the database.");
            return Result.FAILED;
        }
        if (correction) notifications.confirmedTrip(trip, receipt);
        else notifications.confirmed(trip, receipt);
        return Result.SYNCED;
    }

    private static String reason(RestClientException ex) {
        if (ex instanceof org.springframework.web.client.RestClientResponseException response) {
            int code = response.getStatusCode().value();
            return switch (code) {
                case 404 -> "Truck not found in Engine Oil. Check the license plate.";
                case 401, 403 -> "Engine Oil rejected the sync credentials.";
                case 400, 422 -> "Engine Oil rejected the trip. Check the record, date and KM.";
                case 409 -> "Engine Oil already has this record with different trip details.";
                case 503 -> "Engine Oil intake paused or unavailable. Check distance settings.";
                default -> "Engine Oil returned HTTP " + code + ".";
            };
        }
        if (ex instanceof org.springframework.web.client.ResourceAccessException)
            return "Engine Oil connection failed or timed out. Check network availability.";
        return "Missing, invalid or mismatched Engine Oil receipt.";
    }

    private void recordFailure(String key, String plate, LocalDate date, double km) {
        try {
            deliveries.recordFailure(key, plate, date, km);
        } catch (DataAccessException ex) {
            log.warn("Cannot record failed distance sync for {}", key, ex);
        }
    }
}
