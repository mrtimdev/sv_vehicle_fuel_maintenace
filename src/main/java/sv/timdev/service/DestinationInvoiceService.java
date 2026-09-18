package sv.timdev.service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.AllArgsConstructor;
import sv.timdev.entity.Destination;
import sv.timdev.entity.DestinationInvoice;
import sv.timdev.entity.DestinationInvoiceVerify;
import sv.timdev.entity.User;
import sv.timdev.repository.DestinationInvoiceRepository;
import sv.timdev.repository.DestinationInvoiceVerifyRepository;

@AllArgsConstructor
@Service
public class DestinationInvoiceService {

    private DestinationInvoiceRepository invoiceRepository;
    private DestinationInvoiceVerifyRepository verifyRepository;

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

        DestinationInvoiceVerify verify = verifyRepository.findByInvoiceId(invoiceId)
                .orElse(new DestinationInvoiceVerify());

        if (verify.getInvoice() == null) {
            verify.setInvoice(invoice);
        }

        verify.setFieldVerified(fieldName, verified, verified ? null : reason);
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

        DestinationInvoiceVerify verify = verifyRepository.findByInvoiceId(invoiceId)
                .orElse(new DestinationInvoiceVerify());

        if (verify.getInvoice() == null) {
            verify.setInvoice(invoice);
        }

        for (Map<String, Object> f : fields) {
            String fieldName = (String) f.get("field");
            boolean verified = Boolean.parseBoolean(f.get("verified").toString());
            String reason = verified ? null : (String) f.get("reason");
            verify.setFieldVerified(fieldName, verified, reason);
        }

        verify.setVerifiedBy(user);
        verify.setVerifiedAt(LocalDateTime.now());

        return verifyRepository.save(verify);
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
