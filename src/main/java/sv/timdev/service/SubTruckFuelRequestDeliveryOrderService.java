package sv.timdev.service;

import java.io.IOException;
import java.time.LocalDateTime;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import sv.timdev.dto.ApproveStatus;
import sv.timdev.entity.DeliveryOrderDetails;
import sv.timdev.entity.User;
import sv.timdev.repository.FuelRequestRepository;
import sv.timdev.repository.SubTruckRepository;

@Service
public class SubTruckFuelRequestDeliveryOrderService {
    public enum ReportType { SUB_TRUCK, FUEL_REQUEST }

    private final SubTruckRepository subTrucks;
    private final FuelRequestRepository fuelRequests;
    private final DeliveryOrderAttachmentStorage storage;

    public SubTruckFuelRequestDeliveryOrderService(SubTruckRepository subTrucks,
            FuelRequestRepository fuelRequests, DeliveryOrderAttachmentStorage storage) {
        this.subTrucks = subTrucks;
        this.fuelRequests = fuelRequests;
        this.storage = storage;
    }

    @Transactional(rollbackFor = IOException.class)
    public DeliveryOrderDetails save(ReportType type, Long id, String number, MultipartFile file, User user)
            throws IOException {
        validate(number, file);
        if (type == ReportType.SUB_TRUCK) {
            var record = subTrucks.findForDeliveryOrderUpdate(id).orElseThrow(this::notFound);
            requireApproved(record.getStatus());
            var details = update(record.getDeliveryOrder(), number.trim(), file, user);
            record.setDeliveryOrder(details);
            record.setUpdatedBy(user);
            return details;
        }

        var record = fuelRequests.findForDeliveryOrderUpdate(id).orElseThrow(this::notFound);
        requireApproved(record.getStatus());
        var details = update(record.getDeliveryOrder(), number.trim(), file, user);
        record.setDeliveryOrder(details);
        record.setUpdatedBy(user);
        return details;
    }

    @Transactional(readOnly = true)
    public Attachment attachment(ReportType type, Long id) throws IOException {
        DeliveryOrderDetails details = type == ReportType.SUB_TRUCK
                ? subTrucks.findById(id).orElseThrow(this::notFound).getDeliveryOrder()
                : fuelRequests.findById(id).orElseThrow(this::notFound).getDeliveryOrder();
        if (details == null || details.getAttachmentKey() == null) throw notFound();
        try {
            return new Attachment(details.getAttachmentName(), storage.read(details.getAttachmentKey()));
        } catch (java.nio.file.NoSuchFileException ex) {
            throw notFound();
        }
    }

    private void validate(String number, MultipartFile file) {
        if (number == null || number.isBlank()) throw new IllegalArgumentException("DO number is required");
        if (number.trim().length() > 100) throw new IllegalArgumentException("DO number must not exceed 100 characters");
        if (file != null && file.isEmpty() && file.getOriginalFilename() != null && !file.getOriginalFilename().isBlank()) {
            throw new IllegalArgumentException("Please choose a non-empty attachment");
        }
    }

    private DeliveryOrderDetails update(DeliveryOrderDetails details, String number, MultipartFile file, User user)
            throws IOException {
        if (details == null) details = new DeliveryOrderDetails();
        if (file != null && !file.isEmpty()) {
            var stored = storage.store(file);
            String previousKey = details.getAttachmentKey();
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { storage.delete(previousKey); }
                @Override public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) storage.delete(stored.key());
                }
            });
            details.setAttachmentKey(stored.key());
            details.setAttachmentName(stored.name());
            details.setAttachmentSize(stored.size());
        }
        details.setNumber(number);
        details.setUpdatedAt(LocalDateTime.now());
        details.setUpdatedBy(user.getUsername());
        return details;
    }

    private void requireApproved(ApproveStatus status) {
        if (status != ApproveStatus.APPROVED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This record is no longer in the approved reports");
        }
    }

    private ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Report or attachment not found");
    }

    public record Attachment(String name, byte[] content) {}
}
