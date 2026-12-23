package sv.timdev.service;

import java.time.*;
import java.time.format.*;
import java.math.BigDecimal;
import java.util.*;
import java.io.*;
import org.apache.poi.ss.usermodel.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.context.ApplicationEventPublisher;
import lombok.RequiredArgsConstructor;
import sv.timdev.entity.TruckMaintenance;
import sv.timdev.entity.TruckMaintenanceHistory;
import sv.timdev.enums.TruckMaintenanceStatus;
import sv.timdev.enums.TruckMaintenanceType;
import sv.timdev.repository.TruckMaintenanceRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import sv.timdev.dto.TruckMonitoringPageResponse;
import sv.timdev.dto.TruckMonitoringStatusDTO;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TruckMaintenanceService {
    private final TruckMaintenanceRepository repository;
    private final sv.timdev.repository.TruckRepository trucks;
    private final ApplicationEventPublisher events;
    private final sv.timdev.repository.UserRepository users;
    private final sv.timdev.repository.TruckMaintenanceHistoryRepository histories;
    private final ApplicationSettingService settings;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private UserRecordRealtimeNotifier realtimeNotifier;

    public record ImportResult(int inserted) {
    }

    public record StatusChanged(Long id, String plate, TruckMaintenanceType type, TruckMaintenanceStatus previous,
            TruckMaintenanceStatus status, String actor, LocalDateTime changedAt, LocalDate openedDate, String reason) {
    }

    public void validate(TruckMaintenance f) {
        f.setDepartment(sv.timdev.util.TruckMaintenanceDuplicateKey.department(f.getDepartment()));
        f.setIntervalKm(normalizeKm(f.getIntervalKm()));
        f.setCurrentKm(normalizeKm(f.getCurrentKm()));
        f.setLastChangeKm(normalizeKm(f.getLastChangeKm()));
        f.setNextRange(normalizeKm(f.getNextRange()));
        if (f.getMaintenanceType() == null)
            throw new IllegalArgumentException("Maintenance type is required.");
        if (f.getRequestDate() == null || f.getTruck() == null || f.getTruck().getId() == null)
            throw new IllegalArgumentException("Request date and truck are required.");
        if (f.getIntervalKm() == null || f.getIntervalKm().signum() <= 0 || f.getCurrentKm() == null
                || f.getCurrentKm().signum() < 0 || f.getLastChangeKm() == null || f.getLastChangeKm().signum() < 0)
            throw new IllegalArgumentException("Enter a positive interval and nonnegative KM values.");
        if (f.getNextRange() == null)
            f.setNextRange(normalizeKm(f.getLastChangeKm().add(f.getIntervalKm())));
        if (f.getNextRange().signum() < 0)
            throw new IllegalArgumentException("Next range must be nonnegative.");
        if ((f.getDepartment() != null && f.getDepartment().length() > 255)
                || (f.getModel() != null && f.getModel().length() > 255))
            throw new IllegalArgumentException("Text fields must not exceed 255 characters.");
    }

    @Transactional
    public TruckMaintenance save(Long id, TruckMaintenance input, String actor) {
        if (input.getTruck() == null || input.getTruck().getId() == null)
            throw new IllegalArgumentException("Select an existing truck.");
        var duplicateFields = settings.maintenanceDuplicateFields();
        var truck = trucks.findById(input.getTruck().getId())
                .orElseThrow(() -> new IllegalArgumentException("Selected truck does not exist."));
        validate(input);
        input.refreshDuplicateKey();
        TruckMaintenance f = id == null ? new TruckMaintenance() : repository.lockById(id).orElseThrow();
        var truckIds = new java.util.TreeSet<Long>();
        truckIds.add(truck.getId());
        if (f.getTruck() != null)
            truckIds.add(f.getTruck().getId());
        trucks.lockForMaintenance(new ArrayList<>(truckIds));
        if (!duplicateFields.isEmpty())
            requireExactAvailable(input, id, duplicateFields);
        var history = id == null ? new sv.timdev.entity.TruckMaintenanceHistory()
                : histories.findByTruckMaintenanceId(id).orElseThrow(() -> new IllegalStateException(
                        "Maintenance history is missing. Apply the history migration first."));
        if (id == null || history.isActive())
            requireAvailable(truck.getId(), input.getMaintenanceType(), id);
        if (id == null) {
            f.setCreatedBy(users.findByUsername(actor)
                    .orElseThrow(() -> new IllegalArgumentException("Creating user no longer exists.")));
            f.setCreatedAt(java.time.LocalDateTime.now(java.time.ZoneId.of("Asia/Phnom_Penh")));
        }
        f.setMaintenanceType(input.getMaintenanceType());
        f.setRequestDate(input.getRequestDate());
        f.setTruck(truck);
        f.setModel(input.getModel());
        f.setYear(input.getYear());
        f.setDepartment(input.getDepartment());
        f.setIntervalKm(input.getIntervalKm());
        f.setCurrentKm(input.getCurrentKm());
        f.setLastChangeDate(input.getLastChangeDate());
        f.setLastChangeKm(input.getLastChangeKm());
        f.setNextRange(input.getNextRange());
        f.refreshDuplicateKey();
        var saved = repository.save(f);
        history.setTruckMaintenance(saved);
        history.setTruck(truck);
        history.setMaintenanceType(saved.getMaintenanceType());
        histories.save(history);
        publishRealtime(id == null ? "CREATED" : "UPDATED", saved);
        return saved;
    }

    @Transactional
    public int deleteSelected(List<Long> ids) {
        if (ids == null || ids.isEmpty())
            throw new IllegalArgumentException("Select records to delete.");
        var distinct = ids.stream().distinct().sorted().toList();
        var records = repository.lockSelected(distinct);
        if (records.size() != distinct.size())
            throw new IllegalArgumentException(
                    "A selected record no longer exists. Refresh and select again. Nothing was deleted.");
        records.forEach(r -> histories.deleteByTruckMaintenanceId(r.getId()));
        histories.flush();
        repository.deleteAll(records);
        records.forEach(r -> publishRealtime("DELETED", r));
        return records.size();
    }

    @Transactional
    public void changeStatus(Long id, TruckMaintenanceStatus status, String reason, LocalDate date, String actor,
            boolean admin) {
        TruckMaintenance f = repository.lockById(id).orElseThrow();
        if (!admin && (f.getStatus() != TruckMaintenanceStatus.CLOSED || status != TruckMaintenanceStatus.OPENED))
            throw new IllegalStateException("Users can only open a closed record. Rollback is not allowed.");
        if (f.getStatus() == status)
            throw new IllegalStateException("This record already has that status.");
        trucks.lockForMaintenance(List.of(f.getTruck().getId()));
        var history = histories.findByTruckMaintenanceId(id).orElseThrow(
                () -> new IllegalStateException("Maintenance history is missing. Apply the history migration first."));
        if (status == TruckMaintenanceStatus.CLOSED) {
            requireAvailable(f.getTruck().getId(), f.getMaintenanceType(), id);
            resumeOrStartGarageReminders(history);
        }
        if (status == TruckMaintenanceStatus.OPENED) {
            if (reason == null || reason.isBlank() || reason.trim().length() > 1000 || date == null)
                throw new IllegalArgumentException("Opening requires a reason (up to 1000 characters) and a date.");
            var user = users.findByUsername(actor)
                    .orElseThrow(() -> new IllegalArgumentException("Opening user no longer exists."));
            f.setOpeningReason(reason.trim());
            f.setOpenedDate(date);
            f.setOpenedBy(user);
        }
        history.setActive(status == TruckMaintenanceStatus.CLOSED);
        histories.save(history);
        var previous = f.getStatus();
        f.setStatus(status);
        f.setChangedAt(java.time.LocalDateTime.now(java.time.ZoneId.of("Asia/Phnom_Penh")));
        repository.save(f);
        boolean opened = status == TruckMaintenanceStatus.OPENED;
        events.publishEvent(new StatusChanged(id, f.getTruck().getLicensePlate(), f.getMaintenanceType(), previous,
                status, actor, f.getChangedAt(), opened ? f.getOpenedDate() : null, opened ? f.getOpeningReason() : null));
        publishRealtime("STATUS_CHANGED", f);
    }

    // Called under the truck lock before reactivating an OPENED record.
    private void resumeOrStartGarageReminders(TruckMaintenanceHistory history) {
        var rows = histories.findForTruckStatuses(List.of(history.getTruck().getId()));
        var closed = rows.stream().filter(h -> h.isActive()
                && h.getTruckMaintenance().getStatus() == TruckMaintenanceStatus.CLOSED).findFirst();
        if (closed.isEmpty()) {
            boolean otherOpened = rows.stream().anyMatch(h -> h.getMaintenanceType() != history.getMaintenanceType()
                    && h.getTruckMaintenance().getStatus() == TruckMaintenanceStatus.OPENED);
            if (otherOpened) history.setGarageReminderCycle(UUID.randomUUID().toString());
            return;
        }

        // Joining an ongoing cycle must not revive receipts from before the reset.
        var active = closed.get();
        String cycle = active.getGarageReminderCycle();
        if (cycle != null) {
            history.setGarageReminderCycle(cycle);
            active.getGarageDeliveries().stream().filter(d -> cycle.equals(d.cycle()))
                    .forEach(history.getGarageDeliveries()::add);
        }
    }

    @Transactional
    public int importWorkbook(InputStream stream) throws IOException {
        return importWorkbookWithResult(stream).inserted();
    }

    @Transactional
    public ImportResult importWorkbookWithResult(InputStream stream) throws IOException {
        return importWorkbookWithResult(stream, null);
    }

    @Transactional
    public ImportResult importWorkbookWithResult(InputStream stream, String actor) throws IOException {
        var duplicateFields = settings.maintenanceDuplicateFields();
        boolean checkDuplicates = !duplicateFields.isEmpty();
        var creator = actor == null ? null
                : users.findByUsername(actor)
                        .orElseThrow(() -> new IllegalArgumentException("Importing user no longer exists."));
        var createdAt = java.time.LocalDateTime.now(java.time.ZoneId.of("Asia/Phnom_Penh"));
        List<TruckMaintenance> records = new ArrayList<>();
        Map<String, Integer> seen = new HashMap<>();
        Map<TruckMaintenance, Integer> rowNumbers = new IdentityHashMap<>();
        int parsed = 0;
        try (Workbook wb = WorkbookFactory.create(stream)) {
            Sheet sheet = wb.getSheetAt(0);
            DataFormatter formatter = new DataFormatter(Locale.ENGLISH);
            FormulaEvaluator evaluator = wb.getCreationHelper().createFormulaEvaluator();
            String[] headers = { "#", "Date of Request", null, "Model", "Year", null, "KM for Fats Change",
                    "Current KM", "Last Fats Change Date", "Last Fats Change KM", "Next Range", "KM Balance" };
            Row header = sheet.getRow(0);
            if (header == null)
                throw new IllegalArgumentException("Missing template header.");
            Map<Integer, String> maintenanceHeaders = Map.of(6, "Maintenance Interval KM", 8, "Last Maintenance Date",
                    9, "Last Maintenance KM");
            for (int c = 0; c < headers.length; c++) {
                String label = formatter.formatCellValue(header.getCell(c)).trim();
                if (headers[c] != null && !headers[c].equalsIgnoreCase(label)
                        && !label.equalsIgnoreCase(maintenanceHeaders.getOrDefault(c, headers[c])))
                    throw new IllegalArgumentException(
                            "Unexpected column " + (c + 1) + ". Use the Truck Maintenance template.");
            }
            String truckHeader = formatter.formatCellValue(header.getCell(2)).trim();
            boolean usesTruckId = "Truck ID".equalsIgnoreCase(truckHeader);
            if (!usesTruckId && !"License Plate".equalsIgnoreCase(truckHeader))
                throw new IllegalArgumentException("Column 3 must be Truck ID (or License Plate for older reports).");
            boolean hasTypeColumn = !formatter.formatCellValue(header.getCell(12)).isBlank();
            if (hasTypeColumn
                    && !"Maintenance Type".equalsIgnoreCase(formatter.formatCellValue(header.getCell(12)).trim()))
                throw new IllegalArgumentException("Column 13 must be Maintenance Type.");
            if (sheet.getLastRowNum() > 10000)
                throw new IllegalArgumentException("Import at most 10,000 rows at a time.");
            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                if (row == null)
                    continue;
                boolean blank = true;
                for (int c = 1; c < (hasTypeColumn ? 13 : 12); c++)
                    if (!formatter.formatCellValue(row.getCell(c), evaluator).isBlank())
                        blank = false;
                if (blank)
                    continue;
                try {
                    TruckMaintenance f = new TruckMaintenance();
                    f.setCreatedBy(creator);
                    f.setCreatedAt(createdAt);
                    if (hasTypeColumn)
                        f.setMaintenanceType(sv.timdev.enums.TruckMaintenanceType
                                .fromExcel(formatter.formatCellValue(row.getCell(12), evaluator)));
                    f.setRequestDate(date(row.getCell(1), formatter));
                    if (usesTruckId) {
                        BigDecimal value = number(row.getCell(2), formatter, evaluator);
                        if (value == null)
                            throw new IllegalArgumentException("Truck ID is required.");
                        f.setTruck(
                                trucks.findById(value.longValueExact()).orElseThrow(() -> new IllegalArgumentException(
                                        "Truck ID does not exist. Select a truck from the Trucks sheet.")));
                    } else {
                        String plate = formatter.formatCellValue(row.getCell(2), evaluator).trim();
                        f.setTruck(trucks.findByLicensePlate(plate).orElseThrow(() -> new IllegalArgumentException(
                                "No existing truck matches license plate " + plate + ". Add it to Trucks first.")));
                    }
                    f.setModel(formatter.formatCellValue(row.getCell(3), evaluator));
                    String year = formatter.formatCellValue(row.getCell(4), evaluator).trim();
                    if (!year.isEmpty())
                        f.setYear(new BigDecimal(year.replace(",", "")).intValueExact());
                    f.setDepartment(formatter.formatCellValue(row.getCell(5), evaluator));
                    f.setIntervalKm(number(row.getCell(6), formatter, evaluator));
                    f.setCurrentKm(number(row.getCell(7), formatter, evaluator));
                    f.setLastChangeDate(date(row.getCell(8), formatter));
                    f.setLastChangeKm(number(row.getCell(9), formatter, evaluator));
                    f.setNextRange(number(row.getCell(10), formatter, evaluator));
                    validate(f);
                    f.refreshDuplicateKey();
                    parsed++;
                    Integer firstRow = seen
                            .putIfAbsent(sv.timdev.util.TruckMaintenanceDuplicateKey.of(f, duplicateFields), i + 1);
                    if (checkDuplicates && firstRow != null)
                        throw new IllegalArgumentException("Duplicate of row " + firstRow + " in this file.");
                    records.add(f);
                    rowNumbers.put(f, i + 1);
                } catch (Exception e) {
                    throw new IllegalArgumentException(
                            "Import rejected. No records imported. Row " + (i + 1) + ": " + e.getMessage());
                }
            }
        }
        if (parsed == 0)
            throw new IllegalArgumentException("No records found.");
        var pairs = new HashMap<String, Integer>();
        var truckIds = records.stream().map(r -> r.getTruck().getId()).distinct().sorted().toList();
        trucks.lockForMaintenance(truckIds);
        for (var r : records) {
            var pair = r.getTruck().getId() + ":" + r.getMaintenanceType().name();
            var firstRow = pairs.putIfAbsent(pair, rowNumbers.get(r));
            if (firstRow != null)
                throw new IllegalArgumentException("Import rejected. No records imported. Row " + rowNumbers.get(r)
                        + ": Truck " + r.getTruck().getLicensePlate() + " already has a "
                        + r.getMaintenanceType().getDisplayName() + " entry on row " + firstRow + " in this file.");
            try {
                if (checkDuplicates)
                    requireExactAvailable(r, null, duplicateFields);
                requireAvailable(r.getTruck().getId(), r.getMaintenanceType(), null);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException(
                        "Import rejected. No records imported. Row " + rowNumbers.get(r) + ": " + e.getMessage());
            }
        }
        if (!records.isEmpty()) {
            repository.saveAll(records);
            for (var r : records) {
                var history = new sv.timdev.entity.TruckMaintenanceHistory();
                history.setTruckMaintenance(r);
                history.setTruck(r.getTruck());
                history.setMaintenanceType(r.getMaintenanceType());
                histories.save(history);
            }
        }
        if (!records.isEmpty()) {
            publishRealtime("IMPORTED", records.get(0));
        }
        return new ImportResult(records.size());
    }

    private void publishRealtime(String action, TruckMaintenance record) {
        if (realtimeNotifier != null && record != null) {
            realtimeNotifier.publish("TRUCK_MAINTENANCE", action, record.getTruck(),
                    record.getStatus() != null ? record.getStatus().name() : null);
        }
    }

    private void requireExactAvailable(TruckMaintenance input, Long id,
            java.util.Set<sv.timdev.enums.TruckMaintenanceDuplicateField> fields) {
        boolean duplicate = repository.exists((root, query, cb) -> {
            var predicates = new ArrayList<jakarta.persistence.criteria.Predicate>();
            if (id != null)
                predicates.add(cb.notEqual(root.get("id"), id));
            for (var field : fields) {
                if (field == sv.timdev.enums.TruckMaintenanceDuplicateField.TRUCK) {
                    predicates.add(cb.equal(root.get("truck").get("id"), input.getTruck().getId()));
                    continue;
                }
                if (field == sv.timdev.enums.TruckMaintenanceDuplicateField.DEPARTMENT) {
                    predicates.add(
                            cb.equal(cb.trim(cb.coalesce(root.<String>get("department"), "")), input.getDepartment()));
                    continue;
                }
                Object value = switch (field) {
                    case REQUEST_DATE -> input.getRequestDate();
                    case INTERVAL_KM -> input.getIntervalKm();
                    case CURRENT_KM -> input.getCurrentKm();
                    case LAST_CHANGE_DATE -> input.getLastChangeDate();
                    case LAST_CHANGE_KM -> input.getLastChangeKm();
                    case NEXT_RANGE -> input.getNextRange();
                    case MAINTENANCE_TYPE -> input.getMaintenanceType();
                    default -> throw new IllegalStateException();
                };
                predicates.add(value == null ? cb.isNull(root.get(field.getProperty()))
                        : cb.equal(root.get(field.getProperty()), value));
            }
            return cb.and(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
        });
        if (duplicate)
            throw new IllegalArgumentException(
                    "A maintenance record matching all selected duplicate-check fields already exists in the database.");
    }

    private void requireAvailable(Long truckId, sv.timdev.enums.TruckMaintenanceType type, Long maintenanceId) {
        histories.findByTruckIdAndMaintenanceTypeAndActiveTrue(truckId, type).ifPresent(history -> {
            if (!Objects.equals(history.getTruckMaintenance().getId(), maintenanceId))
                throw new IllegalArgumentException("This truck already has an active " + type.getDisplayName()
                        + " maintenance record. Another entry is not allowed.");
        });
    }

    private BigDecimal normalizeKm(BigDecimal value) {
        if (value == null)
            return null;
        BigDecimal normalized = value.setScale(3, java.math.RoundingMode.HALF_UP);
        if (normalized.precision() > 16)
            throw new IllegalArgumentException("KM values must fit 13 whole digits and 3 decimal places.");
        return normalized;
    }

    private BigDecimal number(Cell c, DataFormatter fmt, FormulaEvaluator eval) {
        if (c != null && c.getCellType() == CellType.NUMERIC)
            return BigDecimal.valueOf(c.getNumericCellValue());
        if (c != null && c.getCellType() == CellType.FORMULA) {
            var value = eval.evaluate(c);
            if (value.getCellType() == CellType.NUMERIC)
                return BigDecimal.valueOf(value.getNumberValue());
        }
        String s = fmt.formatCellValue(c, eval).trim().replace(",", "");
        return s.isEmpty() ? null : new BigDecimal(s);
    }

    private LocalDate date(Cell c, DataFormatter fmt) {
        if (c == null || fmt.formatCellValue(c).isBlank())
            return null;
        if (c.getCellType() == CellType.NUMERIC)
            return c.getLocalDateTimeCellValue().toLocalDate();
        String s = fmt.formatCellValue(c).trim();
        for (String p : List.of("yyyy-MM-dd", "MMM dd, yyyy", "MMM d, yyyy", "dd-MMM-yy", "d-MMM-yy", "M/d/yyyy"))
            try {
                return LocalDate.parse(s, DateTimeFormatter.ofPattern(p, Locale.ENGLISH));
            } catch (DateTimeParseException ignored) {
            }
        throw new IllegalArgumentException("Invalid date: " + s);
    }

    @Transactional(readOnly = true)
    public TruckMonitoringPageResponse<TruckMonitoringStatusDTO> getMonitoringStatuses(
            LocalDate targetRequestDate,
            LocalDate targetStartDate,
            LocalDate targetEndDate,
            String department,
            sv.timdev.enums.TruckMaintenanceType targetType,
            sv.timdev.enums.TruckMaintenanceStatus targetStatus,
            String licensePlate,
            String sortBy,
            String direction,
            int page,
            int size) {
        Sort.Direction dir = "desc".equalsIgnoreCase(direction) ? Sort.Direction.DESC : Sort.Direction.ASC;
        String normalizedSort = sortBy != null ? sortBy.trim() : "licensePlate";
        String property = switch (normalizedSort.toLowerCase(Locale.ROOT)) {
            case "licenseplate", "truck.licenseplate", "plate" -> "truck.licensePlate";
            case "requestdate", "requesteddate", "date" -> "requestDate";
            case "department", "dept" -> "department";
            case "maintenancetype", "type" -> "maintenanceType";
            case "status", "staus" -> "status";
            case "currentkm", "current" -> "currentKm";
            case "intervalkm", "interval" -> "intervalKm";
            case "lastchangekm" -> "lastChangeKm";
            case "lastchangedate" -> "lastChangeDate";
            case "nextrange", "next" -> "nextRange";
            case "model" -> "model";
            case "year", "vehicleyear" -> "year";
            case "openeddate" -> "openedDate";
            case "createdat" -> "createdAt";
            case "id" -> "id";
            default -> "truck.licensePlate";
        };
        Sort sort = Sort.by(dir, property).and(Sort.by(Sort.Direction.DESC, "id"));
        int p = Math.max(0, page);
        int s = size <= 0 ? 20 : Math.min(size, 500);
        Pageable pageable = PageRequest.of(p, s, sort);

        Specification<TruckMaintenance> spec = (root, query, cb) -> {
            if (query != null && query.getResultType() != Long.class && query.getResultType() != long.class) {
                root.fetch("truck", jakarta.persistence.criteria.JoinType.LEFT);
            }
            List<jakarta.persistence.criteria.Predicate> predicates = new ArrayList<>();

            if (targetRequestDate != null) {
                predicates.add(cb.equal(root.get("requestDate"), targetRequestDate));
            }
            if (targetStartDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("requestDate"), targetStartDate));
            }
            if (targetEndDate != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("requestDate"), targetEndDate));
            }
            if (department != null && !department.isBlank()) {
                String deptPattern = "%" + department.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.like(cb.lower(root.get("department")), deptPattern));
            }
            if (targetType != null) {
                predicates.add(cb.equal(root.get("maintenanceType"), targetType));
            }
            if (targetStatus != null) {
                predicates.add(cb.equal(root.get("status"), targetStatus));
            }
            if (licensePlate != null && !licensePlate.isBlank()) {
                String platePattern = "%" + licensePlate.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.like(cb.lower(root.get("truck").get("licensePlate")), platePattern));
            }

            return cb.and(predicates.toArray(new jakarta.persistence.criteria.Predicate[0]));
        };

        Page<TruckMaintenance> pageResult = repository.findAll(spec, pageable);
        List<Long> recordIds = pageResult.getContent().stream().map(TruckMaintenance::getId).toList();
        Map<Long, LocalDateTime> garageArrivals = recordIds.isEmpty() ? Map.of()
                : histories.findByTruckMaintenanceIdIn(recordIds).stream()
                        .filter(h -> h.getGarageArrivedAt() != null)
                        .collect(Collectors.toMap(
                                h -> h.getTruckMaintenance().getId(),
                                TruckMaintenanceHistory::getGarageArrivedAt,
                                (existing, replacement) -> existing));

        List<TruckMonitoringStatusDTO> dtoList = pageResult.getContent().stream()
                .map(entity -> TruckMonitoringStatusDTO.fromEntity(entity, garageArrivals.get(entity.getId())))
                .toList();

        return new TruckMonitoringPageResponse<>(
                true,
                dtoList,
                pageResult.getNumber(),
                pageResult.getSize(),
                pageResult.getTotalElements(),
                pageResult.getTotalPages(),
                pageResult.isFirst(),
                pageResult.isLast(),
                pageResult.isEmpty(),
                pageResult.getNumberOfElements(),
                normalizedSort,
                direction != null ? direction.toLowerCase(Locale.ROOT) : "asc");
    }
}
