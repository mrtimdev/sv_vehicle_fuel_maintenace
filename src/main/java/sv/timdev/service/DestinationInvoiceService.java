package sv.timdev.service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;

import lombok.AllArgsConstructor;
import sv.timdev.entity.Destination;
import sv.timdev.entity.DestinationInvoice;
import sv.timdev.entity.DestinationInvoiceVerify;
import sv.timdev.entity.User;
import sv.timdev.repository.DestinationInvoiceRepository;
import sv.timdev.repository.DestinationInvoiceVerifyRepository;

@Service
public class DestinationInvoiceService {

    private DestinationInvoiceRepository invoiceRepository;
    private DestinationInvoiceVerifyRepository verifyRepository;
    private TruckMaintenanceOperationGate maintenanceOperationGate;
    private DriverAppBlockingOperationGate driverAppOperationGate;

    public DestinationInvoiceService(DestinationInvoiceRepository invoiceRepository,
            DestinationInvoiceVerifyRepository verifyRepository,
            TruckMaintenanceOperationGate maintenanceOperationGate) {
        this(invoiceRepository, verifyRepository, maintenanceOperationGate, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public DestinationInvoiceService(DestinationInvoiceRepository invoiceRepository,
            DestinationInvoiceVerifyRepository verifyRepository,
            TruckMaintenanceOperationGate maintenanceOperationGate,
            DriverAppBlockingOperationGate driverAppOperationGate) {
        this.invoiceRepository = invoiceRepository;
        this.verifyRepository = verifyRepository;
        this.maintenanceOperationGate = maintenanceOperationGate;
        this.driverAppOperationGate = driverAppOperationGate;
    }

    public DestinationInvoice save(DestinationInvoice invoice) {
        return invoiceRepository.save(invoice);
    }

    public Optional<DestinationInvoice> findByDestinationId(Long destinationId) {
        return invoiceRepository.findByDestinationId(destinationId);
    }

    public DestinationInvoice findById(Long id) {
        return invoiceRepository.findById(id).orElse(null);
    }

    @Transactional
    public DestinationInvoice createOrUpdateInvoice(Destination destination,
            Integer khb, Integer generalCargo, Integer blSoNo,
            Integer eirOut, Integer eirIn, Integer deliveryNote,
            Integer receipt, Integer other, Integer total) {

        DestinationInvoice invoice = invoiceRepository.findByDestinationId(destination.getId())
                .orElse(new DestinationInvoice());

        invoice.setDestination(destination);
        invoice.setKhb(khb);
        invoice.setGeneralCargo(generalCargo);
        invoice.setBlSoNo(blSoNo);
        invoice.setEirOut(eirOut);
        invoice.setEirIn(eirIn);
        invoice.setDeliveryNote(deliveryNote);
        invoice.setReceipt(receipt);
        invoice.setOther(other);
        invoice.setTotal(total != null ? total : invoice.calculateTotal());

        return invoiceRepository.save(invoice);
    }

    @Transactional
    public DestinationInvoiceVerify toggleFieldVerification(
            Long invoiceId, String fieldName, boolean verified,
            String reason, User user) {

        DestinationInvoice invoice = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new RuntimeException("Invoice not found: " + invoiceId));
        if(invoice.getDestination()!=null && invoice.getDestination().getTruck()!=null) {
            maintenanceOperationGate.requireAvailable(invoice.getDestination().getTruck().getId());
            if (driverAppOperationGate != null) driverAppOperationGate.requireAvailable(invoice.getDestination().getTruck().getId());
        }

        DestinationInvoiceVerify verify = verifyRepository.findByInvoiceId(invoiceId)
                .orElse(new DestinationInvoiceVerify());

        if (verify.getInvoice() == null) {
            verify.setInvoice(invoice);
        }

        validateVerificationField(invoice, fieldName, verified, reason);
        verify.setFieldVerified(fieldName, verified, verified ? null : reason.trim());
        verify.setVerifiedBy(user);
        verify.setVerifiedAt(LocalDateTime.now());

        return verifyRepository.save(verify);
    }

    public Optional<DestinationInvoiceVerify> findVerifyByInvoiceId(Long invoiceId) {
        return verifyRepository.findByInvoiceId(invoiceId);
    }

    @Transactional
    public DestinationInvoiceVerify verifyAllFields(Long invoiceId,
            List<Map<String, Object>> fields, User user) {

        DestinationInvoice invoice = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new RuntimeException("Invoice not found: " + invoiceId));
        if(invoice.getDestination()!=null && invoice.getDestination().getTruck()!=null) {
            maintenanceOperationGate.requireAvailable(invoice.getDestination().getTruck().getId());
            if (driverAppOperationGate != null) driverAppOperationGate.requireAvailable(invoice.getDestination().getTruck().getId());
        }

        DestinationInvoiceVerify verify = verifyRepository.findByInvoiceId(invoiceId)
                .orElse(new DestinationInvoiceVerify());

        if (verify.getInvoice() == null) {
            verify.setInvoice(invoice);
        }

        List<String> requiredFields = invoice.getRequiredFields();
        if (fields == null || fields.size() != requiredFields.size()
                || !fields.stream().map(f -> f.get("field")).collect(java.util.stream.Collectors.toSet())
                        .equals(new java.util.HashSet<>(requiredFields))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Complete all required invoice fields.");
        }
        // Validate the entire submission before changing any saved verification.
        for (Map<String, Object> field : fields) {
            if (!(field.get("verified") instanceof Boolean)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose an invoice verification action.");
            }
            validateVerificationField(invoice, (String) field.get("field"),
                    (Boolean) field.get("verified"), (String) field.get("reason"));
        }
        for (Map<String, Object> field : fields) {
            boolean verified = (Boolean) field.get("verified");
            verify.setFieldVerified((String) field.get("field"), verified,
                    verified ? null : ((String) field.get("reason")).trim());
        }

        verify.setVerifiedBy(user);
        verify.setVerifiedAt(LocalDateTime.now());

        return verifyRepository.save(verify);
    }

    private void validateVerificationField(DestinationInvoice invoice, String field,
            boolean verified, String reason) {
        boolean noInvoices = "other".equals(field) && invoice.isCustomReasonRequired();
        if (!invoice.getRequiredFields().contains(field)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This invoice field does not require verification.");
        }
        if ((noInvoices && verified) || ((!verified || noInvoices) && (reason == null || reason.isBlank()))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    noInvoices ? "Enter the reason in Other Invoice." : "A reason is required for missing invoices.");
        }
    }

    public Map<Long, DestinationInvoiceVerify> getVerifyMapByInvoiceIds(List<Long> invoiceIds) {
        Map<Long, DestinationInvoiceVerify> map = new HashMap<>();
        if (invoiceIds == null || invoiceIds.isEmpty()) return map;

        List<DestinationInvoiceVerify> verifies = verifyRepository.findByInvoiceIdIn(invoiceIds);
        for (DestinationInvoiceVerify v : verifies) {
            map.put(v.getInvoice().getId(), v);
        }
        return map;
    }
}
