package sv.timdev.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Date;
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
import sv.timdev.enums.DuplicateStatus;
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

    public CompanyTruck saveTruck(CompanyTruck truck) {
        return repository.save(truck);
    }

    public CompanyTruck updateTruck(Long id, CompanyTruck updatedTruck) {
        return repository.findById(id).map(truck -> {
            truck.setDate(updatedTruck.getDate());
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
        truckRepository.lockForFuelLoanCalculation(List.of(dto.getTruckId()));
        CompanyTruck truck = convertToEntity(dto);
        truck.setCreatedAt(LocalDateTime.now());
        truck.setOtherOils(dto.getOtherOils());
        truck.setTotalOilsChange(dto.getTotalOilsChange());

        if (dto.getDestinationId() != null) {
            Destination destination = destinationRepository.findById(dto.getDestinationId()).orElse(null);
            truck.setDestination(destination);
        }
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
        temporaryMatchingService.synchronize(saved);
        fuelLoanService.calculateForTruck(dto.getTruckId(), loanCalculationUsername(truck.getCreatedBy()));
        return saved;
    }

    @Transactional
    public CompanyTruck updateTruck(Long id, CompanyTruckRequestDTO dto) {
        CompanyTruck existing = getTruckById(id);
        requireNotRevised(existing);
        Long previousTruckId = existing.getTruck().getId();
        truckRepository.lockForFuelLoanCalculation(java.util.stream.Stream.of(previousTruckId, dto.getTruckId())
                .distinct().sorted().toList());

        User userUpdate = userRepository.findById(dto.getUpdatedBy()).orElse(null);
        existing.setDate(dto.getDate());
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

        if (dto.getDestinationId() != null) {
            Destination destination = destinationRepository.findById(dto.getDestinationId()).orElse(null);
            existing.setDestination(destination);
        }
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
        validateDelete(id);
        temporaryMatchingService.release(id);
        repository.deleteById(id);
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

    public Page<CompanyTruck> findByFilterQueriesPageAndStatus(LocalDate startDate, LocalDate endDate, String query,
            Pageable pageable, Status status) {

        return repository.findByFilterQueriesPageAndStatus(startDate, endDate, query, pageable, status);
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
        String attachmentKey = record.getDeliveryOrder() != null ? record.getDeliveryOrder().getAttachmentKey() : null;
        temporaryMatchingService.release(id);
        repository.deleteById(id);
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
        List<CompanyTruckRequestDTO> dataList = new ArrayList<>();
        try {
            for (var row : CompanyTruckExcelReader.read(file)) {
                if (row.error() != null) {
                    throw new IllegalArgumentException("Error processing row " + row.number() + ": " + row.error());
                }
                CompanyTruckRequestDTO dto = row.dto();
                if (dto.getDate() != null && dto.getLicensePlate() != null && dto.getLitreQuantity() != null) {
                    dataList.add(dto);
                }
            }
        } catch (Exception ex) {
            throw new RuntimeException("Error reading Excel file: " + ex.getMessage(), ex);
        }
        return dataList;
    }

    @Transactional
    public void saveTruckFromExcel(CompanyTruckRequestDTO dto, User user) {
        // Validate required fields
        if (dto.getLicensePlate() == null || dto.getLicensePlate().trim().isEmpty()) {
            throw new RuntimeException("License plate is required");
        }

        if (dto.getDate() == null) {
            throw new RuntimeException("Date is required");
        }

        // Find truck
        Truck truck = truckRepository.findByLicensePlate(dto.getLicensePlate().trim())
                .orElseThrow(() -> new RuntimeException("Truck not found: " + dto.getLicensePlate()));
        truckRepository.lockForFuelLoanCalculation(List.of(truck.getId()));

        // Check if record already exists for this truck and date , but commented out to
        // allow duplicates
        // boolean exists = repository.existsByTruckAndDate(truck, dto.getDate());
        // if (exists) {
        // throw new RuntimeException("Record already exists for this truck and date");
        // }

        if (dto.getTotalDestination() == null || dto.getTotalDestination().trim().isEmpty()) {
            throw new RuntimeException("Total destination is required");
        }

        String destinationCode = dto.getTotalDestination().trim();
        dto.setTotalDestination(destinationCode);

        dto.setLitreQuantity(dto.getLitreQuantity() != null ? Math.round(dto.getLitreQuantity()) : 0.0);
        dto.setTotalOilsChange(dto.getTotalOilsChange() != null ? Math.round(dto.getTotalOilsChange()) : 0.0);

        List<CompanyTruck> duplicates = repository
                .findAllByDateAndTruck_IdAndTotalDestinationAndTotalKmAndStatus(
                        dto.getDate(),
                        truck.getId(),
                        destinationCode,
                        dto.getTotalKm(),
                        Status.PENDING);

        DestinationSetting destinationSetting = destinationSettingRepository.findByName(destinationCode);

        Optional<Destination> optionalDest = destinationRepository.findFirstByDateAndTruckIdAndSettingId(
                dto.getDate(),
                truck.getId(),
                destinationSetting.getId());

        if (optionalDest.isPresent()) {
            Destination destination = optionalDest.get();

            // A duplicate import keeps both reports, so its already-completed
            // destination must not prevent the replacement report from being saved.
            if (destination.getStatus() == Status.COMPLETED && duplicates.isEmpty()) {
                throw new RuntimeException(
                        "Destination already COMPLETED for date: " +
                                dto.getDate().format(DateTimeFormatter.ofPattern("dd-MMM-yyyy")) +
                                ", truck: " + truck.getLicensePlate() +
                                ", destination: " + destinationCode);
            }

            // 🔥 Update status (only if not completed)
            destination.setStatus(Status.COMPLETED);
            destinationRepository.save(destination);

        } else {
            // 🔥 No destination found → throw error
            throw new RuntimeException(
                    "No destination found for date: " +
                            dto.getDate().format(DateTimeFormatter.ofPattern("dd-MMM-yyyy")) +
                            ", truck: " + truck.getLicensePlate() +
                            ", destination: " + destinationCode);
        }

        // Set additional data and save
        dto.setTruckId(truck.getId());
        dto.setCreatedBy(user.getId());

        CompanyTruck companyTruck = convertToEntity(dto);
        companyTruck.setCreatedBy(user);
        if (!duplicates.isEmpty()) {
            duplicates.forEach(existing -> {
                existing.setReviseStatus(ReviseStatus.PENDING);
                existing.setDuplicateStatus(DuplicateStatus.DUPLICATED);
            });
            repository.saveAll(duplicates);
            companyTruck.setReviseStatus(ReviseStatus.PENDING);
            companyTruck.setDuplicateStatus(DuplicateStatus.DUPLICATED);
        }
        repository.save(companyTruck);
        temporaryMatchingService.synchronize(companyTruck);
        fuelLoanService.calculateForTruck(truck.getId(), loanCalculationUsername(user));
    }

    private String loanCalculationUsername(User user) {
        return user != null && user.getUsername() != null ? user.getUsername() : "System";
    }

    private void requireNotRevised(CompanyTruck record) {
        if (record.getReviseStatus() == ReviseStatus.REVISED) {
            throw new IllegalStateException("Revised records cannot be edited or deleted");
        }
    }
}
