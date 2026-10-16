package sv.timdev.service;

import java.time.LocalDate;
import sv.timdev.dto.TemporaryTruckSyncMatch;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import sv.timdev.dto.TemporaryCompanySmallTruckRequestDTO;
import sv.timdev.entity.TemporaryCompanySmallTruck;
import sv.timdev.entity.Truck;
import sv.timdev.entity.User;
import sv.timdev.repository.TemporaryCompanySmallTruckRepository;
import sv.timdev.repository.TruckRepository;

@Service
@Transactional(readOnly = true)
public class TemporaryCompanySmallTruckService {
    private final TemporaryCompanySmallTruckRepository repository;
    private final TemporaryCompanySmallTruckMatchingService matchingService;
    private final TruckRepository truckRepository;

    public TemporaryCompanySmallTruckService(TemporaryCompanySmallTruckRepository repository,
            TruckRepository truckRepository, TemporaryCompanySmallTruckMatchingService matchingService) {
        this.repository = repository;
        this.matchingService = matchingService;
        this.truckRepository = truckRepository;
    }

    public TemporaryTruckSyncMatch.Preview previewPendingSync() {
        return matchingService.previewPending();
    }

    @Transactional
    public TemporaryTruckSyncMatch deductPendingMatch(Long temporaryId, Long companyId, User user) {
        return matchingService.deductPendingMatch(temporaryId, companyId, user);
    }

    public Page<TemporaryCompanySmallTruck> search(LocalDate start, LocalDate end, String query, Pageable pageable) {
        return repository.search(start, end, query == null ? "" : query.trim(), pageable);
    }

    public TemporaryCompanySmallTruck getById(Long id) {
        return repository.findById(id).orElseThrow(() -> notFound());
    }

    public TemporaryCompanySmallTruckRequestDTO getForm(Long id) {
        var record = getById(id);
        var dto = new TemporaryCompanySmallTruckRequestDTO();
        dto.setId(record.getId());
        dto.setDate(record.getDate());
        dto.setDeductionDate(record.getDeductionDate());
        if (record.getInvoice() != null) {
            dto.setKhb(record.getInvoice().getKhb());
            dto.setCoke(record.getInvoice().getCoke());
            dto.setFsmcg(record.getInvoice().getFsmcg());
            dto.setOther(record.getInvoice().getOther());
        }
        dto.setTruckId(record.getTruck().getId());
        dto.setTotalDestination(record.getTotalDestination());
        dto.setTotalKm(record.getTotalKm());
        dto.setMeasurement(record.getMeasurement());
        dto.setLitreQuantity(record.getLitreQuantity());
        dto.setTotalOilsChange(record.getTotalOilsChange());
        dto.setNote(record.getNote());
        dto.setStatus(record.getStatus());
        return dto;
    }

    @Transactional
    public TemporaryCompanySmallTruck saveForm(TemporaryCompanySmallTruckRequestDTO dto, User user) {
        var record = dto.getId() == null ? new TemporaryCompanySmallTruck() : getForUpdate(dto.getId());
        if (dto.getTruckId() == null) throw new IllegalArgumentException("Truck is required");
        Truck truck = truckRepository.findById(dto.getTruckId())
                .orElseThrow(() -> new IllegalArgumentException("Truck not found"));
        if (dto.getStatus() == null) throw new IllegalArgumentException("Status is required");
        apply(record, dto, truck, user);
        record.setStatus(dto.getStatus());
        TemporaryCompanySmallTruck saved = repository.save(record);
        matchingService.synchronize(saved, user);
        return saved;
    }

    @Transactional
    public TemporaryCompanySmallTruck saveImport(TemporaryCompanySmallTruckRequestDTO dto, User user) {
        if (dto.getLicensePlate() == null || dto.getLicensePlate().isBlank()) {
            throw new IllegalArgumentException("License plate is required");
        }
        Truck truck = truckRepository.findByLicensePlate(dto.getLicensePlate().trim())
                .orElseThrow(() -> new IllegalArgumentException("Truck not found: " + dto.getLicensePlate()));
        var record = new TemporaryCompanySmallTruck();
        apply(record, dto, truck, user);
        repository.save(record);
        matchingService.synchronize(record, user);
        return repository.saveAndFlush(record);
    }

    @Transactional
    public void delete(Long id) {
        var record = getForUpdate(id);
        record.setCompanySmallTruck(null);
        repository.delete(record);
    }

    private TemporaryCompanySmallTruck getForUpdate(Long id) {
        return repository.findForUpdate(id).orElseThrow(() -> notFound());
    }

    private ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Temporary company small truck entry not found");
    }

    private void apply(TemporaryCompanySmallTruck record, TemporaryCompanySmallTruckRequestDTO dto,
            Truck truck, User user) {
        if (dto.getDate() == null) throw new IllegalArgumentException("Date is required");
        if (dto.getDeductionDate() == null) throw new IllegalArgumentException("Deduction Date is required");
        for (Integer quantity : new Integer[] {dto.getKhb(), dto.getCoke(), dto.getFsmcg(), dto.getOther()}) {
            if (quantity != null && quantity < 0) throw new IllegalArgumentException("Invoice quantities must be non-negative whole numbers");
        }
        if (dto.getTotalDestination() == null || dto.getTotalDestination().isBlank()) {
            throw new IllegalArgumentException("Total Destination is required");
        }
        // Small-truck reports accept free-text destinations and measurements and optional KM/fuel quantity.
        if (dto.getTotalKm() != null) requireNonNegative(dto.getTotalKm(), "Total KM");
        if (dto.getLitreQuantity() != null) requireNonNegative(dto.getLitreQuantity(), "Fuel Quantity");
        requireNonNegative(dto.getTotalOilsChange(), "Total Fuel");
        if (dto.getNote() != null && dto.getNote().length() > 500) {
            throw new IllegalArgumentException("Note cannot exceed 500 characters");
        }
        record.setDate(dto.getDate());
        record.setDeductionDate(dto.getDeductionDate());
        var invoice = record.getInvoice();
        if (invoice == null) invoice = new sv.timdev.entity.TemporarySmallTruckInvoice();
        invoice.setTemporaryCompanySmallTruck(record);
        invoice.setKhb(dto.getKhb());
        invoice.setCoke(dto.getCoke());
        invoice.setFsmcg(dto.getFsmcg());
        invoice.setOther(dto.getOther());
        record.setInvoice(invoice);
        record.setTruck(truck);
        record.setTotalDestination(dto.getTotalDestination().trim());
        record.setTotalKm(dto.getTotalKm());
        record.setMeasurement(dto.getMeasurement() == null ? null : dto.getMeasurement().trim());
        record.setLitreQuantity(dto.getLitreQuantity());
        record.setTotalOilsChange(dto.getTotalOilsChange());
        record.setNote(dto.getNote());
        if (record.getId() == null) record.setCreatedBy(user);
        else record.setUpdatedBy(user);
    }

    private void requireNonNegative(Double value, String label) {
        if (value == null || !Double.isFinite(value) || value < 0) {
            throw new IllegalArgumentException(label + " must be a number greater than or equal to 0");
        }
    }
}
