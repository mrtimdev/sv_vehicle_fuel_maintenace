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

import sv.timdev.dto.Status;
import sv.timdev.entity.DeliveryOrderDetails;
import sv.timdev.entity.User;
import sv.timdev.repository.CompanySmallTruckRepository;
import sv.timdev.repository.CompanyTruckRepository;

@Service
public class CompanyTruckDeliveryOrderService {
    public enum ReportType { BIG, SMALL }
    private final CompanyTruckRepository bigTrucks;
    private final CompanySmallTruckRepository smallTrucks;
    private final DeliveryOrderAttachmentStorage storage;

    public CompanyTruckDeliveryOrderService(CompanyTruckRepository bigTrucks, CompanySmallTruckRepository smallTrucks,
            DeliveryOrderAttachmentStorage storage) {
        this.bigTrucks = bigTrucks;
        this.smallTrucks = smallTrucks;
        this.storage = storage;
    }

    @Transactional(rollbackFor = IOException.class)
    public DeliveryOrderDetails save(ReportType type, Long id, String number, MultipartFile file, User user) throws IOException {
        if (number == null || number.isBlank()) throw new IllegalArgumentException("DO number is required");
        if (number.trim().length() > 100) throw new IllegalArgumentException("DO number must not exceed 100 characters");
        if (file != null && file.isEmpty() && file.getOriginalFilename() != null && !file.getOriginalFilename().isBlank()) {
            throw new IllegalArgumentException("Please choose a non-empty attachment");
        }
        if (type == ReportType.BIG) {
            var record = bigTrucks.findForDeliveryOrderUpdate(id).orElseThrow(this::notFound);
            requireDeducted(record.getStatus());
            var details = update(record.getDeliveryOrder(), number.trim(), file, user);
            record.setDeliveryOrder(details);
            record.setUpdatedBy(user);
            return details;
        }
        var record = smallTrucks.findForDeliveryOrderUpdate(id).orElseThrow(this::notFound);
        requireDeducted(record.getStatus());
        var details = update(record.getDeliveryOrder(), number.trim(), file, user);
        record.setDeliveryOrder(details);
        record.setUpdatedBy(user);
        return details;
    }

    private DeliveryOrderDetails update(DeliveryOrderDetails details, String number, MultipartFile file, User user)
            throws IOException {
        if (details == null) details = new DeliveryOrderDetails();
        if (file != null && !file.isEmpty()) {
            var stored = storage.store(file);
            String previousKey = details.getAttachmentKey();
            // Keep the existing file until the database commit succeeds; remove a new file on rollback.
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

    public record Attachment(String name, byte[] content) {}

    @Transactional(readOnly = true)
    public Attachment attachment(ReportType type, Long id) throws IOException {
        DeliveryOrderDetails details = type == ReportType.BIG
                ? bigTrucks.findById(id).orElseThrow(this::notFound).getDeliveryOrder()
                : smallTrucks.findById(id).orElseThrow(this::notFound).getDeliveryOrder();
        if (details == null || details.getAttachmentKey() == null) throw notFound();
        try {
            return new Attachment(details.getAttachmentName(), storage.read(details.getAttachmentKey()));
        } catch (java.nio.file.NoSuchFileException ex) {
            throw notFound();
        }
    }

    private void requireDeducted(Status status) {
        if (status != Status.DEDUCTED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This record is no longer in the deducted reports");
        }
    }

    private ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Report or attachment not found");
    }
}
