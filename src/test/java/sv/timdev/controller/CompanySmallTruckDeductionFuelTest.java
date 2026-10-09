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
    @Test void directDeductionRequestWithZeroFuelDoesNotChangeStatusOrSave() {
        var service = mock(CompanySmallTruckService.class);
        var loans = mock(FuelLoanService.class);
        var controller = new CompanySmallTruckController(mock(sv.timdev.service.FuelShiftService.class), loans, service, null, null, null, null, null,org.mockito.Mockito.mock(sv.timdev.service.TruckMaintenanceOperationGate.class));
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
        assertEquals(Status.PENDING, record.getStatus());
        assertTrue(redirect.getFlashAttributes().get("error").toString().contains("Total Fuel is 0 L"));
        verify(service, never()).saveTruck(any());
    }
}
