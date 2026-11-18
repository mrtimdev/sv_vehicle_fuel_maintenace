package sv.timdev.service;

import java.time.*;
import java.util.NoSuchElementException;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sv.timdev.entity.*;
import sv.timdev.enums.DriverAppStatus;
import sv.timdev.repository.*;

@Service @RequiredArgsConstructor
public class DriverAppBlockingService {
    private final DriverAppBlockingRepository records;
    private final DriverAppStatusHistoryRepository history;
    private final TruckRepository trucks;

    @Transactional
    public DriverAppBlocking create(LocalDate date, Long truckId, String reason, String actor) {
        reason = validateReason(reason);
        if (date == null) throw new IllegalArgumentException("Date is required.");
        if (truckId == null) throw new IllegalArgumentException("Select a truck.");
        var truck = trucks.findById(truckId).orElseThrow(() -> new IllegalArgumentException("Truck not found."));
        if (records.existsByTruckId(truckId))
            throw new IllegalArgumentException("This truck already has a record. Change its status from the records list.");
        var record = new DriverAppBlocking();
        record.setTruck(truck);
        record.setDate(date);
        record.setReason(reason);
        record.setCreatedAt(now());
        record.setUpdatedAt(record.getCreatedAt());
        records.saveAndFlush(record);
        appendHistory(record, null, reason, actor);
        return record;
    }

    @Transactional
    public ApplyBlockResult applyBlockByLicensePlate(String licensePlate, LocalDate date, String reason, String actor) {
        if (licensePlate == null || licensePlate.isBlank()) {
            throw new IllegalArgumentException("License plate is required.");
        }
        String plate = licensePlate.trim();
        reason = validateReason(reason);
        String resolvedActor = (actor == null || actor.isBlank()) ? "API" : actor.trim();
        LocalDate effectiveDate = date != null ? date : LocalDate.now(ZoneId.of("Asia/Phnom_Penh"));

        var truck = trucks.findByLicensePlateIgnoreCase(plate)
                .orElseThrow(() -> new NoSuchElementException("Truck not found: " + plate));

        var existingOpt = records.findByTruck_Id(truck.getId());
        if (existingOpt.isEmpty()) {
            var created = create(effectiveDate, truck.getId(), reason, resolvedActor);
            return new ApplyBlockResult(created, true);
        }

        var existing = records.lockById(existingOpt.get().getId())
                .orElseThrow(() -> new IllegalArgumentException("Record not found."));
        if (existing.getDriverAppStatus() == DriverAppStatus.BLOCKED) {
            throw new IllegalStateException("This truck is already blocked in DriverApp.");
        }
        var previous = existing.getDriverAppStatus();
        existing.setDriverAppStatus(DriverAppStatus.BLOCKED);
        existing.setDate(effectiveDate);
        existing.setReason(reason);
        existing.setUpdatedAt(now());
        appendHistory(existing, previous, reason, resolvedActor);
        return new ApplyBlockResult(existing, false);
    }

    public record ApplyBlockResult(DriverAppBlocking record, boolean created) {}

    @Transactional
    public void changeStatus(Long id, Long version, DriverAppStatus status, String reason, String actor) {
        reason = validateReason(reason);
        if (status == null) throw new IllegalArgumentException("Select a status.");
        var record = editableRecord(id, version);
        if (status == record.getDriverAppStatus())
            throw new IllegalArgumentException("Select a different status.");
        var previous = record.getDriverAppStatus();
        record.setDriverAppStatus(status);
        record.setUpdatedAt(now());
        appendHistory(record, previous, reason, actor);
    }

    @Transactional
    public void edit(Long id, Long version, LocalDate date, String reason) {
        reason = validateReason(reason);
        if (date == null) throw new IllegalArgumentException("Date is required.");
        var record = editableRecord(id, version);
        record.setDate(date);
        record.setReason(reason);
        record.setUpdatedAt(now());
    }

    @Transactional
    public void delete(Long id, Long version) {
        var record = editableRecord(id, version);
        history.deleteByBlockingId(id);
        records.delete(record);
    }

    private DriverAppBlocking editableRecord(Long id, Long version) {
        var record = records.lockById(id).orElseThrow(() -> new IllegalArgumentException("Record not found."));
        if (version == null || !Objects.equals(version, record.getVersion()))
            throw new IllegalStateException("This record has changed. Refresh and try again.");
        return record;
    }

    private void appendHistory(DriverAppBlocking record, DriverAppStatus previous, String reason, String actor) {
        if (actor == null || actor.isBlank()) throw new IllegalArgumentException("An authenticated user is required.");
        var event = new DriverAppStatusHistory();
        event.setBlocking(record);
        event.setFromStatus(previous);
        event.setToStatus(record.getDriverAppStatus());
        event.setReason(reason);
        event.setChangedBy(actor);
        event.setChangedAt(record.getUpdatedAt());
        history.save(event);
    }

    private String validateReason(String reason) {
        if (reason == null || reason.isBlank() || reason.trim().length() > 1000)
            throw new IllegalArgumentException("Enter a reason between 1 and 1000 characters.");
        return reason.trim();
    }
    private LocalDateTime now() { return LocalDateTime.now(ZoneId.of("Asia/Phnom_Penh")); }
}
