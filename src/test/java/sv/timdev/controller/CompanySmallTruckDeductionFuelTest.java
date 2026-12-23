package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;
import sv.timdev.dto.CompanyTruckFuelBalance;
import sv.timdev.dto.CustomUserDetails;
import sv.timdev.dto.Status;
import sv.timdev.entity.CompanySmallTruck;
import sv.timdev.entity.User;
import sv.timdev.service.CompanySmallTruckService;
import sv.timdev.service.FuelLoanService;

class CompanySmallTruckDeductionFuelTest {
    @Test void directDeductionStillAllowsPreviouslyFilledTruckWithZeroBalance() {
        var service = mock(CompanySmallTruckService.class);
        var loans = mock(FuelLoanService.class);
        var controller = new CompanySmallTruckController(mock(sv.timdev.service.FuelShiftService.class), loans, service, null, mock(sv.timdev.service.NotificationService.class), null, null, null,org.mockito.Mockito.mock(sv.timdev.service.TruckMaintenanceOperationGate.class));
        var record = new CompanySmallTruck();var truck=new sv.timdev.entity.Truck();truck.setId(1L);record.setTruck(truck);
        record.setId(1L); record.setDate(LocalDate.of(2026, 10, 5));
        when(service.findById(1L)).thenReturn(Optional.of(record));
        when(loans.companySmallTruckBalances(List.of(record))).thenReturn(Map.of(1L,
                new CompanyTruckFuelBalance(BigDecimal.TEN, BigDecimal.ZERO)));
        var principal = mock(CustomUserDetails.class);
        when(principal.getUser()).thenReturn(new User());
        var redirect = new RedirectAttributesModelMap();
        assertEquals("redirect:/company-small-trucks/user-record", controller.changeOilStatus(1L,
                "DEDUCTED", "/company-small-trucks/user-record", null, null, null, null, redirect, principal));
        assertEquals(Status.DEDUCTED, record.getStatus());
        verify(service).saveDeduction(record, BigDecimal.ZERO);
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"pending", "partial", "missing-reason", "complete"})
    void invoiceVerificationIsRequiredBeforeDeduction(String state) {
        var service = mock(CompanySmallTruckService.class);
        var loans = mock(FuelLoanService.class);
        var shifts = mock(sv.timdev.service.FuelShiftService.class);
        var controller = new CompanySmallTruckController(shifts, loans, service, null, mock(sv.timdev.service.NotificationService.class), null, null, null,
                mock(sv.timdev.service.TruckMaintenanceOperationGate.class));
        var record = new CompanySmallTruck(); var truck = new sv.timdev.entity.Truck(); truck.setId(1L); record.setTruck(truck);
        record.setId(1L); record.setDate(LocalDate.of(2026, 10, 14));
        var invoice = new sv.timdev.entity.SmallTruckInvoice(); invoice.setKhb(1); invoice.setOther(1); record.setSmallTruckInvoice(invoice);
        if (!state.equals("pending")) {
            var verification = new sv.timdev.entity.SmallTruckInvoicesVerify(); verification.setInvoice(invoice); invoice.setVerify(verification);
            verification.setKhbVerified(true);
            if (!state.equals("partial")) verification.setOtherVerified(false);
            if (state.equals("complete")) verification.setOtherReason("Missing other invoice");
        }
        when(service.findById(1L)).thenReturn(Optional.of(record));
        // Once verification is complete, the existing fuel check must still run.
        when(loans.companySmallTruckBalances(List.of(record))).thenReturn(Map.of(1L, new CompanyTruckFuelBalance(BigDecimal.TEN, BigDecimal.ZERO)));
        var principal = mock(CustomUserDetails.class); when(principal.getUser()).thenReturn(new User());
        var redirect = new RedirectAttributesModelMap();
        assertEquals("redirect:/company-small-trucks/user-record", controller.changeOilStatus(1L, "DEDUCTED",
                "/company-small-trucks/user-record", null, null, null, null, redirect, principal));
        if (state.equals("complete")) {
            assertEquals(Status.DEDUCTED, record.getStatus());
            verify(service).saveDeduction(record, BigDecimal.ZERO);
        } else {
            assertEquals(Status.PENDING, record.getStatus());
            assertTrue(redirect.getFlashAttributes().get("error").toString().contains("Complete invoice verification"));
            verify(service, never()).saveDeduction(any(), any());
            verifyNoInteractions(shifts, loans);
        }
    }
    @Test void completedVerificationWithMissingReasonAllowsDeductionWhenFuelRemains() {
        var service = mock(CompanySmallTruckService.class);
        var loans = mock(FuelLoanService.class);
        var shifts = mock(sv.timdev.service.FuelShiftService.class);
        var notifications = mock(sv.timdev.service.NotificationService.class);
        var controller = new CompanySmallTruckController(shifts, loans, service, null, notifications, null, null, null,
                mock(sv.timdev.service.TruckMaintenanceOperationGate.class));
        var record = new CompanySmallTruck(); var truck = new sv.timdev.entity.Truck(); truck.setId(1L); record.setTruck(truck);
        record.setId(1L); record.setDate(LocalDate.of(2026, 10, 14));
        var invoice = new sv.timdev.entity.SmallTruckInvoice(); invoice.setKhb(1); invoice.setOther(0); record.setSmallTruckInvoice(invoice);
        var verification = new sv.timdev.entity.SmallTruckInvoicesVerify(); verification.setInvoice(invoice); invoice.setVerify(verification);
        verification.setKhbVerified(true); verification.setOtherVerified(false); verification.setOtherReason("No other invoices");
        when(service.findById(1L)).thenReturn(Optional.of(record));
        when(loans.companySmallTruckBalances(List.of(record))).thenReturn(Map.of(1L, CompanyTruckFuelBalance.from(50D, BigDecimal.TEN, BigDecimal.ZERO)));
        var principal = mock(CustomUserDetails.class); var user = new User(); when(principal.getUser()).thenReturn(user);
        var shift = new sv.timdev.entity.FuelShift(); when(shifts.operationShift(user)).thenReturn(shift);
        var redirect = new RedirectAttributesModelMap();
        assertEquals("redirect:/company-small-trucks/user-record", controller.changeOilStatus(1L, "DEDUCTED",
                "/company-small-trucks/user-record", null, null, null, null, redirect, principal));
        assertEquals(Status.DEDUCTED, record.getStatus()); assertSame(user, record.getDeductedBy());
        assertSame(shift, record.getFuelShift()); assertNotNull(record.getDeductedAt());
        verify(service).saveDeduction(record, new BigDecimal("50.00"));
    }
}
