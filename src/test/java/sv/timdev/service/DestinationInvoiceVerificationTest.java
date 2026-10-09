package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.server.ResponseStatusException;

import sv.timdev.entity.DestinationInvoice;
import sv.timdev.entity.DestinationInvoiceVerify;
import sv.timdev.repository.DestinationInvoiceRepository;
import sv.timdev.repository.DestinationInvoiceVerifyRepository;

class DestinationInvoiceVerificationTest {
    private final DestinationInvoiceRepository invoices = mock(DestinationInvoiceRepository.class);
    private final DestinationInvoiceVerifyRepository verifications = mock(DestinationInvoiceVerifyRepository.class);
    private final TruckMaintenanceOperationGate gate=mock(TruckMaintenanceOperationGate.class);
    private final DestinationInvoiceService service = new DestinationInvoiceService(invoices, verifications,gate);
    private final DestinationInvoice invoice = new DestinationInvoice();

    @BeforeEach
    void setup() {
        invoice.setId(1L);
        when(invoices.findById(1L)).thenReturn(Optional.of(invoice));
        when(verifications.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test void closedMaintenanceBlocksBothVerificationEndpointsBeforeSaving(){
        var truck=new sv.timdev.entity.Truck();truck.setId(10L);var destination=new sv.timdev.entity.Destination();destination.setTruck(truck);invoice.setDestination(destination);
        doThrow(new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,"Closed maintenance")).when(gate).requireAvailable(10L);
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->service.toggleFieldVerification(1L,"khb",true,null,new sv.timdev.entity.User()));assertThrows(org.springframework.web.server.ResponseStatusException.class,()->service.verifyAllFields(1L,List.of(),new sv.timdev.entity.User()));verify(verifications,never()).save(any());
    }
    @Test
    void savesOnlyOtherReasonWhenAllQuantitiesAreZeroOrEmpty() {
        invoice.setKhb(0);
        invoice.setTotal(0);
        var result = service.verifyAllFields(1L, List.of(field("other", false, "  No slips issued  ")), null);

        assertEquals("No slips issued", result.getOtherReason());
        assertTrue(result.isAllActioned());
        assertEquals(1, result.getActionedCount());
        assertEquals(1, invoice.getRequiredVerificationCount());
        assertFalse(result.isAllVerified());
        assertNull(result.getKhbVerified());
        verify(verifications).save(result);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { "  " })
    void rejectsEmptyOtherReasonInBulkAndSingleFieldSubmissions(String reason) {
        assertThrows(ResponseStatusException.class,
                () -> service.verifyAllFields(1L, List.of(field("other", false, reason)), null));
        assertThrows(ResponseStatusException.class,
                () -> service.toggleFieldVerification(1L, "other", false, reason, null));
        verify(verifications, never()).save(any());
    }

    @Test
    void cannotApproveZeroInvoicesWithoutTheOtherReason() {
        assertThrows(ResponseStatusException.class,
                () -> service.verifyAllFields(1L, List.of(field("other", true, null)), null));
        verify(verifications, never()).save(any());
    }

    @Test
    void requiresOnlyPositiveQuantitiesAndKeepsMissingInvoiceReason() {
        invoice.setKhb(2);
        invoice.setReceipt(1);
        invoice.setOther(0);
        var result = service.verifyAllFields(1L,
                List.of(field("khb", true, null), field("receipt", false, "Missing receipt"), field("other", false, "Custom explanation")), null);

        assertEquals(List.of("khb", "receipt"), invoice.getPositiveFields());
        assertTrue(result.isAllActioned());
        assertEquals(3, result.getActionedCount());
        assertEquals(1, result.getVerifiedCount());
        assertFalse(result.isAllVerified());
        assertEquals("Missing receipt", result.getReceiptReason());
        assertEquals(Boolean.FALSE, result.getOtherVerified());
    }

    @Test
    void rejectsIncompleteOrDuplicateActionsAndMissingRejectionReasons() {
        invoice.setKhb(2);
        invoice.setReceipt(1);
        for (var fields : List.of(
                List.of(field("khb", true, null)),
                List.of(field("khb", true, null), field("khb", true, null)),
                List.of(field("khb", true, null), field("receipt", false, " ")),
                List.of(field("khb", true, null), field("other", true, null)))) {
            assertThrows(ResponseStatusException.class, () -> service.verifyAllFields(1L, fields, null));
        }
        verify(verifications, never()).save(any());
    }

    @Test
    void recalculatesCompletionUsingCurrentQuantitiesAndIgnoresOldZeroFieldActions() {
        var result = new DestinationInvoiceVerify();
        result.setInvoice(invoice);
        result.setKhbVerified(true);
        invoice.setKhb(1);
        invoice.setOther(1);
        result.setOtherVerified(true);
        assertTrue(result.isAllActioned());
        assertTrue(result.isAllVerified());

        invoice.setReceipt(1);
        assertFalse(result.isAllActioned());
        result.setReceiptVerified(false);
        assertFalse(result.isAllActioned());
        result.setReceiptReason("Missing");
        assertTrue(result.isAllActioned());

        invoice.setKhb(0);
        invoice.setReceipt(0);
        invoice.setOther(0);
        result.setOtherVerified(true);
        assertFalse(result.isAllActioned());
        assertEquals(0, result.getActionedCount());
        result.setOtherReason("No invoices");
        assertTrue(result.isAllActioned());
    }

    @Test
    void positiveKhbStillRequiresCustomReasonUnlessOtherIsPositive() {
        invoice.setKhb(1);
        assertThrows(ResponseStatusException.class, () -> service.verifyAllFields(1L, List.of(field("khb", true, null)), null));
        var result = service.verifyAllFields(1L, List.of(field("khb", true, null), field("other", false, "KHB only")), null);
        assertTrue(result.isAllActioned()); assertEquals(2, result.getActionedCount());
        invoice.setOther(1);
        assertThrows(ResponseStatusException.class, () -> service.toggleFieldVerification(1L, "other", false, " ", null));
        result = service.verifyAllFields(1L, List.of(field("khb", true, null), field("other", true, null)), null);
        assertTrue(result.isAllActioned()); assertNull(result.getOtherReason());
    }

    private Map<String, Object> field(String name, boolean verified, String reason) {
        Map<String, Object> field = new HashMap<>();
        field.put("field", name);
        field.put("verified", verified);
        field.put("reason", reason);
        return field;
    }
}
