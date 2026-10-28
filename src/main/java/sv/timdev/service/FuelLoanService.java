package sv.timdev.service;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.HashMap;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.ss.usermodel.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import sv.timdev.dto.FuelLoanRequest;
import sv.timdev.dto.CompanyTruckFuelBalance;
import sv.timdev.dto.FuelLoanUsageViewDTO;
import sv.timdev.dto.Status;
import sv.timdev.entity.CompanyTruck;
import sv.timdev.entity.CompanySmallTruck;
import sv.timdev.entity.SmallTruckFuelLoanUsage;
import sv.timdev.entity.FuelLoan;
import sv.timdev.entity.FuelLoanUsage;
import sv.timdev.enums.FuelLoanStatus;
import sv.timdev.enums.ClearStatus;
import sv.timdev.entity.Truck;
import sv.timdev.dto.FuelLoanTruckOption;
import sv.timdev.repository.TruckRepository;
import sv.timdev.repository.FuelLoanRepository;
import sv.timdev.repository.FuelLoanUsageRepository;
import sv.timdev.repository.CompanyTruckRepository;

@Service
public class FuelLoanService {
    @org.springframework.beans.factory.annotation.Autowired
    private sv.timdev.repository.CompanySmallTruckRepository companySmallTruckRepository;
    @org.springframework.beans.factory.annotation.Autowired
    private sv.timdev.repository.SmallTruckFuelLoanUsageRepository smallUsageRepository;
    private final FuelLoanRepository repository;
    private final AuditLogService auditLogService;
    private final ObjectMapper mapper;
    private final TruckRepository truckRepository;
    private final CompanyTruckRepository companyTruckRepository;
    private final FuelLoanUsageRepository usageRepository;

    public FuelLoanService(FuelLoanRepository repository, AuditLogService auditLogService, ObjectMapper mapper,
            TruckRepository truckRepository, CompanyTruckRepository companyTruckRepository,
            FuelLoanUsageRepository usageRepository) {
        this.repository = repository;
        this.auditLogService = auditLogService;
        this.mapper = mapper;
        this.truckRepository = truckRepository;
        this.companyTruckRepository = companyTruckRepository;
        this.usageRepository = usageRepository;
    }

    @Transactional(readOnly = true)
    public Page<FuelLoan> list(LocalDate startDate, LocalDate endDate, String query, FuelLoanStatus status, Pageable pageable) {
        String trimmedQuery = query == null ? null : query.trim();
        if (trimmedQuery != null && trimmedQuery.isEmpty()) {
            trimmedQuery = null;
        }
        return repository.findFiltered(startDate, endDate, trimmedQuery, status, pageable);
    }

    @Transactional(readOnly = true)
    public Page<FuelLoan> list(String query, int page) {
        return list(null, null, query, null,
                PageRequest.of(Math.max(0, page), 20, Sort.by(Sort.Direction.DESC, "date", "id")));
    }

    @Transactional(readOnly = true)
    public List<FuelLoan> exportLoans(LocalDate startDate, LocalDate endDate, String query, FuelLoanStatus status,
                                      String scope, int page, String sizeParam, List<Long> ids) {
        if ("selected".equals(scope)) {
            if (ids == null || ids.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select valid records first.");
            }
            List<Long> distinctIds = ids.stream().filter(Objects::nonNull).distinct().toList();
            var rows = repository.findAllWithTruckByIdIn(distinctIds);
            if (rows.size() != distinctIds.size()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Some selected records no longer exist. Refresh the list.");
            }
            return rows;
        }
        return range(scope, page, sizeParam, p -> list(startDate, endDate, query, status, p));
    }

    private List<FuelLoan> range(String scope, int page, String sizeValue, Function<Pageable, Page<FuelLoan>> query) {
        if (page < 0 || !Set.of("page", "first", "last").contains(scope)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid export scope or page.");
        }
        int size = TruckIndexOperations.pageSize(sizeValue);
        boolean all = size == Integer.MAX_VALUE;
        long start = all || scope.equals("first") ? 0 : (long) page * size;
        long end = all || scope.equals("last") ? Long.MAX_VALUE : ((long) page + 1) * size;
        List<FuelLoan> rows = new ArrayList<>();
        while (start < end) {
            int batch = (int) Math.min(200, end - start);
            var result = query.apply(new FuelLoanOffsetPage(start, batch));
            rows.addAll(result.getContent());
            start += result.getNumberOfElements();
            if (result.isEmpty() || start >= result.getTotalElements()) {
                break;
            }
        }
        return rows;
    }

    private record FuelLoanOffsetPage(long offset, int size) implements Pageable {
        public int getPageNumber() { return (int) Math.min(Integer.MAX_VALUE, offset / size); }
        public int getPageSize() { return size; }
        public long getOffset() { return offset; }
        public Sort getSort() { return Sort.by(Sort.Direction.DESC, "date", "id"); }
        public Pageable next() { return new FuelLoanOffsetPage(offset + size, size); }
        public Pageable previousOrFirst() { return new FuelLoanOffsetPage(Math.max(0, offset - size), size); }
        public Pageable first() { return new FuelLoanOffsetPage(0, size); }
        public Pageable withPage(int page) { return new FuelLoanOffsetPage((long) page * size, size); }
        public boolean hasPrevious() { return offset > 0; }
    }

    @Transactional
    public FuelLoan create(FuelLoanRequest request, String username) {
        validateQuantity(request.getQuantity());
        if (request.getDate() == null)
            throw new IllegalArgumentException("Date is required");
        if (request.getTruckId() == null)
            throw new IllegalArgumentException("Select a truck");
        Truck truck = truckRepository.findById(request.getTruckId())
                .orElseThrow(() -> new IllegalArgumentException("Selected truck no longer exists"));
        truckRepository.lockForFuelLoanCalculation(List.of(truck.getId()));
        FuelLoan loan = save(new ImportRow(request.getDate(), truck, request.getQuantity()), username, "MANUAL");
        calculateTruckBalances(truck.getId(), username);
        return loan;
    }

    @Transactional
    public int importExcel(InputStream input, String username) throws IOException {
        List<ImportRow> requests = parseExcel(input);
        List<Long> truckIds = requests.stream().map(row -> row.truck().getId()).distinct().sorted().toList();
        truckRepository.lockForFuelLoanCalculation(truckIds);
        requests.forEach(request -> save(request, username, "EXCEL"));
        truckIds.forEach(truckId -> calculateTruckBalances(truckId, username));
        return requests.size();
    }

    private List<ImportRow> parseExcel(InputStream input) throws IOException {
        try (Workbook workbook = WorkbookFactory.create(input)) {
            if (workbook.getNumberOfSheets() == 0)
                throw new IllegalArgumentException("Workbook has no sheets");
            Sheet sheet = workbook.getSheetAt(0);
            DataFormatter formatter = new DataFormatter(Locale.ROOT);
            Row header = sheet.getRow(0);
            int dateColumn = -1;
            int plateColumn = -1;
            int quantityColumn = -1;
            if (header != null) {
                for (Cell cell : header) {
                    String label = formatter.formatCellValue(cell).trim();
                    if (label.equalsIgnoreCase("Date")) {
                        if (dateColumn >= 0)
                            throw new IllegalArgumentException("Duplicate Date column");
                        dateColumn = cell.getColumnIndex();
                    }
                    if (label.equalsIgnoreCase("Quantity")) {
                        if (quantityColumn >= 0)
                            throw new IllegalArgumentException("Duplicate Quantity column");
                        quantityColumn = cell.getColumnIndex();
                    }
                    if (label.equalsIgnoreCase("License Plate")) {
                        if (plateColumn >= 0)
                            throw new IllegalArgumentException("Duplicate License Plate column");
                        plateColumn = cell.getColumnIndex();
                    }
                }
            }
            if (dateColumn < 0 || plateColumn < 0 || quantityColumn < 0) {
                throw new IllegalArgumentException("First row must contain Date, License Plate and Quantity headers");
            }
            if (sheet.getLastRowNum() > 10000)
                throw new IllegalArgumentException("Import is limited to 10,000 rows");
            List<ImportRow> requests = new ArrayList<>();
            List<String> errors = new ArrayList<>();
            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                if (row == null)
                    continue;
                Cell date = row.getCell(dateColumn);
                Cell plate = row.getCell(plateColumn);
                Cell quantity = row.getCell(quantityColumn);
                if (formatter.formatCellValue(date).isBlank() && formatter.formatCellValue(plate).isBlank()
                        && formatter.formatCellValue(quantity).isBlank())
                    continue;
                try {
                    if ((date != null && date.getCellType() == CellType.FORMULA)
                            || (plate != null && plate.getCellType() == CellType.FORMULA)
                            || (quantity != null && quantity.getCellType() == CellType.FORMULA)) {
                        throw new IllegalArgumentException("Use values, not formulas");
                    }
                    BigDecimal quantityValue = readQuantity(quantity, formatter);
                    LocalDate dateValue = readDate(date, formatter);
                    String licensePlate = formatter.formatCellValue(plate).trim();
                    if (licensePlate.isBlank())
                        throw new IllegalArgumentException("License plate is required");
                    Truck truck = truckRepository.findByLicensePlate(licensePlate)
                            .orElseThrow(() -> new IllegalArgumentException(
                                    "Truck not found for license plate: " + licensePlate));
                    requests.add(new ImportRow(dateValue, truck, quantityValue));
                } catch (IllegalArgumentException exception) {
                    errors.add("Row " + (i + 1) + ": " + exception.getMessage());
                    if (errors.size() == 20)
                        break;
                }
            }
            if (!errors.isEmpty())
                throw new IllegalArgumentException(String.join("; ", errors) + ". No records were imported.");
            if (requests.isEmpty())
                throw new IllegalArgumentException("No data rows found");
            return requests;
        }
    }

    private BigDecimal readQuantity(Cell cell, DataFormatter formatter) {
        try {
            BigDecimal quantity = cell != null && cell.getCellType() == CellType.NUMERIC
                    ? BigDecimal.valueOf(cell.getNumericCellValue())
                    : new BigDecimal(formatter.formatCellValue(cell).trim());
            validateQuantity(quantity);
            return quantity;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Quantity must be a positive number with up to 2 decimal places");
        }
    }

    private void validateQuantity(BigDecimal quantity) {
        if (quantity == null || quantity.signum() <= 0) {
            throw new IllegalArgumentException("Quantity must be greater than zero");
        }
        BigDecimal normalized = quantity.stripTrailingZeros();
        if (normalized.scale() > 2 || normalized.precision() - normalized.scale() > 10) {
            throw new IllegalArgumentException("Quantity allows up to 10 digits and 2 decimal places");
        }
    }

    private LocalDate readDate(Cell cell, DataFormatter formatter) {
        if (cell != null && cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)
                && DateUtil.isValidExcelDate(cell.getNumericCellValue())) {
            return cell.getLocalDateTimeCellValue().toLocalDate();
        }
        try {
            return LocalDate.parse(formatter.formatCellValue(cell).trim());
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("Date must be an Excel date or YYYY-MM-DD");
        }
    }

    @Transactional(readOnly = true)
    public Page<FuelLoanTruckOption> searchTrucks(String query, int page) {
        return truckRepository.findByLicensePlateContainingIgnoreCase(query == null ? "" : query.trim(),
                PageRequest.of(Math.max(0, page), 20, Sort.by("licensePlate", "id")))
                .map(truck -> new FuelLoanTruckOption(truck.getId(), truck.getLicensePlate()));
    }

    @Transactional(readOnly = true)
    public FuelLoanTruckOption truckOption(Long id) {
        return id == null ? null
                : truckRepository.findById(id)
                        .map(truck -> new FuelLoanTruckOption(truck.getId(), truck.getLicensePlate())).orElse(null);
    }

    private FuelLoan findLoan(Long id) {
        return repository.findById(id).orElseThrow(() -> new IllegalArgumentException("Fuel loan not found"));
    }

    @Transactional(readOnly = true)
    public FuelLoanRequest editForm(Long id) {
        FuelLoan loan = findLoan(id);
        FuelLoanRequest form = new FuelLoanRequest();
        form.setDate(loan.getDate());
        form.setTruckId(loan.getTruck().getId());
        form.setQuantity(loan.getQuantity());
        return form;
    }

    @Transactional
    public void update(Long id, FuelLoanRequest request, String username) {
        validateQuantity(request.getQuantity());
        if (request.getDate() == null)
            throw new IllegalArgumentException("Date is required");
        if (request.getTruckId() == null)
            throw new IllegalArgumentException("Select a truck");
        Truck truck = truckRepository.findById(request.getTruckId())
                .orElseThrow(() -> new IllegalArgumentException("Selected truck no longer exists"));
        FuelLoan loan = findLoan(id);
        Long previousTruckId = loan.getTruck().getId();
        truckRepository.lockForFuelLoanCalculation(java.util.stream.Stream.of(previousTruckId, truck.getId())
                .distinct().sorted().toList());
        String before = snapshot(loan);
        releaseUsage(loan);
        loan.setDate(request.getDate());
        loan.setTruck(truck);
        loan.setQuantity(request.getQuantity());
        loan.setBalance(request.getQuantity());
        loan.setStatus(FuelLoanStatus.PENDING);
        repository.save(loan);
        auditLogService.log("UPDATE", "FuelLoan", id, before, snapshot(loan), username,
                null, null, "Fuel loan updated");
        calculateTruckBalances(previousTruckId, username);
        if (!previousTruckId.equals(truck.getId()))
            calculateTruckBalances(truck.getId(), username);
    }

    @Transactional
    public void delete(Long id, String username) {
        FuelLoan loan = findLoan(id);
        Long truckId = loan.getTruck().getId();
        truckRepository.lockForFuelLoanCalculation(List.of(truckId));
        companyTruckRepository.findUsedByFuelLoanForUpdate(id).stream()
                .filter(record -> record.getStatus() == Status.DEDUCTED)
                .findFirst().ifPresent(record -> {
                    throw new IllegalArgumentException("Cannot delete fuel loan: company truck record #"
                            + record.getId() + " is DEDUCTED.");
                });
        if (smallUsageRepository != null && smallUsageRepository.findByFuelLoan_Id(id).stream()
                .anyMatch(usage -> usage.getCompanySmallTruck().getStatus() == Status.DEDUCTED)) {
            throw new IllegalArgumentException("Cannot delete fuel loan: small truck record is DEDUCTED.");
        }
        String before = snapshot(loan);
        releaseUsage(loan);
        repository.delete(loan);
        auditLogService.log("DELETE", "FuelLoan", id, before, null, username,
                null, null, "Fuel loan deleted");
        calculateTruckBalances(truckId, username);
    }

    @Transactional
    public int deleteMultiple(List<Long> ids, String username) {
        if (ids == null || ids.isEmpty()) {
            return 0;
        }
        List<Long> distinctIds = ids.stream().filter(Objects::nonNull).distinct().toList();
        Set<Long> blocked = deletionBlockedLoanIds(distinctIds);
        if (!blocked.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    blocked.size() + " selected record(s) cannot be deleted because linked company trucks are DEDUCTED.");
        }
        for (Long id : distinctIds) {
            delete(id, username);
        }
        return distinctIds.size();
    }

    @Transactional(readOnly = true)
    public Set<Long> deletionBlockedLoanIds(List<Long> loanIds) {
        if (loanIds.isEmpty())
            return Set.of();
        Set<Long> blocked = new java.util.HashSet<>(
                usageRepository.findLoanIdsByCompanyTruckStatus(loanIds, Status.DEDUCTED));
        if (smallUsageRepository != null)
            blocked.addAll(smallUsageRepository.findLoanIdsByCompanySmallTruckStatus(loanIds, Status.DEDUCTED));
        return Set.copyOf(blocked);
    }

    @Transactional(readOnly = true)
    public FuelLoanUsageViewDTO usageDetails(Long id) {
        FuelLoan loan = findLoan(id);
        List<FuelLoanUsageViewDTO.Usage> usages = usageRepository.findByFuelLoan_IdOrderByCompanyTruck_IdAscIdAsc(id)
                .stream().map(usage -> {
                    CompanyTruck record = usage.getCompanyTruck();
                    return new FuelLoanUsageViewDTO.Usage(record.getId(), record.getTruck().getLicensePlate(),
                            record.getDate(), record.getTotalDestination(), record.getStatus(),
                            usage.getQuantity(), usage.getCreatedBy(), usage.getCreatedAt());
                }).toList();
        usages = new ArrayList<>(usages);
        if (smallUsageRepository != null) {
            for (SmallTruckFuelLoanUsage usage : smallUsageRepository
                    .findByFuelLoan_IdOrderByCompanySmallTruck_IdAscIdAsc(id)) {
                CompanySmallTruck record = usage.getCompanySmallTruck();
                usages.add(new FuelLoanUsageViewDTO.Usage(record.getId(), record.getTruck().getLicensePlate(),
                        record.getDate(), "[Small truck] " + record.getTotalDestination(), record.getStatus(),
                        usage.getQuantity(), usage.getCreatedBy(), usage.getCreatedAt()));
            }
        }
        BigDecimal totalUsed = usages.stream().map(FuelLoanUsageViewDTO.Usage::quantity)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        boolean deleteBlocked = usages.stream().anyMatch(usage -> usage.companyTruckStatus() == Status.DEDUCTED);
        return new FuelLoanUsageViewDTO(loan.getId(), loan.getTruck().getLicensePlate(), loan.getDate(),
                loan.getQuantity(), loan.getBalance(), totalUsed, loan.getStatus(), deleteBlocked, usages);
    }

    @Transactional
    public void calculateBalance(Long id, String username) {
        FuelLoan loan = findLoan(id);
        calculateForTruck(loan.getTruck().getId(), username);
    }

    @Transactional
    public void calculateForTruck(Long truckId, String username) {
        truckRepository.lockForFuelLoanCalculation(List.of(truckId));
        calculateTruckBalances(truckId, username);
    }

    @Transactional
    public void synchronizeCompanyTruckLoans(CompanyTruck record, Long previousTruckId, String username) {
        List<Long> truckIds = java.util.stream.Stream.of(previousTruckId, record.getTruck().getId())
                .distinct().sorted().toList();
        truckRepository.lockForFuelLoanCalculation(truckIds);
        // Check linked loan statuses before clearing usage. A completed linked
        // loan protects every deduction on this record from edit recalculation.
        if (record.getStatus() == Status.PENDING) {
            List<FuelLoanUsage> usages = usageRepository.findByCompanyTruck_IdOrderByFuelLoan_IdAsc(record.getId());
            boolean hasCompletedLoan = usages.stream()
                    .anyMatch(usage -> usage.getFuelLoan().getStatus() == FuelLoanStatus.COMPLETED);
            if (!usages.isEmpty() && !hasCompletedLoan) {
                Map<Long, FuelLoan> affectedLoans = new java.util.LinkedHashMap<>();
                usages.forEach(usage -> affectedLoans.put(usage.getFuelLoan().getId(), usage.getFuelLoan()));
                deleteUsage(usages);
                for (FuelLoan loan : affectedLoans.values()) {
                    updateBalance(loan,
                            loan.getQuantity().subtract(totalRetainedUsage(loan.getId())).max(BigDecimal.ZERO),
                            username,
                            "Fuel loan usage released for edited company truck record #" + record.getId());
                }
            }
        }
        truckIds.forEach(truckId -> calculateTruckBalances(truckId, username));
    }

    @Transactional(readOnly = true)
    public List<Long> trucksWithClearedLoanAllocations() {
        Set<Long> ids = new java.util.TreeSet<>(usageRepository.findTruckIdsWithClearedUsage());
        if (smallUsageRepository != null)
            ids.addAll(smallUsageRepository.findTruckIdsWithClearedUsage());
        return List.copyOf(ids);
    }

    private void releaseClearedAllocations(Long truckId, String username) {
        var bigUsage = usageRepository.findClearedUsageByTruckId(truckId);
        var smallUsage = smallUsageRepository == null ? List.<SmallTruckFuelLoanUsage>of()
                : smallUsageRepository.findClearedUsageByTruckId(truckId);
        if (bigUsage.isEmpty() && smallUsage.isEmpty())
            return;
        Map<Long, FuelLoan> affected = new java.util.TreeMap<>();
        bigUsage.forEach(usage -> affected.put(usage.getFuelLoan().getId(), usage.getFuelLoan()));
        smallUsage.forEach(usage -> affected.put(usage.getFuelLoan().getId(), usage.getFuelLoan()));
        // Usage entities are Envers-audited. Delete and flush before recomputing the
        // balance, including loans previously completed by a now-cleared record.
        if (!bigUsage.isEmpty())
            deleteUsage(bigUsage);
        if (!smallUsage.isEmpty())
            deleteSmallUsage(smallUsage);
        for (FuelLoan loan : affected.values()) {
            updateBalance(loan, loan.getQuantity().subtract(totalRetainedUsage(loan.getId())).max(BigDecimal.ZERO),
                    username, "Fuel loan allocation released from CLEARED truck records");
        }
    }

    private void calculateTruckBalances(Long truckId, String username) {
        releaseClearedAllocations(truckId, username);
        List<CompanyTruck> records = companyTruckRepository.findByTruck_IdAndStatusOrderByIdAsc(truckId, Status.PENDING)
                .stream().filter(record -> record.getClearStatus() != ClearStatus.CLEARED).toList();
        // Snapshot eligibility before allocating. An eligible record may cover
        // multiple loans in this calculation, but completed usage blocks later runs.
        Set<Long> completedRecordIds = records.isEmpty() ? Set.of()
                : Set.copyOf(usageRepository.findCompanyTruckIdsByLoanStatus(
                        records.stream().map(CompanyTruck::getId).toList(), FuelLoanStatus.COMPLETED));
        List<FuelLoan> loans = repository.findByTruck_IdAndStatusNotOrderByIdAsc(truckId, FuelLoanStatus.COMPLETED);
        Map<Long, BigDecimal> usedByRecord = usedQuantities(records);
        int recordIndex = 0;
        // Keep using the current record for later loans until its available oil
        // is exhausted. Include persisted usage so repeated calculations are safe.
        for (FuelLoan loan : loans) {
            if (loan.getStatus() == FuelLoanStatus.COMPLETED)
                continue;
            BigDecimal quantity = loan.getQuantity();
            if (quantity == null || quantity.signum() <= 0)
                continue;
            BigDecimal remaining = loan.getBalance();
            while (remaining.signum() > 0 && recordIndex < records.size()) {
                CompanyTruck record = records.get(recordIndex);
                if (completedRecordIds.contains(record.getId())) {
                    recordIndex++;
                    continue;
                }
                Double oils = record.getTotalOilsChange();
                if (oils == null || !Double.isFinite(oils) || oils <= 0) {
                    recordIndex++;
                    continue;
                }
                BigDecimal availableOil = BigDecimal.valueOf(oils).setScale(2, RoundingMode.HALF_UP)
                        .subtract(usedByRecord.getOrDefault(record.getId(), BigDecimal.ZERO));
                if (availableOil.signum() <= 0) {
                    recordIndex++;
                    continue;
                }
                BigDecimal used = availableOil.min(remaining);
                usageRepository.save(new FuelLoanUsage(loan, record, used, username));
                usedByRecord.merge(record.getId(), used, BigDecimal::add);
                remaining = remaining.subtract(used);
                if (used.compareTo(availableOil) == 0)
                    recordIndex++;
            }
            updateBalance(loan, remaining, username, "Fuel loan balance calculated from pending company truck records");
        }
        if (companySmallTruckRepository != null)
            calculateSmallTruckBalances(truckId, username);
    }

    @Transactional
    public void synchronizeCompanySmallTruckLoans(CompanySmallTruck record, Long previousTruckId, String username) {
        List<Long> truckIds = java.util.stream.Stream.of(previousTruckId, record.getTruck().getId())
                .distinct().sorted().toList();
        truckRepository.lockForFuelLoanCalculation(truckIds);
        // Check linked loan statuses before clearing usage. A completed linked
        // loan protects every deduction on this record from edit recalculation.
        if (record.getStatus() == Status.PENDING) {
            List<SmallTruckFuelLoanUsage> usages = smallUsageRepository
                    .findByCompanySmallTruck_IdOrderByFuelLoan_IdAsc(record.getId());
            boolean hasCompletedLoan = usages.stream()
                    .anyMatch(usage -> usage.getFuelLoan().getStatus() == FuelLoanStatus.COMPLETED);
            if (!usages.isEmpty() && !hasCompletedLoan) {
                Map<Long, FuelLoan> affectedLoans = new java.util.LinkedHashMap<>();
                usages.forEach(usage -> affectedLoans.put(usage.getFuelLoan().getId(), usage.getFuelLoan()));
                deleteSmallUsage(usages);
                for (FuelLoan loan : affectedLoans.values()) {
                    updateBalance(loan,
                            loan.getQuantity().subtract(totalRetainedUsage(loan.getId())).max(BigDecimal.ZERO),
                            username,
                            "Fuel loan usage released for edited company truck record #" + record.getId());
                }
            }
        }
        truckIds.forEach(truckId -> calculateTruckBalances(truckId, username));
    }

    private void calculateSmallTruckBalances(Long truckId, String username) {
        List<CompanySmallTruck> records = companySmallTruckRepository
                .findByTruck_IdAndStatusOrderByIdAsc(truckId, Status.PENDING)
                .stream().filter(record -> record.getClearStatus() != ClearStatus.CLEARED).toList();
        // Snapshot eligibility before allocating. An eligible record may cover
        // multiple loans in this calculation, but completed usage blocks later runs.
        Set<Long> completedRecordIds = records.isEmpty() ? Set.of()
                : Set.copyOf(smallUsageRepository.findCompanySmallTruckIdsByLoanStatus(
                        records.stream().map(CompanySmallTruck::getId).toList(), FuelLoanStatus.COMPLETED));
        List<FuelLoan> loans = repository.findByTruck_IdAndStatusNotOrderByIdAsc(truckId, FuelLoanStatus.COMPLETED);
        Map<Long, BigDecimal> usedByRecord = smallUsedQuantities(records);
        int recordIndex = 0;
        // Keep using the current record for later loans until its available oil
        // is exhausted. Include persisted usage so repeated calculations are safe.
        for (FuelLoan loan : loans) {
            if (loan.getStatus() == FuelLoanStatus.COMPLETED)
                continue;
            BigDecimal quantity = loan.getQuantity();
            if (quantity == null || quantity.signum() <= 0)
                continue;
            BigDecimal remaining = loan.getBalance();
            while (remaining.signum() > 0 && recordIndex < records.size()) {
                CompanySmallTruck record = records.get(recordIndex);
                if (completedRecordIds.contains(record.getId())) {
                    recordIndex++;
                    continue;
                }
                Double oils = record.getTotalOilsChange();
                if (oils == null || !Double.isFinite(oils) || oils <= 0) {
                    recordIndex++;
                    continue;
                }
                BigDecimal availableOil = BigDecimal.valueOf(oils).setScale(2, RoundingMode.HALF_UP)
                        .subtract(usedByRecord.getOrDefault(record.getId(), BigDecimal.ZERO));
                if (availableOil.signum() <= 0) {
                    recordIndex++;
                    continue;
                }
                BigDecimal used = availableOil.min(remaining);
                smallUsageRepository.save(new SmallTruckFuelLoanUsage(loan, record, used, username));
                usedByRecord.merge(record.getId(), used, BigDecimal::add);
                remaining = remaining.subtract(used);
                if (used.compareTo(availableOil) == 0)
                    recordIndex++;
            }
            updateBalance(loan, remaining, username, "Fuel loan balance calculated from pending company truck records");
        }
    }

    private BigDecimal totalRetainedUsage(Long loanId) {
        BigDecimal used = usageRepository.findByFuelLoan_Id(loanId).stream()
                .map(FuelLoanUsage::getQuantity).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (smallUsageRepository != null)
            used = used.add(smallUsageRepository.findByFuelLoan_Id(loanId).stream()
                    .map(SmallTruckFuelLoanUsage::getQuantity).reduce(BigDecimal.ZERO, BigDecimal::add));
        return used;
    }

    private void updateBalance(FuelLoan loan, BigDecimal remaining, String username, String description) {
        FuelLoanStatus status = remaining.signum() == 0 ? FuelLoanStatus.COMPLETED
                : remaining.compareTo(loan.getQuantity()) < 0 ? FuelLoanStatus.PARTIAL : FuelLoanStatus.PENDING;
        if (loan.getBalance() == null || loan.getBalance().compareTo(remaining) != 0 || loan.getStatus() != status) {
            String before = snapshot(loan);
            loan.setBalance(remaining);
            loan.setStatus(status);
            repository.save(loan);
            auditLogService.log("UPDATE", "FuelLoan", loan.getId(), before, snapshot(loan), username,
                    null, null, description);
        }
    }

    private void releaseUsage(FuelLoan loan) {
        deleteUsage(usageRepository.findByFuelLoan_Id(loan.getId()));
        if (smallUsageRepository != null)
            deleteSmallUsage(smallUsageRepository.findByFuelLoan_Id(loan.getId()));
    }

    private void deleteSmallUsage(List<SmallTruckFuelLoanUsage> usages) {
        smallUsageRepository.deleteAll(usages);
        smallUsageRepository.flush();
    }

    private void deleteUsage(List<FuelLoanUsage> usages) {
        usageRepository.deleteAll(usages);
        // Flush before deleting the parent or querying available oil again.
        usageRepository.flush();
    }

    private Map<Long, BigDecimal> usedQuantities(List<CompanyTruck> records) {
        Map<Long, BigDecimal> result = new HashMap<>();
        if (!records.isEmpty()) {
            usageRepository.sumByCompanyTruckIds(records.stream().map(CompanyTruck::getId).toList())
                    .forEach(total -> result.put(total.getCompanyTruckId(), total.getQuantity()));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public Map<Long, CompanyTruckFuelBalance> companyTruckBalances(List<CompanyTruck> records) {
        Map<Long, BigDecimal> used = usedQuantities(records);
        Map<Long, CompanyTruckFuelBalance> balances = new HashMap<>();
        records.forEach(record -> {
            // A loan can span several records; show only this record's applied quantity.
            BigDecimal usedQuantity = used.getOrDefault(record.getId(), BigDecimal.ZERO);
            balances.put(record.getId(), CompanyTruckFuelBalance.from(
                    record.getTotalOilsChange(), usedQuantity, usedQuantity));
        });
        return balances;
    }

    private Map<Long, BigDecimal> smallUsedQuantities(List<CompanySmallTruck> records) {
        Map<Long, BigDecimal> result = new HashMap<>();
        if (!records.isEmpty()) {
            smallUsageRepository.sumByCompanySmallTruckIds(records.stream().map(CompanySmallTruck::getId).toList())
                    .forEach(total -> result.put(total.getCompanySmallTruckId(), total.getQuantity()));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public Map<Long, CompanyTruckFuelBalance> companySmallTruckBalances(List<CompanySmallTruck> records) {
        Map<Long, BigDecimal> used = smallUsedQuantities(records);
        Map<Long, CompanyTruckFuelBalance> balances = new HashMap<>();
        records.forEach(record -> {
            // A loan can span several records; show only this record's applied quantity.
            BigDecimal usedQuantity = used.getOrDefault(record.getId(), BigDecimal.ZERO);
            balances.put(record.getId(), CompanyTruckFuelBalance.from(
                    record.getTotalOilsChange(), usedQuantity, usedQuantity));
        });
        return balances;
    }

    private String snapshot(FuelLoan loan) {
        try {
            Map<String, Object> values = new java.util.LinkedHashMap<>();
            values.put("date", loan.getDate().toString());
            values.put("truckId", loan.getTruck().getId());
            values.put("licensePlate", loan.getTruck().getLicensePlate());
            values.put("quantity", loan.getQuantity());
            values.put("balance", loan.getBalance());
            values.put("status", loan.getStatus());
            values.put("source", loan.getSource());
            values.put("createdBy", loan.getCreatedBy());
            values.put("createdAt", loan.getCreatedAt() == null ? null : loan.getCreatedAt().toString());
            return mapper.writeValueAsString(values);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to record fuel loan audit", exception);
        }
    }

    private record ImportRow(LocalDate date, Truck truck, BigDecimal quantity) {
    }

    private FuelLoan save(ImportRow request, String username, String source) {
        FuelLoan loan = new FuelLoan();
        loan.setDate(request.date());
        loan.setTruck(request.truck());
        loan.setQuantity(request.quantity());
        loan.setBalance(request.quantity());
        loan.setStatus(FuelLoanStatus.PENDING);
        loan.setCreatedAt(LocalDateTime.now());
        loan.setCreatedBy(username);
        loan.setSource(source);
        repository.save(loan);
        auditLogService.log("CREATE", "FuelLoan", loan.getId(), null, snapshot(loan), username,
                null, null, "Fuel loan created via " + source);
        return loan;
    }
}
