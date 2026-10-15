package sv.timdev.controller;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import sv.timdev.dto.CustomUserDetails;
import sv.timdev.entity.SmallTruckInvoice;
import sv.timdev.entity.SmallTruckInvoicesVerify;
import sv.timdev.service.SmallTruckInvoiceService;

@RestController
@RequestMapping("/api/small-truck-invoices")
public class SmallTruckInvoicesVerifyController {

    private SmallTruckInvoiceService invoiceService;

    public SmallTruckInvoicesVerifyController(SmallTruckInvoiceService invoiceService) {
        this.invoiceService = invoiceService;
    }

    @PostMapping("/verify")
    public Map<String, Object> toggleVerify(
            @RequestParam("invoiceId") Long invoiceId,
            @RequestParam("field") String field,
            @RequestParam("verified") boolean verified,
            @RequestParam(value = "reason", required = false) String reason,
            @AuthenticationPrincipal CustomUserDetails currentUser) {

        Map<String, Object> response = new HashMap<>();

        SmallTruckInvoicesVerify verify = invoiceService.toggleFieldVerification(
                invoiceId, field, verified, reason, currentUser.getUser());

        response.put("success", true);
        response.put("field", field);
        response.put("verified", verify.isFieldVerified(field));
        response.put("rejected", verify.isFieldRejected(field));
        response.put("reason", verify.getFieldReason(field));
        response.put("actionedCount", verify.getActionedCount());
        response.put("allActioned", verify.isAllActioned());
        response.put("verifiedCount", verify.getVerifiedCount());
        response.put("allVerified", verify.isAllVerified());

        return response;
    }

    @SuppressWarnings("unchecked")
    @PostMapping("/verify-all")
    public Map<String, Object> verifyAll(@RequestBody Map<String, Object> payload,
            @AuthenticationPrincipal CustomUserDetails currentUser) {

        Map<String, Object> response = new HashMap<>();

        Long invoiceId = ((Number) payload.get("invoiceId")).longValue();
        List<Map<String, Object>> fields = (List<Map<String, Object>>) payload.get("fields");

        SmallTruckInvoicesVerify verify = invoiceService.verifyAllFields(
                invoiceId, fields, currentUser.getUser());

        response.put("success", true);
        response.put("allActioned", verify.isAllActioned());
        response.put("actionedCount", verify.getActionedCount());
        response.put("allVerified", verify.isAllVerified());
        return response;
    }

    @GetMapping("/verify/{invoiceId}")
    public Map<String, Object> getVerifyStatus(@PathVariable Long invoiceId) {
        Map<String, Object> response = new HashMap<>();

        SmallTruckInvoice invoice = invoiceService.findById(invoiceId);
        if (invoice == null) {
            response.put("error", "Invoice not found");
            return response;
        }

        SmallTruckInvoicesVerify verify = invoiceService.findVerifyByInvoiceId(invoiceId)
                .orElse(null);

        response.put("invoiceId", invoiceId);
        response.put("khb", invoice.getKhb());
        response.put("coke", invoice.getCoke());
        response.put("fsmcg", invoice.getFsmcg());
        response.put("other", invoice.getOther());
        response.put("total", invoice.getTotal());

        if (verify != null) {
            Map<String, Object> verifyData = new HashMap<>();
            String[] fields = {"khb", "coke", "fsmcg", "other"};
            for (String f : fields) {
                Map<String, Object> fieldData = new HashMap<>();
                fieldData.put("verified", verify.isFieldVerified(f));
                fieldData.put("reason", verify.getFieldReason(f));
                verifyData.put(f, fieldData);
            }
            verifyData.put("verifiedCount", verify.getVerifiedCount());
            verifyData.put("allVerified", verify.isAllVerified());
            verifyData.put("verifiedBy", verify.getVerifiedBy() != null ? verify.getVerifiedBy().getUsername() : null);
            verifyData.put("verifiedAt", verify.getVerifiedAt());
            response.put("verify", verifyData);
        }

        return response;
    }
}
