package sv.timdev.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import sv.timdev.dto.CompanyTruckRequestDTO;
import sv.timdev.util.CompanyTruckExcelReader;
import sv.timdev.dto.Measurement;
import sv.timdev.dto.Status;
import sv.timdev.entity.CompanyTruck;
import sv.timdev.entity.Destination;
import sv.timdev.entity.DestinationSetting;
import sv.timdev.entity.Truck;
import sv.timdev.entity.User;
import sv.timdev.enums.ReviseStatus;
import sv.timdev.repository.CompanyTruckRepository;
import sv.timdev.repository.DestinationRepository;
import sv.timdev.repository.DestinationSettingRepository;
import sv.timdev.repository.MeasurementRepository;
import sv.timdev.repository.TruckRepository;
import sv.timdev.repository.UserRepository;

@Service
public class CompanyTruckService {

    @Autowired
    private CompanyTruckRepository repository;
    @Autowired
    private TruckRepository truckRepository;
    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DestinationRepository destinationRepository;

    @Autowired
    private DestinationSettingRepository destinationSettingRepository;

    @Autowired
    private MeasurementRepository measurementRepository;

    @Autowired
    private sv.timdev.repository.FuelLoanUsageRepository fuelLoanUsageRepository;

    @Autowired
    private FuelLoanService fuelLoanService;

    @Autowired
    private TemporaryCompanyTruckMatchingService temporaryMatchingService;

    @Autowired
    private DeliveryOrderAttachmentStorage deliveryOrderStorage;

    public List<CompanyTruck> getAllTrucks() {
        return repository.findAll();
    }

    public CompanyTruck getTruckById(Long id) {
        return repository.findById(id).orElse(null);
    }

    @Autowired
    private FuelDistanceSync distanceSync;

    public FuelDistanceSync.PageStatus distanceStatus(List<CompanyTruck> records) {
        return distanceSync.pageStatus("BIG-", records.stream()
                .map(CompanyTruck::getId).toList());
    }

    // Repository.save commits the deduction before the outbound HTTP request.
    public FuelDistanceSync.Result saveDeduction(CompanyTruck truck) {
        saveTruck(truck);
        return distanceSync.syncDeduction(truck);
    }

    public CompanyTruck saveTruck(CompanyTruck truck) {
        return repository.save(truck);
    }

    public CompanyTruck updateTruck(Long id, CompanyTruck updatedTruck) {
        return repository.findById(id).map(truck -> {
            truck.setDate(updatedTruck.getDate());
            truck.setDeductionDate(updatedTruck.getDeductionDate());
            truck.setTruck(updatedTruck.getTruck());
            truck.setTotalDestination(updatedTruck.getTotalDestination());
            truck.setTotalKm(updatedTruck.getTotalKm());
            truck.setAverage(updatedTruck.getAverage());
            truck.setMeasurement(updatedTruck.getMeasurement());
            truck.setLitreQuantity(updatedTruck.getLitreQuantity());
            truck.setUpdatedBy(updatedTruck.getUpdatedBy());
            truck.setUpdatedAt(updatedTruck.getUpdatedAt());
            return repository.save(truck);
        }).orElse(null);
    }

    @Transactional
    public CompanyTruck createTruck(CompanyTruckRequestDTO dto) {
        requireTruckAndDate(dto);
        truckRepository.lockForFuelLoanCalculation(List.of(dto.getTruckId()));
        Destination destination = validateDestination(dto, null);
        CompanyTruck truck = convertToEntity(dto);
        truck.setCreatedAt(LocalDateTime.now());
        truck.setOtherOils(dto.getOtherOils());
        truck.setTotalOilsChange(dto.getTotalOilsChange());

        truck.setDestination(destination);
        if (dto.getMeasurementId() != null) {
            sv.timdev.entity.Measurement measurementEntity = measurementRepository
                    .findById(dto.getMeasurementId())
                    .orElse(null);

            if (measurementEntity != null) {
                // Convert entity name (English) to enum
                Measurement measurementEnum = Measurement.fromName(measurementEntity.getName());

                if (measurementEnum != null) {
                    truck.setMeasurement(measurementEnum);
                } else {
                    truck.setMeasurement(null);
                }
            }
        }

        CompanyTruck saved = repository.save(truck);
        completeDestination(destination);
        temporaryMatchingService.synchronize(saved);
        fuelLoanService.calculateForTruck(dto.getTruckId(), loanCalculationUsername(truck.getCreatedBy()));
        return saved;
    }

    @Transactional
    public CompanyTruck updateTruck(Long id, CompanyTruckRequestDTO dto) {
        CompanyTruck existing = getTruckById(id);
        requireNotRevised(existing);
        requireTruckAndDate(dto);
        Long previousTruckId = existing.getTruck().getId();
        truckRepository.lockForFuelLoanCalculation(java.util.stream.Stream.of(previousTruckId, dto.getTruckId())
                .distinct().sorted().toList());

        Destination destination = validateDestination(dto, existing);
        Destination previousDestination = linkedOrLegacyDestination(existing);
        User userUpdate = userRepository.findById(dto.getUpdatedBy()).orElse(null);
        existing.setDate(dto.getDate());
        existing.setDeductionDate(dto.getDeductionDate());
        existing.setTruck(truckRepository.findById(dto.getTruckId()).orElseThrow());
        existing.setTotalDestination(dto.getTotalDestination());
        existing.setTotalKm(dto.getTotalKm());
        existing.setAverage(dto.getAverage());
        existing.setLitreQuantity(dto.getLitreQuantity());
        existing.setNote(dto.getNote());
        existing.setOtherOils(dto.getOtherOils());
        existing.setTotalOilsChange(dto.getTotalOilsChange());
        existing.setUpdatedAt(LocalDateTime.now());
        existing.setUpdatedBy(userUpdate != null ? userUpdate : null);

        existing.setDestination(destination);
        if (dto.getMeasurementId() != null) {
            sv.timdev.entity.Measurement measurementEntity = measurementRepository
                    .findById(dto.getMeasurementId())
                    .orElse(null);

            if (measurementEntity != null) {
                // Convert entity name (English) to enum
                Measurement measurementEnum = Measurement.fromName(measurementEntity.getName());

                if (measurementEnum != null) {
                    existing.setMeasurement(measurementEnum);
                } else {
                    existing.setMeasurement(null);
                }
            }
        }

        CompanyTruck saved = repository.save(existing);
        completeDestination(destination);
        if (previousDestination != null && !previousDestination.getId().equals(destination.getId())) {
            releaseUnusedDestination(previousDestination);
        }
        temporaryMatchingService.synchronize(saved);
        String username = loanCalculationUsername(userUpdate);
        fuelLoanService.synchronizeCompanyTruckLoans(saved, previousTruckId, username);
        return saved;
    }

    public CompanyTruck convertToEntity(CompanyTruckRequestDTO dto) {
        CompanyTruck truck = new CompanyTruck();

        User user = userRepository.findById(dto.getCreatedBy()).orElse(null);
        // User userUpdate = userRepository.findById(dto.getUpdatedBy()).orElse(null);

        truck.setDate(dto.getDate());
        truck.setDeductionDate(dto.getDeductionDate());
        truck.setTruck(truckRepository.findById(dto.getTruckId()).orElseThrow());
        truck.setTotalDestination(dto.getTotalDestination());
        truck.setTotalKm(dto.getTotalKm());
        truck.setAverage(dto.getAverage());
        truck.setMeasurement(dto.getMeasurement());
        truck.setLitreQuantity(dto.getLitreQuantity());
        truck.setNote(dto.getNote());
        truck.setOtherOils(dto.getOtherOils());
        truck.setTotalOilsChange(dto.getTotalOilsChange());
        truck.setCreatedAt(dto.getCreatedAt());
        truck.setUpdatedAt(dto.getUpdatedAt());
        truck.setCreatedBy(user);
        // truck.setUpdatedBy(userUpdate != null ? userUpdate : null);
        return truck;
    }

    public CompanyTruckRequestDTO convertToDto(CompanyTruck entity) {
        CompanyTruckRequestDTO dto = new CompanyTruckRequestDTO();
        dto.setId(entity.getId());
        dto.setDate(entity.getDate());
        dto.setDeductionDate(entity.getDeductionDate());
        dto.setDestinationId(entity.getDestination() != null ? entity.getDestination().getId() : null);
        dto.setTruckId(entity.getTruck() != null ? entity.getTruck().getId() : null);
        dto.setTotalDestination(entity.getTotalDestination());
        dto.setTotalKm(entity.getTotalKm());
        dto.setAverage(entity.getAverage());
        dto.setMeasurement(entity.getMeasurement());
        dto.setLitreQuantity(entity.getLitreQuantity());
        dto.setNote(entity.getNote());
        dto.setOtherOils(entity.getOtherOils());
        dto.setTotalOilsChange(entity.getTotalOilsChange());
        dto.setCreatedAt(entity.getCreatedAt());
        dto.setUpdatedAt(entity.getUpdatedAt());
        dto.setCreatedBy(entity.getCreatedBy() != null ? entity.getCreatedBy().getId() : null);
        dto.setUpdatedBy(entity.getUpdatedBy() != null ? entity.getUpdatedBy().getId() : null);
        return dto;
    }

    @Transactional
    public void deleteTruck(Long id) {
        deleteById(id);
    }

    public void validateDelete(Long id) {
        requireNotRevised(getTruckById(id));
        if (fuelLoanUsageRepository.existsByCompanyTruck_Id(id)) {
            throw new IllegalStateException("This record has fuel loan usage. Edit or delete the linked loans first.");
        }
    }

    // Fetch all trucks
    public List<CompanyTruck> getAll() {
        return repository.findAll();
    }

    public List<CompanyTruck> getAllWIthSort(Sort sort) {
        return repository.findAll(sort);
    }

    public List<CompanyTruck> findByLicensePlateContaining(String licensePlate, Sort sort) {
        return repository.findByTruck_LicensePlateContaining(licensePlate, sort);
    }

    public Page<CompanyTruck> findByFilterQueriesPage(LocalDate startDate, LocalDate endDate, String query,
            Pageable pageable) {

        return repository.findByFilterQueriesPage(startDate, endDate, query, pageable);
    }

    public Page<CompanyTruck> findPendingUserRecords(LocalDate startDate, LocalDate endDate, String query,
            Pageable pageable) {
        return repository.findPageByEntryDateAndStatus(startDate, endDate, query, pageable, Status.PENDING);
    }

    public Page<CompanyTruck> findByFilterQueriesPageAndStatus(LocalDate startDate, LocalDate endDate, String query,
            Pageable pageable, Status status) {

        return repository.findByFilterQueriesPageAndStatus(startDate, endDate, query, pageable, status);
    }

    public Page<CompanyTruck> findReportWithLicensePlate(LocalDate startDate, LocalDate endDate, String query,
            String licensePlate, Pageable pageable, Status status) {
        return repository.findReportWithLicensePlate(startDate, endDate, query,
                licensePlate == null ? null : licensePlate.trim(), pageable, status);
    }

    public Page<CompanyTruck> findIndexFiltered(LocalDate startDate, LocalDate endDate, String query,
            String licensePlate, Pageable pageable, Status status, sv.timdev.enums.ReviseStatus reviseStatus,
            sv.timdev.enums.ClearStatus clearStatus, FuelDistanceSync.State syncStatus) {
        if (reviseStatus == null && clearStatus == null && syncStatus == null)
            return findReportWithLicensePlate(startDate, endDate, query, licensePlate, pageable, status);
        return repository.findIndexFiltered(startDate, endDate, query, licensePlate, pageable, status, reviseStatus, clearStatus,
                syncStatus == null ? null : syncStatus.name());
    }

    public List<CompanyTruck> findByFilterQueriesList(LocalDate startDate, LocalDate endDate, String query,
            Pageable pageable) {

        return repository.findByFilterQueriesList(startDate, endDate, query, pageable);
    }

    public List<CompanyTruck> findByFilterQueriesListAndSort(LocalDate startDate, LocalDate endDate, String query,
            Sort sort) {

        return repository.findByFilterQueriesListAndSort(startDate, endDate, query, sort);
    }

    public List<CompanyTruck> findByFilterQueriesListAndSortAndStatus(LocalDate startDate, LocalDate endDate,
            String query, Sort sort, Status status) {

        return repository.findByFilterQueriesListAndSortAndStatus(startDate, endDate, query, sort, status);
    }

    // Fetch all with pagination
    public Page<CompanyTruck> getAllWithPageable(Pageable pageable) {
        return repository.findAll(pageable);
    }

    // Filter by license plate (non-paginated)
    public List<CompanyTruck> findByLicensePlateContaining(String licensePlate) {
        return repository.findByTruck_LicensePlateContainingIgnoreCase(licensePlate);
    }

    public List<CompanyTruck> findByStatus(Status status) {
        return repository.findByStatus(status);
    }

    public List<CompanyTruck> findByLicensePlateAndStatus(String licensePlate, Status status) {
        return repository
                .findByLicensePlateContainingAndStatus(licensePlate, status);
    }

    public Page<CompanyTruck> findByStatusWithPageable(Status status, Pageable pageable) {
        return repository.findByStatus(status, pageable);
    }

    public Page<CompanyTruck> findByLicensePlateAndStatusWithPageable(
            String licensePlate, Status status, Pageable pageable) {

        return repository
                .findByLicensePlateContainingAndStatus(licensePlate, status, pageable);
    }

    public Page<CompanyTruck> findByLicensePlateAndStatusInWithPageable(
            String licensePlate, List<Status> statuses, Pageable pageable) {

        return repository.findByLicensePlateContainingAndStatusIn(
                licensePlate, statuses, pageable);
    }

    // Filter by license plate (paginated)
    public Page<CompanyTruck> findByLicensePlateContainingWithPageable(String licensePlate, Pageable pageable) {
        return repository.findByTruck_LicensePlateContainingIgnoreCase(licensePlate, pageable);
    }

    public Page<CompanyTruck> findByTruckLicensePlateWithTruckWithPageable(String licensePlate, Pageable pageable) {
        return repository.findByTruckLicensePlateWithTruck(licensePlate, pageable);
    }

    public boolean isExistsByTruckAndDate(Truck companyTruck, LocalDate date) {
        boolean exists = repository.existsByTruckAndDate(companyTruck, date);
        if (exists) {
            return true;
        }
        return false;
    }

    public CompanyTruck findByTruckAndDate(Truck truck, LocalDate date) {
        return repository.findByTruckAndDate(truck, date).orElse(null);
    }

    public Optional<CompanyTruck> findById(Long id) {
        return repository.findById(id);
    }

    @Transactional
    public void deleteById(Long id) {
        validateDelete(id);
        var record = repository.findById(id).orElseThrow();
        truckRepository.lockForFuelLoanCalculation(List.of(record.getTruck().getId()));
        Destination destination = linkedOrLegacyDestination(record);
        String attachmentKey = record.getDeliveryOrder() != null ? record.getDeliveryOrder().getAttachmentKey() : null;
        temporaryMatchingService.release(id);
        repository.deleteById(id);
        if (destination != null)
            releaseUnusedDestination(destination);
        if (attachmentKey != null) {
            String key = attachmentKey;
            org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                    new org.springframework.transaction.support.TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            deliveryOrderStorage.delete(key);
                        }
                    });
        }
    }

    public List<CompanyTruckRequestDTO> readExcel(MultipartFile file) {
        return readImportRows(file).stream().map(CompanyTruckExcelReader.ImportRow::dto).toList();
    }

    private List<CompanyTruckExcelReader.ImportRow> readImportRows(MultipartFile file) {
        try {
            var rows = CompanyTruckExcelReader.read(file);
            for (var row : rows) {
                String error = row.error();
                if (error == null) {
                    var dto = row.dto();
                    if (dto.getDate() == null)
                        error = "Date is required";
                    else if (dto.getLicensePlate() == null || dto.getLicensePlate().isBlank())
                        error = "License plate is required";
                    else if (dto.getLitreQuantity() == null)
                        error = "Litre quantity is required";
                }
                if (error != null)
                    throw new IllegalArgumentException("Row " + row.number() + ": " + error);
            }
            return rows;
        } catch (java.io.IOException ex) {
            throw new IllegalArgumentException("Error reading Excel file: " + ex.getMessage(), ex);
        }
    }

    /**
     * Validate the entire upload before saving; any failure rolls back the whole
     * import.
     */
    @Transactional
    public int importExcel(MultipartFile file, User user) {
        var rows = readImportRows(file);
        if (rows.isEmpty())
            throw new IllegalArgumentException("No records found. Enter data from row 6.");
        for (var row : rows) {
            try {
                resolveImportTruck(row.dto());
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException("Row " + row.number() + ": " + ex.getMessage(), ex);
            }
        }
        truckRepository.lockForFuelLoanCalculation(rows.stream().map(row -> row.dto().getTruckId())
                .distinct().sorted().toList());
        List<Destination> destinations = new ArrayList<>();
        java.util.Map<Long, Integer> seen = new java.util.HashMap<>();
        for (var row : rows) {
            try {
                Destination destination = validateDestination(row.dto(), null);
                Integer earlierRow = seen.putIfAbsent(destination.getId(), row.number());
                if (earlierRow != null) {
                    throw new IllegalArgumentException(
                            "Duplicate data: same date, truck and destination as row " + earlierRow);
                }
                destinations.add(destination);
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException("Row " + row.number() + ": " + ex.getMessage(), ex);
            }
        }
        for (int i = 0; i < rows.size(); i++) {
            persistImportedTruck(rows.get(i).dto(), destinations.get(i), user);
        }
        return rows.size();
    }

    @Transactional
    public void saveTruckFromExcel(CompanyTruckRequestDTO dto, User user) {
        resolveImportTruck(dto);
        truckRepository.lockForFuelLoanCalculation(List.of(dto.getTruckId()));
        Destination destination = validateDestination(dto, null);
        persistImportedTruck(dto, destination, user);
    }

    private void resolveImportTruck(CompanyTruckRequestDTO dto) {
        if (dto.getLicensePlate() == null || dto.getLicensePlate().isBlank()) {
            throw new IllegalArgumentException("License plate is required");
        }
        Truck truck = truckRepository.findByLicensePlate(dto.getLicensePlate().trim())
                .orElseThrow(() -> new IllegalArgumentException("Truck not found: " + dto.getLicensePlate()));
        dto.setTruckId(truck.getId());
    }

    private void persistImportedTruck(CompanyTruckRequestDTO dto, Destination destination, User user) {
        dto.setLitreQuantity(dto.getLitreQuantity() != null ? Math.round(dto.getLitreQuantity()) : 0.0);
        dto.setTotalOilsChange(dto.getTotalOilsChange() != null ? Math.round(dto.getTotalOilsChange()) : 0.0);
        dto.setCreatedBy(user.getId());
        CompanyTruck companyTruck = convertToEntity(dto);
        companyTruck.setCreatedBy(user);
        companyTruck.setDestination(destination);
        companyTruck.markImported();
        repository.save(companyTruck);
        completeDestination(destination);
        temporaryMatchingService.synchronize(companyTruck);
        fuelLoanService.calculateForTruck(dto.getTruckId(), loanCalculationUsername(user));
    }

    private void requireTruckAndDate(CompanyTruckRequestDTO dto) {

        if (dto.getTruckId() == null)
            throw new IllegalArgumentException("Truck is required");
        if (dto.getDate() == null)
            throw new IllegalArgumentException("Date is required");
    }

    private Destination validateDestination(CompanyTruckRequestDTO dto, CompanyTruck existing) {
        requireTruckAndDate(dto);
        if (dto.getTotalDestination() == null || dto.getTotalDestination().isBlank()) {
            throw new IllegalArgumentException("Destination code or name is required");
        }
        String value = dto.getTotalDestination().trim();
        List<DestinationSetting> settings = destinationSettingRepository.findByCodeOrName(value);
        if (settings.isEmpty())
            throw new IllegalArgumentException("Destination Setting not found for code or name: " + value);
        if (settings.size() != 1)
            throw new IllegalArgumentException("Ambiguous Destination Setting code or name: " + value);
        DestinationSetting setting = settings.get(0);
        List<Destination> matches = destinationRepository.findByDateAndTruckIdAndSettingId(
                dto.getDate(), dto.getTruckId(), setting.getId());
        String description = "date: " + dto.getDate() + ", truck ID: " + dto.getTruckId()
                + ", destination: " + setting.getCode() + " / " + setting.getName();
        if (matches.isEmpty())
            throw new IllegalArgumentException("No destination found for " + description);
        if (matches.size() != 1)
            throw new IllegalArgumentException("Duplicate destinations found for " + description);
        Destination destination = matches.get(0);
        if (dto.getDestinationId() != null && !dto.getDestinationId().equals(destination.getId())) {
            throw new IllegalArgumentException("Selected destination does not match " + description);
        }
        if (!sameText(destination.getCode(), setting.getCode())
                || !sameText(destination.getName(), setting.getName())) {
            throw new IllegalArgumentException(
                    "Destination code and name do not match Destination Settings for " + description);
        }
        boolean duplicate = repository.findAllByDateAndTruck_Id(dto.getDate(), dto.getTruckId()).stream()
                .filter(record -> existing == null || !record.getId().equals(existing.getId()))
                .anyMatch(record -> matchesDestination(record, setting));
        // if (duplicate) throw new IllegalArgumentException("Duplicate company truck
        // report for " + description);
        boolean sameExistingDestination = existing != null
                && java.util.Objects.equals(existing.getDate(), dto.getDate())
                && existing.getTruck() != null && existing.getTruck().getId().equals(dto.getTruckId())
                && matchesDestination(existing, setting);
        if (destination.getStatus() == Status.COMPLETED && !sameExistingDestination) {
            throw new IllegalArgumentException("Destination already COMPLETED for " + description);
        }
        dto.setDestinationId(destination.getId());
        dto.setTotalDestination(setting.getName());
        return destination;
    }

    private boolean matchesDestination(CompanyTruck record, DestinationSetting setting) {
        if (setting == null)
            return false;
        Destination linked = record.getDestination();
        return (linked != null && linked.getSetting() != null && setting.getId().equals(linked.getSetting().getId()))
                || sameText(record.getTotalDestination(), setting.getCode())
                || sameText(record.getTotalDestination(), setting.getName());
    }

    private boolean sameText(String left, String right) {
        return left != null && right != null && left.trim().equalsIgnoreCase(right.trim());
    }

    private Destination linkedOrLegacyDestination(CompanyTruck record) {
        if (record.getDestination() != null)
            return record.getDestination();
        if (record.getDate() == null || record.getTruck() == null || record.getTotalDestination() == null
                || record.getTotalDestination().isBlank())
            return null;
        List<DestinationSetting> settings = destinationSettingRepository
                .findByCodeOrName(record.getTotalDestination().trim());
        if (settings.size() != 1)
            return null;
        List<Destination> destinations = destinationRepository.findByDateAndTruckIdAndSettingId(
                record.getDate(), record.getTruck().getId(), settings.get(0).getId());
        return destinations.size() == 1 ? destinations.get(0) : null;
    }

    private void releaseUnusedDestination(Destination destination) {
        if (repository.findAllByDateAndTruck_Id(destination.getDate(), destination.getTruck().getId()).stream()
                .noneMatch(record -> matchesDestination(record, destination.getSetting()))) {
            destination.setStatus(Status.PENDING);
            destinationRepository.save(destination);
        }
    }

    private void completeDestination(Destination destination) {
        destination.setStatus(Status.COMPLETED);
        destinationRepository.save(destination);
    }

    private String loanCalculationUsername(User user) {
        return user != null && user.getUsername() != null ? user.getUsername() : "System";
    }

    private void requireNotRevised(CompanyTruck record) {
        if (record == null)
            throw new IllegalArgumentException("Company truck report not found");
        if (record.getReviseStatus() == ReviseStatus.REVISED) {
            throw new IllegalStateException("Revised records cannot be edited or deleted");
        }
    }
}
