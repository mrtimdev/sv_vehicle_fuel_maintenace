package sv.timdev.service;

import java.time.LocalDate;
import sv.timdev.dto.TemporaryTruckSyncMatch;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import sv.timdev.dto.Measurement;
import sv.timdev.dto.TemporaryCompanyTruckRequestDTO;
import sv.timdev.entity.Average;
import sv.timdev.entity.DestinationSetting;
import sv.timdev.entity.TemporaryCompanyTruck;
import sv.timdev.entity.Truck;
import sv.timdev.entity.User;
import sv.timdev.repository.AverageRepository;
import sv.timdev.repository.DestinationSettingRepository;
import sv.timdev.repository.MeasurementRepository;
import sv.timdev.repository.TemporaryCompanyTruckRepository;
import sv.timdev.repository.TruckRepository;

@Service
@Transactional(readOnly = true)
public class TemporaryCompanyTruckService {
    private final TemporaryCompanyTruckRepository repository;
    private final TemporaryCompanyTruckMatchingService matchingService;
    private final TruckRepository truckRepository;
    private final DestinationSettingRepository settingRepository;
    private final AverageRepository averageRepository;
    private final MeasurementRepository measurementRepository;

    public TemporaryCompanyTruckService(TemporaryCompanyTruckRepository repository, TruckRepository truckRepository,
            DestinationSettingRepository settingRepository, AverageRepository averageRepository,
            MeasurementRepository measurementRepository, TemporaryCompanyTruckMatchingService matchingService) {
        this.repository = repository;
        this.matchingService = matchingService;
        this.truckRepository = truckRepository;
        this.settingRepository = settingRepository;
        this.averageRepository = averageRepository;
        this.measurementRepository = measurementRepository;
    }

    public TemporaryTruckSyncMatch.Preview previewPendingSync() {
        return matchingService.previewPending();
    }

    @Transactional
    public TemporaryTruckSyncMatch deductPendingMatch(Long temporaryId, Long companyId, User user) {
        return matchingService.deductPendingMatch(temporaryId, companyId, user);
    }

    public Page<TemporaryCompanyTruck> search(LocalDate start, LocalDate end, String query, Pageable pageable) {
        return repository.search(start, end, query == null ? "" : query.trim(), pageable);
    }

    public TemporaryCompanyTruck getById(Long id) {
        return repository.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Temporary company truck entry not found"));
    }

    public TemporaryCompanyTruckRequestDTO getForm(Long id) {
        TemporaryCompanyTruck record = getById(id);
        TemporaryCompanyTruckRequestDTO dto = new TemporaryCompanyTruckRequestDTO();
        dto.setId(record.getId());
        dto.setDate(record.getDate());
        dto.setDeductionDate(record.getDeductionDate());
        dto.setTruckId(record.getTruck().getId());
        dto.setTotalDestination(record.getTotalDestination());
        dto.setTotalKm(record.getTotalKm());
        dto.setAverage(record.getAverage());
        dto.setMeasurement(record.getMeasurement());
        measurementRepository.findByName(record.getMeasurement().name())
                .ifPresent(measurement -> dto.setMeasurementId(measurement.getId()));
        dto.setLitreQuantity(record.getLitreQuantity());
        dto.setTotalOilsChange(record.getTotalOilsChange());
        dto.setOtherOils(record.getOtherOils());
        dto.setNote(record.getNote());
        dto.setStatus(record.getStatus());
        return dto;
    }

    @Transactional
    public TemporaryCompanyTruck saveForm(TemporaryCompanyTruckRequestDTO dto, User user) {
        TemporaryCompanyTruck record = dto.getId() == null ? new TemporaryCompanyTruck() : getForUpdate(dto.getId());
        Truck truck = truckRepository.findById(dto.getTruckId())
                .orElseThrow(() -> new IllegalArgumentException("Truck not found"));
        DestinationSetting setting = requireSetting(dto.getTotalDestination());
        Average average = averageRepository.findByTruckIdAndMeasurementId(truck.getId(), dto.getMeasurementId())
                .orElseThrow(() -> new IllegalArgumentException("Select a measurement configured for this truck"));
        Measurement measurement = Measurement.fromName(average.getMeasurement().getName());
        if (measurement == null) {
            throw new IllegalArgumentException("Unsupported measurement");
        }

        // Recalculate on the server; the browser's readonly fields are only a preview.
        dto.setMeasurement(measurement);
        dto.setTotalKm(setting.getDistance());
        dto.setAverage(average.getValue());
        dto.setLitreQuantity(setting.getDistance() * average.getValue());
        dto.setTotalOilsChange(dto.getLitreQuantity() + otherOilsAmount(dto.getOtherOils()));
        if (dto.getStatus() == null) {
            throw new IllegalArgumentException("Status is required");
        }
        apply(record, dto, truck, setting, user);
        record.setStatus(dto.getStatus());
        TemporaryCompanyTruck saved = repository.save(record);
        matchingService.synchronize(saved, user);
        return saved;
    }

    @Transactional
    public void delete(Long id) {
        TemporaryCompanyTruck record = getForUpdate(id);
        record.setCompanyTruck(null);
        repository.delete(record);
    }

    private TemporaryCompanyTruck getForUpdate(Long id) {
        return repository.findForUpdate(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Temporary company truck entry not found"));
    }

    @Transactional
    public TemporaryCompanyTruck saveImport(TemporaryCompanyTruckRequestDTO dto, User user) {
        if (dto.getLicensePlate() == null || dto.getLicensePlate().isBlank()) {
            throw new IllegalArgumentException("License plate is required");
        }
        Truck truck = truckRepository.findByLicensePlate(dto.getLicensePlate().trim())
                .orElseThrow(() -> new IllegalArgumentException("Truck not found: " + dto.getLicensePlate()));
        DestinationSetting setting = requireSetting(dto.getTotalDestination());
        // Imported figures may be historical, so retain their supplied distances and quantities.
        TemporaryCompanyTruck record = new TemporaryCompanyTruck();
        apply(record, dto, truck, setting, user);
        repository.save(record);
        matchingService.synchronize(record, user);
        return repository.saveAndFlush(record);
    }

    private DestinationSetting requireSetting(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Total Destination is required");
        }
        String destination = value.trim();
        DestinationSetting setting = settingRepository.findByName(destination);
        if (setting == null) {
            setting = settingRepository.findByCode(destination);
        }
        if (setting == null) {
            throw new IllegalArgumentException("Destination setting not found: " + destination);
        }
        return setting;
    }

    private void apply(TemporaryCompanyTruck record, TemporaryCompanyTruckRequestDTO dto, Truck truck,
            DestinationSetting setting, User user) {
        if (dto.getDeductionDate() == null) throw new IllegalArgumentException("Deduction Date is required");
        if (dto.getDate() == null) {
            throw new IllegalArgumentException("Date is required");
        }
        if (dto.getMeasurement() == null) {
            throw new IllegalArgumentException("Measurement is required");
        }
        // These columns are optional in the original company-truck importer.
        if (dto.getTotalKm() != null) requireNonNegative(dto.getTotalKm(), "Total KM");
        if (dto.getAverage() != null) requireNonNegative(dto.getAverage(), "Average");
        requireNonNegative(dto.getLitreQuantity(), "Litre Quantity");
        if (dto.getTotalOilsChange() != null) requireNonNegative(dto.getTotalOilsChange(), "Total Fuel");
        if (dto.getNote() != null && dto.getNote().length() > 500) {
            throw new IllegalArgumentException("Note cannot exceed 500 characters");
        }
        record.setDate(dto.getDate());
        record.setDeductionDate(dto.getDeductionDate());
        record.setTruck(truck);
        record.setTotalDestination(setting.getName());
        record.setTotalKm(dto.getTotalKm());
        record.setAverage(dto.getAverage());
        record.setMeasurement(dto.getMeasurement());
        record.setLitreQuantity(dto.getLitreQuantity());
        record.setTotalOilsChange(dto.getTotalOilsChange());
        record.setOtherOils(dto.getOtherOils());
        record.setNote(dto.getNote());
        if (record.getId() == null) {
            record.setCreatedBy(user);
        } else {
            record.setUpdatedBy(user);
        }
    }

    private void requireNonNegative(Double value, String label) {
        if (value == null || !Double.isFinite(value) || value < 0) {
            throw new IllegalArgumentException(label + " must be a number greater than or equal to 0");
        }
    }

    private double otherOilsAmount(String value) {
        if (value == null || value.isBlank()) {
            return 0;
        }
        try {
            double amount = Double.parseDouble(value.trim());
            if (Double.isFinite(amount)) {
                return amount;
            }
        } catch (NumberFormatException ignored) {
            // Other Oils also holds descriptive notes in existing import files.
            return 0;
        }
        throw new IllegalArgumentException("Other Oils must be a finite amount or a descriptive note");
    }
}
