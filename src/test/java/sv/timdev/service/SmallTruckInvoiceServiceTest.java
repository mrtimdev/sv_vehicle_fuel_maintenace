package sv.timdev.service;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import sv.timdev.entity.*;
import sv.timdev.repository.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SmallTruckInvoiceServiceTest {
    private final SmallTruckInvoiceRepository invoices = mock(SmallTruckInvoiceRepository.class);
    private final SmallTruckInvoicesVerifyRepository verifies = mock(SmallTruckInvoicesVerifyRepository.class);
    private final SmallTruckInvoiceService service = new SmallTruckInvoiceService(invoices, verifies, mock(TruckMaintenanceOperationGate.class));

    @Test void verifiesPositiveCategoriesAndRequiresOtherReason() {
        var invoice = new SmallTruckInvoice(); invoice.setKhb(2); invoice.setCoke(3); invoice.setFsmcg(1);
        when(invoices.findById(1L)).thenReturn(Optional.of(invoice));
        when(verifies.findByInvoiceId(1L)).thenReturn(Optional.empty());
        when(verifies.save(any())).thenAnswer(call -> call.getArgument(0));
        assertEquals(List.of("khb", "coke", "fsmcg", "other"), invoice.getRequiredFields());
        assertThrows(ResponseStatusException.class, () -> service.toggleFieldVerification(1L, "other", true, null, new User()));
        assertThrows(ResponseStatusException.class, () -> service.toggleFieldVerification(1L, "coke", false, " ", new User()));
        assertThrows(ResponseStatusException.class, () -> service.toggleFieldVerification(1L, "receipt", true, null, new User()));
        var result = service.verifyAllFields(1L, List.of(
                Map.of("field", "khb", "verified", true), Map.of("field", "coke", "verified", true),
                Map.of("field", "fsmcg", "verified", true), Map.of("field", "other", "verified", false, "reason", " No other invoices ")), new User());
        assertTrue(result.isAllActioned()); assertFalse(result.isAllVerified());
        assertEquals("No other invoices", result.getOtherReason());
        assertNotNull(result.getVerifiedAt());
    }

    @Test void validatesWholeSubmissionBeforeChangingSavedResults() {
        var invoice = new SmallTruckInvoice(); invoice.setKhb(2); invoice.setOther(1);
        var verify = new SmallTruckInvoicesVerify(); verify.setInvoice(invoice); verify.setKhbVerified(false); verify.setKhbReason("Original reason");
        when(invoices.findById(1L)).thenReturn(Optional.of(invoice));
        when(verifies.findByInvoiceId(1L)).thenReturn(Optional.of(verify));
        assertThrows(ResponseStatusException.class, () -> service.verifyAllFields(1L, List.of(
                Map.of("field", "khb", "verified", true), Map.of("field", "other", "verified", false)), new User()));
        assertFalse(verify.getKhbVerified()); assertEquals("Original reason", verify.getKhbReason());
        verify(verifies, never()).save(any());
    }
}
