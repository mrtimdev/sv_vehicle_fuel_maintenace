package sv.timdev.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import sv.timdev.dto.FuelShiftRequest;
import sv.timdev.entity.*;
import sv.timdev.enums.*;
import sv.timdev.repository.*;

@Service
@RequiredArgsConstructor
public class FuelShiftService {
    private final FuelShiftRepository repository;
    private final FuelShiftStationRepository stations;
    private final ApplicationSettingService settings;
    private final AuditLogService audit;
    private final ObjectMapper mapper;
    private final org.springframework.context.MessageSource messages;
    private final UserRepository users;
    private final FuelShiftCabinetLeaseRepository leases;
    private final FuelShiftMeterRepository meters;
    private final FuelShiftPhotoService photos;
    private final FuelCabinetRepository cabinets;

    @Transactional(readOnly = true)
    public Map<Integer, FuelCabinet> cabinetCatalog() {
        var result = new LinkedHashMap<Integer, FuelCabinet>();
        cabinets.findAllByOrderByIdAsc().forEach(c -> result.put(c.getId(), c));
        return result;
    }

    @Transactional(readOnly = true)
    public List<Integer> assignedCabinets(User user) {
        var saved = users.findById(user.getId()).orElseThrow();
        // Legacy upgrades populated this collection without an admin setup action.
        // Only an explicit saved setup may authorize fuel operations.
        return saved.isFuelShiftSetupConfirmed() ? saved.getFuelCabinetNos().stream().sorted().toList() : List.of();
    }

    @Transactional(readOnly = true)
    public boolean canViewHistory(User user) {
        return supervisor(user) || !assignedCabinets(user).isEmpty();
    }

    private void requireShiftAccess(User user) {
        if (!canViewHistory(user))
            throw new AccessDeniedException(message("fuel_shift.setup.open_required",
                    "An administrator must assign a cabinet in Fuel Shift Setup before you can open a shift."));
    }

    @Transactional(readOnly = true)
    public boolean cabinetSetupRequired(User user) {
        return !supervisor(user) && settings.getSetting().isRequireFuelCabinetSetup() && assignedCabinets(user).isEmpty();
    }

    @Transactional(readOnly = true)
    public boolean photosAllowed(User user) {
        var saved = users.findById(user.getId()).orElseThrow();
        return saved.isFuelShiftSetupConfirmed() && saved.isFuelShiftPhotosAllowed();
    }

    @Transactional(readOnly = true)
    public Optional<FuelShift> activeForUser(User user) {
        return repository.findFirstByOperator_IdAndStatusAndDeletedAtIsNullOrderByIdAsc(user.getId(),
                FuelShiftStatus.OPEN);
    }

    @Transactional(readOnly = true)
    public List<FuelShift> activeShifts() {
        return repository.findAllByStatusAndDeletedAtIsNullOrderByIdAsc(FuelShiftStatus.OPEN);
    }

    @Transactional(readOnly = true)
    public List<sv.timdev.dto.FuelShiftMeterStart> openingMeters(User user) {
        List<sv.timdev.dto.FuelShiftMeterStart> result = new ArrayList<>();
        for (int cabinet : assignedCabinets(user))
            for (int meter = 1; meter <= 2; meter++) {
                var previous = meters.findFirstByCabinetNoAndMeterNoAndShift_StatusInOrderByShift_ClosedAtDescIdDesc(
                        cabinet, meter, List.of(FuelShiftStatus.CLOSED, FuelShiftStatus.VERIFIED)).orElse(null);
                result.add(new sv.timdev.dto.FuelShiftMeterStart(cabinet, meter,
                        previous == null ? null : previous.getCurrentReading(),
                        previous == null ? null : previous.getShift().getShiftNo()));
            }
        return result;
    }

    public byte[] photo(String key) throws java.io.IOException {
        return photos.read(key);
    }

    public long maxPhotoBytes() {
        return photos.maxFileSize();
    }

    @Transactional(readOnly = true)
    public Page<FuelShift> report(Long operator, FuelShiftStatus status, java.time.LocalDate from,
            java.time.LocalDate until, int page, int size) {
        if (from != null && until != null && from.isAfter(until))
            throw new IllegalArgumentException(
                    message("fuel_shift.report.invalid_dates", "Start date cannot be after end date."));
        var result = repository.report(operator, status, from == null ? null : from.atStartOfDay(),
                until == null ? null : until.plusDays(1).atStartOfDay(),
                PageRequest.of(Math.max(0, page), size, Sort.by(Sort.Direction.DESC, "id")));
        result.getContent().forEach(s -> s.getMeters().size());
        return result;
    }

    private String message(String key, String fallback, Object... arguments) {
        return messages.getMessage(key, arguments, fallback,
                org.springframework.context.i18n.LocaleContextHolder.getLocale());
    }

    public boolean supervisor(User user) {
        return user.getPermissions().stream().anyMatch(p -> "FUEL_SHIFT_MANAGE".equals(p.getName()));
    }

    public boolean canOperate(FuelShift shift, User user) {
        return supervisor(user) || Objects.equals(shift.getOperator().getId(), user.getId());
    }

    @Transactional(readOnly = true)
    public Optional<FuelShift> active() {
        return repository.findFirstByStatusAndDeletedAtIsNullOrderByIdAsc(FuelShiftStatus.OPEN);
    }

    @Transactional(readOnly = true)
    public Optional<FuelShift> previous() {
        return repository.findFirstByStatusInOrderByClosedAtDescIdDesc(
                List.of(FuelShiftStatus.CLOSED, FuelShiftStatus.VERIFIED));
    }

    @Transactional(readOnly = true)
    public FuelShift details(Long id, User user) {
        requireShiftAccess(user);
        FuelShift shift = find(id);
        if (!canOperate(shift, user))
            throw new AccessDeniedException(
                    message("fuel_shift.error.view_denied", "You cannot view another operator's shift."));
        shift.getMeters().size();
        shift.getOperator().getUsername();
        if (shift.getClosedBy() != null)
            shift.getClosedBy().getUsername();
        if (shift.getVerifiedBy() != null)
            shift.getVerifiedBy().getUsername();
        return shift;
    }

    @Transactional(readOnly = true)
    public Page<FuelShift> history(User user, int page) {
        requireShiftAccess(user);
        Pageable request = PageRequest.of(Math.max(0, page), 20, Sort.by(Sort.Direction.DESC, "id"));
        var result = supervisor(user) ? repository.findByDeletedAtIsNull(request)
                : repository.findByOperator_IdAndDeletedAtIsNull(user.getId(), request);
        result.getContent().forEach(s -> s.getMeters().size());
        return result;
    }

    private FuelShiftStation lock() {
        return stations.lockStation().orElseThrow(() -> new IllegalStateException(
                message("fuel_shift.error.station_missing", "Fuel station configuration is missing.")));
    }

    private FuelShift find(Long id) {
        return repository.findById(id).orElseThrow(
                () -> new IllegalArgumentException(message("fuel_shift.error.not_found", "Fuel shift not found.")));
    }

    private void validate(List<BigDecimal> readings, int count) {
        if (readings == null || readings.size() != count)
            throw new IllegalArgumentException(message("fuel_shift.error.all_readings",
                    "Please enter readings for all assigned mechanical meters."));
        for (BigDecimal value : readings) {
            if (value == null || value.signum() < 0 || value.stripTrailingZeros().scale() > 3
                    || value.compareTo(new BigDecimal("9999999999999999.999")) > 0)
                throw new IllegalArgumentException(message("fuel_shift.error.precision",
                        "Meter readings must be non-negative numbers with up to 3 decimal places and 16 integer digits."));
        }
    }

    @Transactional
    public FuelShift open(FuelShiftRequest request, User user) {
        FuelShiftStation station = lock();
        List<Integer> assigned = assignedCabinets(user);
        if (assigned.isEmpty())
            throw new IllegalArgumentException(message("fuel_shift.setup.open_required",
                    "An administrator must assign a cabinet in Fuel Shift Setup before you can open a shift."));
        if (!request.getCabinetNos().isEmpty() && !request.getCabinetNos().equals(assigned))
            throw new IllegalArgumentException(
                    message("fuel_shift.cabinets.changed", "Cabinet assignments changed. Reload the form."));
        if (activeForUser(user).isPresent())
            throw new IllegalArgumentException(
                    message("fuel_shift.error.already_open", "A fuel shift is already open."));
        for (int cabinet : assigned) {
            FuelShiftCabinetLease lease = leases.findById(cabinet).orElseThrow();
            if (lease.getActiveShift() != null && lease.getActiveShift().getStatus() == FuelShiftStatus.OPEN)
                throw new IllegalArgumentException(message("fuel_shift.cabinet.busy",
                        "Cabinet {0} already has an open shift.", cabinets.findById(cabinet).orElseThrow().getName()));
        }
        var starts = openingMeters(user);
        validate(request.getReadings(), starts.size());
        if (request.getOverrideReason() != null && request.getOverrideReason().length() > 2000)
            throw new IllegalArgumentException(
                    message("fuel_shift.error.reason_length", "Override reason allows up to 2,000 characters."));
        FuelShift shift = new FuelShift();
        LocalDateTime now = LocalDateTime.now();
        station.setSequenceNumber(station.getSequenceNumber() + 1);
        shift.setShiftNo("FS-" + now.format(DateTimeFormatter.ofPattern("yyyyMMdd")) + "-"
                + String.format(Locale.ROOT, "%03d", station.getSequenceNumber()));
        shift.setOperator(user);
        shift.setStatus(FuelShiftStatus.OPEN);
        shift.setActiveSlot(null);
        shift.setOpenedAt(now);
        shift.setCreatedAt(now);
        shift.setCreatedBy(user.getUsername());
        boolean overridden = false;
        for (int i = 0; i < starts.size(); i++) {
            var start = starts.get(i);
            FuelShiftMeter meter = new FuelShiftMeter();
            meter.setShift(shift);
            meter.setCabinetNo(start.cabinetNo());
            meter.setMeterNo(start.meterNo());
            meter.setCabinetName(cabinets.findById(start.cabinetNo()).orElseThrow().getName());
            BigDecimal value = request.getReadings().get(i);
            if (start.reading() != null) {
                meter.setCarriedReading(start.reading());
                meter.setPreviousShiftNo(start.previousShiftNo());
                if (start.reading().compareTo(value) != 0) {
                    if (!supervisor(user))
                        throw new AccessDeniedException(message("fuel_shift.error.override_denied",
                                "You do not have permission to override the starting mechanical reading."));
                    if (request.getOverrideReason() == null || request.getOverrideReason().isBlank())
                        throw new IllegalArgumentException(message("fuel_shift.error.reason_required",
                                "A reason is required to override a carried-forward reading."));
                    overridden = true;
                }
            }
            meter.setStartReading(value.setScale(3));
            meter.setCreatedAt(now);
            shift.getMeters().add(meter);
        }
        shift.setPreviousShiftNo(starts.stream().map(s -> s.previousShiftNo()).filter(Objects::nonNull).distinct()
                .findFirst().orElse(null));
        photos.attach(shift.getMeters(), request.getPhotos(), true, photosAllowed(user));
        repository.saveAndFlush(shift);
        for (int cabinet : assigned)
            leases.findById(cabinet).orElseThrow().setActiveShift(shift);
        log("CREATE", shift, null, user, "Fuel shift opened");
        if (overridden) {
            String before;
            try {
                before = mapper.writeValueAsString(starts);
            } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
                throw new IllegalStateException("Cannot record carried readings", e);
            }
            log("OVERRIDE", shift, before, user, request.getOverrideReason().trim());
        }
        return shift;
    }

    @Transactional
    public FuelShift close(Long id, FuelShiftRequest request, User user) {
        lock();
        requireShiftAccess(user);
        FuelShift shift = find(id);
        if (!canOperate(shift, user))
            throw new AccessDeniedException(message("fuel_shift.error.close_denied",
                    "Only the operator or a supervisor can close this shift."));
        requireNotDeleted(shift);
        if (shift.getStatus() != FuelShiftStatus.OPEN)
            throw new IllegalArgumentException(
                    message("fuel_shift.error.already_closed", "This shift has already been closed."));
        validate(request.getReadings(), shift.getMeters().size());
        for (int i = 0; i < shift.getMeters().size(); i++) {
            FuelShiftMeter meter = shift.getMeters().get(i);
            if (request.getReadings().get(i).compareTo(meter.getStartReading()) < 0)
                throw new IllegalArgumentException(message("fuel_shift.error.lower_reading",
                        "Cabinet {0} / Mechanical #{1} current reading cannot be lower than its opening reading.",
                        meter.getCabinetNo(), meter.getMeterNo()));
        }
        String before = snapshot(shift);
        Map<Integer, BigDecimal> totals = new TreeMap<>();
        for (int i = 0; i < shift.getMeters().size(); i++) {
            FuelShiftMeter meter = shift.getMeters().get(i);
            BigDecimal current = request.getReadings().get(i).setScale(3);
            BigDecimal usage = current.subtract(meter.getStartReading());
            meter.setCurrentReading(current);
            meter.setUsage(usage);
            meter.setUpdatedAt(LocalDateTime.now());
            totals.merge(meter.getCabinetNo(), usage, BigDecimal::add);
        }
        photos.attach(shift.getMeters(), request.getPhotos(), false, photosAllowed(user));
        for (int cabinet : shift.getMeters().stream().map(FuelShiftMeter::getCabinetNo).distinct().toList()) {
            var lease = leases.findById(cabinet).orElseThrow();
            if (lease.getActiveShift() != null && lease.getActiveShift().getId().equals(shift.getId()))
                lease.setActiveShift(null);
        }
        // Retain legacy columns for compatibility; arbitrary cabinets are totaled from
        // meter rows.
        shift.setCabinet1Total(totals.getOrDefault(1, BigDecimal.ZERO));
        shift.setCabinet2Total(totals.getOrDefault(2, BigDecimal.ZERO));
        shift.setGrandTotal(totals.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add));
        shift.setClosedAt(LocalDateTime.now());
        shift.setClosedBy(user);
        shift.setStatus(FuelShiftStatus.CLOSED);
        shift.setActiveSlot(null);
        shift.setUpdatedAt(shift.getClosedAt());
        shift.setUpdatedBy(user.getUsername());
        log("CLOSE", shift, before, user, "Fuel shift closed; usage calculated from meter readings");
        return shift;
    }

    @Transactional
    public void verify(Long id, User user) {
        if (!supervisor(user))
            throw new AccessDeniedException(
                    message("fuel_shift.error.verify_denied", "Only a supervisor can verify a shift."));
        lock();
        FuelShift shift = find(id);
        requireNotDeleted(shift);
        if (shift.getStatus() != FuelShiftStatus.CLOSED)
            throw new IllegalArgumentException(
                    message("fuel_shift.error.verify_closed", "Only a closed shift can be verified."));
        String before = snapshot(shift);
        shift.setStatus(FuelShiftStatus.VERIFIED);
        shift.setVerifiedAt(LocalDateTime.now());
        shift.setVerifiedBy(user);
        shift.setUpdatedAt(shift.getVerifiedAt());
        shift.setUpdatedBy(user.getUsername());
        log("VERIFY", shift, before, user, "Fuel shift verified");
    }

    @Transactional
    public void delete(Long id, User admin) {
        if (admin.getPermissions().stream().noneMatch(p -> "FUEL_SHIFT_MANAGE".equals(p.getName())))
            throw new AccessDeniedException(
                    message("fuel_shift.delete.denied", "Only an administrator can delete a shift."));
        lock();
        FuelShift shift = find(id);
        requireNotDeleted(shift);
        String before = snapshot(shift);
        for (int cabinet : shift.getCabinetNos()) {
            leases.findById(cabinet).ifPresent(lease -> {
                if (lease.getActiveShift() != null && Objects.equals(lease.getActiveShift().getId(), id))
                    lease.setActiveShift(null);
            });
        }
        shift.setActiveSlot(null);
        shift.setDeletedAt(LocalDateTime.now());
        shift.setDeletedBy(admin.getUsername());
        shift.setUpdatedAt(shift.getDeletedAt());
        shift.setUpdatedBy(admin.getUsername());
        log("DELETE", shift, before, admin, "Removed from reports; meter history and linked fuel records retained");
    }

    private void requireNotDeleted(FuelShift shift) {
        if (shift.isDeleted())
            throw new IllegalArgumentException(message("fuel_shift.delete.already", "This shift has been deleted."));
    }

    // Called inside the deduction transaction. The station lock prevents closing
    // a shift until the associated fuel operation commits.
    @Transactional(noRollbackFor = IllegalArgumentException.class)
    public FuelShift operationShift(User user) {
        lock();
        var setting = settings.getSetting();
        boolean unassigned = assignedCabinets(user).isEmpty();
        if (setting.isRequireFuelCabinetSetup() && unassigned && !supervisor(user))
            throw new IllegalArgumentException(message("fuel_shift.setup.required_help",
                    "An administrator must assign a fuel cabinet to your account before you can access company-truck fuel records."));
        boolean required = setting.isRequireFuelShift() && !unassigned;
        FuelShift shift = activeForUser(user).orElse(null);
        if (shift == null && supervisor(user)) {
            var open = activeShifts();
            if (open.size() == 1)
                shift = open.get(0);
        }
        if (required && (shift == null || !canOperate(shift, user)))
            throw new IllegalArgumentException(message("fuel_shift.error.operation_required",
                    "Open your Fuel Shift before marking fuel deducted."));
        return shift != null && canOperate(shift, user) ? shift : null;
    }

    private void log(String action, FuelShift shift, String before, User user, String reason) {
        audit.log(action, "FuelShift", shift.getId(), before, snapshot(shift), user.getUsername(), null, null, reason);
    }

    private String snapshot(FuelShift shift) {
        try {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("shiftNo", shift.getShiftNo());
            data.put("status", shift.getStatus());
            data.put("operatorId", shift.getOperator().getId());
            data.put("openedAt", shift.getOpenedAt().toString());
            data.put("closedAt", shift.getClosedAt() == null ? null : shift.getClosedAt().toString());
            data.put("total", shift.getGrandTotal());
            data.put("deletedAt", shift.getDeletedAt() == null ? null : shift.getDeletedAt().toString());
            data.put("deletedBy", shift.getDeletedBy());
            data.put("meters", shift.getMeters().stream().map(m -> {
                Map<String, Object> values = new LinkedHashMap<>();
                values.put("cabinetName", m.getCabinetName());
                values.put("cabinet", m.getCabinetNo());
                values.put("meter", m.getMeterNo());
                values.put("start", m.getStartReading());
                values.put("carried", m.getCarriedReading());
                values.put("openingPhoto", m.getOpeningPhotoKey());
                values.put("closingPhoto", m.getClosingPhotoKey());
                values.put("previousShift", m.getPreviousShiftNo());
                values.put("current", m.getCurrentReading());
                values.put("usage", m.getUsage());
                return values;
            }).toList());
            return mapper.writeValueAsString(data);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException("Cannot record shift audit", e);
        }
    }
}
