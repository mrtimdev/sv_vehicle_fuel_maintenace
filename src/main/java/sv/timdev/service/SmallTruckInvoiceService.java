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

import sv.timdev.entity.SmallTruckInvoice;
import sv.timdev.entity.SmallTruckInvoicesVerify;
import sv.timdev.entity.User;
import sv.timdev.repository.SmallTruckInvoiceRepository;
import sv.timdev.repository.SmallTruckInvoicesVerifyRepository;

@Service
public class SmallTruckInvoiceService {

    private SmallTruckInvoiceRepository invoiceRepository;
    private SmallTruckInvoicesVerifyRepository verifyRepository;
    private TruckMaintenanceOperationGate maintenanceOperationGate;
    private DriverAppBlockingOperationGate driverAppOperationGate;

    public SmallTruckInvoiceService(SmallTruckInvoiceRepository invoices,
            SmallTruckInvoicesVerifyRepository verifies, TruckMaintenanceOperationGate gate) {
        this(invoices, verifies, gate, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public SmallTruckInvoiceService(SmallTruckInvoiceRepository invoices,
            SmallTruckInvoicesVerifyRepository verifies, TruckMaintenanceOperationGate gate,
            DriverAppBlockingOperationGate driverAppOperationGate) {
        this.invoiceRepository = invoices;
        this.verifyRepository = verifies;
        this.maintenanceOperationGate = gate;
        this.driverAppOperationGate = driverAppOperationGate;
    }

    public SmallTruckInvoice save(SmallTruckInvoice invoice) {
        return invoiceRepository.save(invoice);
    }

    public SmallTruckInvoice findById(Long id) {
        return invoiceRepository.findById(id).orElse(null);
    }

    @Transactional
    public SmallTruckInvoicesVerify toggleFieldVerification(
            Long invoiceId, String fieldName, boolean verified,
            String reason, User user) {

        SmallTruckInvoice invoice = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new RuntimeException("Invoice not found: " + invoiceId));
        if(invoice.getCompanySmallTruck()!=null && invoice.getCompanySmallTruck().getTruck()!=null) {
            maintenanceOperationGate.requireAvailable(invoice.getCompanySmallTruck().getTruck().getId());
            if (driverAppOperationGate != null) driverAppOperationGate.requireAvailable(invoice.getCompanySmallTruck().getTruck().getId());
        }

        SmallTruckInvoicesVerify verify = verifyRepository.findByInvoiceId(invoiceId)
                .orElse(new SmallTruckInvoicesVerify());

        if (verify.getInvoice() == null) {
            verify.setInvoice(invoice);
        }

        validateVerificationField(invoice, fieldName, verified, reason);
        verify.setFieldVerified(fieldName, verified, verified ? null : reason.trim());
        verify.setVerifiedBy(user);
        verify.setVerifiedAt(LocalDateTime.now());

        return verifyRepository.save(verify);
    }

    public Optional<SmallTruckInvoicesVerify> findVerifyByInvoiceId(Long invoiceId) {
        return verifyRepository.findByInvoiceId(invoiceId);
    }

    @Transactional
    public SmallTruckInvoicesVerify verifyAllFields(Long invoiceId,
            List<Map<String, Object>> fields, User user) {

        SmallTruckInvoice invoice = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new RuntimeException("Invoice not found: " + invoiceId));
        if(invoice.getCompanySmallTruck()!=null && invoice.getCompanySmallTruck().getTruck()!=null) {
            maintenanceOperationGate.requireAvailable(invoice.getCompanySmallTruck().getTruck().getId());
            if (driverAppOperationGate != null) driverAppOperationGate.requireAvailable(invoice.getCompanySmallTruck().getTruck().getId());
        }

        SmallTruckInvoicesVerify verify = verifyRepository.findByInvoiceId(invoiceId)
                .orElse(new SmallTruckInvoicesVerify());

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

    private void validateVerificationField(SmallTruckInvoice invoice, String field,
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

    public Map<Long, SmallTruckInvoicesVerify> getVerifyMapByInvoiceIds(List<Long> invoiceIds) {
        Map<Long, SmallTruckInvoicesVerify> map = new HashMap<>();
        if (invoiceIds == null || invoiceIds.isEmpty()) return map;

        List<SmallTruckInvoicesVerify> verifies = verifyRepository.findByInvoiceIdIn(invoiceIds);
        for (SmallTruckInvoicesVerify v : verifies) {
            map.put(v.getInvoice().getId(), v);
        }
        return map;
    }
}
