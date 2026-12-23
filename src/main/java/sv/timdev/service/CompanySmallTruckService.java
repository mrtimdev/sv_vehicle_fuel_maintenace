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

import sv.timdev.dto.CompanySmallTruckRequestDTO;
import sv.timdev.dto.Status;
import sv.timdev.entity.CompanySmallTruck;
import sv.timdev.entity.Truck;
import sv.timdev.entity.User;
import sv.timdev.enums.DuplicateStatus;
import sv.timdev.enums.ReviseStatus;
import sv.timdev.repository.CompanySmallTruckRepository;
import sv.timdev.repository.DestinationRepository;
import sv.timdev.repository.DestinationSettingRepository;
import sv.timdev.repository.TruckRepository;
import sv.timdev.repository.UserRepository;
import sv.timdev.util.CompanySmallTruckExcelReader;

@Service
public class CompanySmallTruckService {

    @Autowired
    private CompanySmallTruckRepository repository;
    @Autowired
    private TruckRepository truckRepository;
    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DestinationRepository destinationRepository;

    @Autowired
    private DestinationSettingRepository destinationSettingRepository;

    @Autowired
    private TemporaryCompanySmallTruckMatchingService temporaryMatchingService;

    @Autowired
    private DeliveryOrderAttachmentStorage deliveryOrderStorage;

    @Autowired
    private FuelLoanService fuelLoanService;
    @Autowired
    private sv.timdev.repository.SmallTruckFuelLoanUsageRepository fuelLoanUsageRepository;

    private String loanUsername(User user) {
        return user != null && user.getUsername() != null ? user.getUsername() : "System";
    }

    private void requireNoFuelLoanUsage(Long id) {
        if (fuelLoanUsageRepository.existsByCompanySmallTruck_Id(id)) {
            throw new IllegalStateException("Cannot delete small truck record with fuel loan usage.");
        }
    }

    public List<CompanySmallTruck> getAllTrucks() {
        return repository.findAll();
    }

    public CompanySmallTruck getTruckById(Long id) {
        return repository.findById(id).orElse(null);
    }

    @Autowired
    private FuelDistanceSync distanceSync;

    public FuelDistanceSync.PageStatus distanceStatus(List<CompanySmallTruck> records) {
        return distanceSync.pageStatus("SMALL-", records.stream()
                .map(CompanySmallTruck::getId).toList());
    }

    // Repository.save commits the deduction before the outbound HTTP request.
    public FuelDistanceSync.Result saveDeduction(CompanySmallTruck truck, java.math.BigDecimal totalFuel) {
        saveTruck(truck);
        return distanceSync.syncDeduction(truck, totalFuel);
    }

    public CompanySmallTruck saveTruck(CompanySmallTruck truck) {
        return repository.save(truck);
    }

    public CompanySmallTruck updateTruck(Long id, CompanySmallTruck updatedTruck) {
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
    public CompanySmallTruck createTruck(CompanySmallTruckRequestDTO dto) {
        requireDeductionDate(dto);
        truckRepository.lockForFuelLoanCalculation(List.of(dto.getTruckId()));
        CompanySmallTruck truck = convertToEntity(dto);
        truck.setCreatedAt(LocalDateTime.now());
        truck.setOtherOils(dto.getOtherOils());
        truck.setTotalOilsChange(dto.getTotalOilsChange());
        CompanySmallTruck saved = repository.save(truck);
        temporaryMatchingService.synchronize(saved);
        fuelLoanService.calculateForTruck(dto.getTruckId(), loanUsername(truck.getCreatedBy()));
        return saved;
    }

    @Transactional
    public CompanySmallTruck updateTruck(Long id, CompanySmallTruckRequestDTO dto) {
        requireDeductionDate(dto);
        CompanySmallTruck existing = getTruckById(id);
        requireNotRevised(existing);
        Long previousTruckId = existing.getTruck().getId();
        truckRepository.lockForFuelLoanCalculation(java.util.stream.Stream.of(previousTruckId, dto.getTruckId()).distinct().sorted().toList());
        User userUpdate = userRepository.findById(dto.getUpdatedBy()).orElse(null);
        existing.setDate(dto.getDate());
        existing.setTruck(truckRepository.findById(dto.getTruckId()).orElseThrow());
        existing.setTotalDestination(dto.getTotalDestination());
        existing.setTotalKm(dto.getTotalKm());
        existing.setAverage(dto.getAverage());
        existing.setMeasurement(dto.getMeasurement());
        existing.setLitreQuantity(dto.getLitreQuantity());
        existing.setNote(dto.getNote());
        applyInvoiceDetails(existing, dto);
        existing.setOtherOils(dto.getOtherOils());
        existing.setTotalOilsChange(dto.getTotalOilsChange());
        existing.setUpdatedAt(LocalDateTime.now());
        existing.setUpdatedBy(userUpdate != null ? userUpdate : null);
        CompanySmallTruck saved = repository.save(existing);
        temporaryMatchingService.synchronize(saved);
        fuelLoanService.synchronizeCompanySmallTruckLoans(saved, previousTruckId, loanUsername(userUpdate));
        return saved;
    }

    public CompanySmallTruck convertToEntity(CompanySmallTruckRequestDTO dto) {
        CompanySmallTruck truck = new CompanySmallTruck();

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
        applyInvoiceDetails(truck, dto);
        truck.setOtherOils(dto.getOtherOils());
        truck.setTotalOilsChange(dto.getTotalOilsChange());
        truck.setCreatedAt(dto.getCreatedAt());
        truck.setUpdatedAt(dto.getUpdatedAt());
        truck.setCreatedBy(user);
        // truck.setUpdatedBy(userUpdate != null ? userUpdate : null);
        return truck;
    }

    public CompanySmallTruckRequestDTO convertToDto(CompanySmallTruck entity) {
        CompanySmallTruckRequestDTO dto = new CompanySmallTruckRequestDTO();
        dto.setId(entity.getId());
        dto.setDate(entity.getDate());
        dto.setTruckId(entity.getTruck() != null ? entity.getTruck().getId() : null);
        dto.setTotalDestination(entity.getTotalDestination());
        dto.setTotalKm(entity.getTotalKm());
        dto.setAverage(entity.getAverage());
        dto.setMeasurement(entity.getMeasurement());
        dto.setLitreQuantity(entity.getLitreQuantity());
        dto.setNote(entity.getNote());
        dto.setDeductionDate(entity.getDeductionDate());
        if (entity.getSmallTruckInvoice() != null) {
            dto.setKhb(entity.getSmallTruckInvoice().getKhb());
            dto.setCoke(entity.getSmallTruckInvoice().getCoke());
            dto.setFsmcg(entity.getSmallTruckInvoice().getFsmcg());
            dto.setOther(entity.getSmallTruckInvoice().getOther());
        }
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
        requireNotRevised(getTruckById(id));
        requireNoFuelLoanUsage(id);
        truckRepository.lockForFuelLoanCalculation(List.of(getTruckById(id).getTruck().getId()));
        temporaryMatchingService.release(id);
        repository.deleteById(id);
    }

    // Fetch all trucks
    public List<CompanySmallTruck> getAll() {
        return repository.findAll();
    }

    public List<CompanySmallTruck> getAllWIthSort(Sort sort) {
        return repository.findAll(sort);
    }

    public List<CompanySmallTruck> findByLicensePlateContaining(String licensePlate, Sort sort) {
        return repository.findByTruck_LicensePlateContaining(licensePlate, sort);
    }

    public Page<CompanySmallTruck> findByFilterQueriesPage(LocalDate startDate, LocalDate endDate, String query,
            Pageable pageable) {

        return repository.findByFilterQueriesPage(startDate, endDate, query, pageable);
    }

    public Page<CompanySmallTruck> findPendingUserRecords(LocalDate startDate, LocalDate endDate, String query,
            Pageable pageable) {
        return repository.findPageByEntryDateAndStatus(startDate, endDate, query, pageable, Status.PENDING);
    }

    public Page<CompanySmallTruck> findByFilterQueriesPageAndStatus(LocalDate startDate, LocalDate endDate,
            String query, Pageable pageable, Status status) {

        return repository.findByFilterQueriesPageAndStatus(startDate, endDate, query, pageable, status);
    }

    public Page<CompanySmallTruck> findIndexFiltered(LocalDate startDate, LocalDate endDate, String query,
            Pageable pageable, Status status, sv.timdev.enums.ReviseStatus reviseStatus,
            sv.timdev.enums.ClearStatus clearStatus, FuelDistanceSync.State syncStatus) {
        if (reviseStatus == null && clearStatus == null && syncStatus == null)
            return findByFilterQueriesPageAndStatus(startDate, endDate, query, pageable, status);
        return repository.findIndexFiltered(startDate, endDate, query, pageable, status, reviseStatus, clearStatus,
                syncStatus == null ? null : syncStatus.name());
    }

    public List<CompanySmallTruck> findByFilterQueriesList(LocalDate startDate, LocalDate endDate, String query,
            Pageable pageable) {

        return repository.findByFilterQueriesList(startDate, endDate, query, pageable);
    }

    public List<CompanySmallTruck> findByFilterQueriesListAndSort(LocalDate startDate, LocalDate endDate, String query,
            Sort sort) {

        return repository.findByFilterQueriesListAndSort(startDate, endDate, query, sort);
    }

    public List<CompanySmallTruck> findByFilterQueriesListAndSortAndStatus(LocalDate startDate, LocalDate endDate,
            String query, Sort sort, Status status) {

        return repository.findByFilterQueriesListAndSortAndStatus(startDate, endDate, query, sort, status);
    }

    // Fetch all with pagination
    public Page<CompanySmallTruck> getAllWithPageable(Pageable pageable) {
        return repository.findAll(pageable);
    }

    // Filter by license plate (non-paginated)
    public List<CompanySmallTruck> findByLicensePlateContaining(String licensePlate) {
        return repository.findByTruck_LicensePlateContainingIgnoreCase(licensePlate);
    }

    public List<CompanySmallTruck> findByStatus(Status status) {
        return repository.findByStatus(status);
    }

    public List<CompanySmallTruck> findByLicensePlateAndStatus(String licensePlate, Status status) {
        return repository
                .findByLicensePlateContainingAndStatus(licensePlate, status);
    }

    public Page<CompanySmallTruck> findByStatusWithPageable(Status status, Pageable pageable) {
        return repository.findByStatus(status, pageable);
    }

    public Page<CompanySmallTruck> findByLicensePlateAndStatusWithPageable(
            String licensePlate, Status status, Pageable pageable) {

        return repository
                .findByLicensePlateContainingAndStatus(licensePlate, status, pageable);
    }

    public Page<CompanySmallTruck> findByLicensePlateAndStatusInWithPageable(
            String licensePlate, List<Status> statuses, Pageable pageable) {

        return repository.findByLicensePlateContainingAndStatusIn(
                licensePlate, statuses, pageable);
    }

    // Filter by license plate (paginated)
    public Page<CompanySmallTruck> findByLicensePlateContainingWithPageable(String licensePlate, Pageable pageable) {
        return repository.findByTruck_LicensePlateContainingIgnoreCase(licensePlate, pageable);
    }

    public Page<CompanySmallTruck> findByTruckLicensePlateWithTruckWithPageable(String licensePlate,
            Pageable pageable) {
        return repository.findByTruckLicensePlateWithTruck(licensePlate, pageable);
    }

    public boolean isExistsByTruckAndDate(Truck companySmallTruck, LocalDate date) {
        boolean exists = repository.existsByTruckAndDate(companySmallTruck, date);
        if (exists) {
            return true;
        }
        return false;
    }

    public CompanySmallTruck findByTruckAndDate(Truck truck, LocalDate date) {
        return repository.findByTruckAndDate(truck, date).orElse(null);
    }

    public Optional<CompanySmallTruck> findById(Long id) {
        return repository.findById(id);
    }

    @Transactional
    public void deleteById(Long id) {
        var record = getTruckById(id);
        requireNotRevised(record);
        String attachmentKey = record.getDeliveryOrder() != null ? record.getDeliveryOrder().getAttachmentKey() : null;
        requireNoFuelLoanUsage(id);
        truckRepository.lockForFuelLoanCalculation(List.of(getTruckById(id).getTruck().getId()));
        temporaryMatchingService.release(id);
        repository.deleteById(id);
        if (attachmentKey != null) {
            String key = attachmentKey;
            org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                new org.springframework.transaction.support.TransactionSynchronization() {
                    @Override public void afterCommit() { deliveryOrderStorage.delete(key); }
                }
            );
        }
    }

    public List<CompanySmallTruckRequestDTO> readExcel(MultipartFile file) {
        List<CompanySmallTruckRequestDTO> data = new ArrayList<>();
        try {
            for (var row : CompanySmallTruckExcelReader.read(file)) {
                if (row.error() != null) {
                    throw new RuntimeException("Error processing row " + row.number() + ": " + row.error());
                }
                var dto = row.dto();
                // Preserve the original import's required-column handling.
                if (dto.getDate() != null && dto.getLicensePlate() != null
                        && dto.getTotalOilsChange() != null && dto.getTotalDestination() != null) {
                    data.add(dto);
                }
            }
        } catch (Exception ex) {
            throw new RuntimeException("Error reading Excel file: " + ex.getMessage(), ex);
        }
        return data;
    }

    @Transactional
    public void saveTruckFromExcel(CompanySmallTruckRequestDTO dto, User user) {
        requireDeductionDate(dto);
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
        if (dto.getTotalDestination() == null || dto.getTotalDestination().trim().isEmpty()) {
            throw new RuntimeException("Total destination is required");
        }

        String destinationCode = dto.getTotalDestination().trim();
        dto.setTotalDestination(destinationCode);

        List<CompanySmallTruck> duplicates = repository
                .findAllByDateAndTruck_IdAndTotalDestinationAndTotalKmAndStatus(
                        dto.getDate(),
                        truck.getId(),
                        destinationCode,
                        dto.getTotalKm(),
                        Status.PENDING);

        // Set additional data and save
        dto.setTruckId(truck.getId());
        dto.setCreatedBy(user.getId());

        CompanySmallTruck companySmallTruck = convertToEntity(dto);
        companySmallTruck.setCreatedBy(user);
        if (!duplicates.isEmpty()) {
            duplicates.forEach(existing -> {
                existing.setReviseStatus(ReviseStatus.PENDING);
                existing.setDuplicateStatus(DuplicateStatus.DUPLICATED);
            });
            repository.saveAll(duplicates);
            companySmallTruck.setReviseStatus(ReviseStatus.PENDING);
            companySmallTruck.setDuplicateStatus(DuplicateStatus.DUPLICATED);
        }
        truckRepository.lockForFuelLoanCalculation(List.of(dto.getTruckId()));
        companySmallTruck.markImported();
        repository.save(companySmallTruck);
        temporaryMatchingService.synchronize(companySmallTruck);
        fuelLoanService.calculateForTruck(dto.getTruckId(), loanUsername(user));
    }

    public boolean isDuplicate(
            LocalDate date,
            Long truckId,
            String totalDestination,
            Long excludeId) {
        return repository.existsByDateAndTruck_IdAndTotalDestinationAndIdNot(date, truckId, totalDestination,
                excludeId);
    }

    public List<CompanySmallTruck> searchPending(String query, Long destinationId) {
        return repository.searchPending(Status.PENDING, query, destinationId);
    }

    private void requireNotRevised(CompanySmallTruck record) {
        if (record.getReviseStatus() == ReviseStatus.REVISED) {
            throw new IllegalStateException("Revised records cannot be edited or deleted");
        }
    }
    private void requireDeductionDate(CompanySmallTruckRequestDTO dto) {

    }

    private void applyInvoiceDetails(CompanySmallTruck truck, CompanySmallTruckRequestDTO dto) {
        for (Integer quantity : new Integer[] {dto.getKhb(), dto.getCoke(), dto.getFsmcg(), dto.getOther()}) {
            if (quantity != null && quantity < 0) throw new IllegalArgumentException("Invoice quantities must be non-negative.");
        }
        truck.setDeductionDate(dto.getDeductionDate());
        var invoice = truck.getSmallTruckInvoice();
        if (invoice == null) invoice = new sv.timdev.entity.SmallTruckInvoice();
        invoice.setCompanySmallTruck(truck);
        if (!java.util.Objects.equals(invoice.getKhb(), dto.getKhb()) && invoice.getVerify() != null)
            invoice.getVerify().setFieldVerified("khb", null, null);
        invoice.setKhb(dto.getKhb());
        if (!java.util.Objects.equals(invoice.getCoke(), dto.getCoke()) && invoice.getVerify() != null)
            invoice.getVerify().setFieldVerified("coke", null, null);
        invoice.setCoke(dto.getCoke());
        if (!java.util.Objects.equals(invoice.getFsmcg(), dto.getFsmcg()) && invoice.getVerify() != null)
            invoice.getVerify().setFieldVerified("fsmcg", null, null);
        invoice.setFsmcg(dto.getFsmcg());
        if (!java.util.Objects.equals(invoice.getOther(), dto.getOther()) && invoice.getVerify() != null)
            invoice.getVerify().setFieldVerified("other", null, null);
        invoice.setOther(dto.getOther());
        invoice.setTotal(invoice.calculateTotal());
        truck.setSmallTruckInvoice(invoice);
    }
}
