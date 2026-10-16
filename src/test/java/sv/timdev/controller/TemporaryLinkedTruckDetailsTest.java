package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.List;
import java.util.Map;
import java.math.BigDecimal;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.server.ResponseStatusException;
import sv.timdev.entity.*;
import sv.timdev.dto.*;
import sv.timdev.service.*;

class TemporaryLinkedTruckDetailsTest {
    @ParameterizedTest @ValueSource(booleans = {true, false})
    void loadsTheLinkedMainRecordRatherThanTheTemporaryRecord(boolean isBig) {
        var big = mock(TemporaryCompanyTruckService.class); var small = mock(TemporaryCompanySmallTruckService.class);
        var loans = mock(FuelLoanService.class);
        var controller = new TemporaryLinkedTruckDetailsController(big, small, loans);
        var model = new ExtendedModelMap();
        var balance = new CompanyTruckFuelBalance(BigDecimal.TEN, BigDecimal.ZERO);
        var temporaryBig = new TemporaryCompanyTruck(); var mainBig = new CompanyTruck(); mainBig.setId(8L);
        var temporarySmall = new TemporaryCompanySmallTruck(); var mainSmall = new CompanySmallTruck(); mainSmall.setId(9L);
        temporaryBig.setCompanyTruck(mainBig); temporarySmall.setCompanySmallTruck(mainSmall);
        temporaryBig.setStatus(Status.DEDUCTED); temporarySmall.setStatus(Status.DEDUCTED);
        when(big.getById(7L)).thenReturn(temporaryBig); when(small.getById(7L)).thenReturn(temporarySmall);
        when(loans.companyTruckBalances(List.of(mainBig))).thenReturn(Map.of(8L, balance));
        when(loans.companySmallTruckBalances(List.of(mainSmall))).thenReturn(Map.of(9L, balance));
        assertEquals(isBig ? "company-trucks/details :: details" : "company-small-trucks/details :: details",
                isBig ? controller.bigDetails(7L, model) : controller.smallDetails(7L, model));
        assertSame(isBig ? mainBig : mainSmall, model.get("record")); assertSame(balance, model.get("balance"));
        temporaryBig.setStatus(Status.PENDING); temporarySmall.setStatus(Status.PENDING);
        var error = assertThrows(ResponseStatusException.class,
                () -> { if (isBig) controller.bigDetails(7L, model); else controller.smallDetails(7L, model); });
        assertEquals(404, error.getStatusCode().value());
        temporaryBig.setStatus(Status.DEDUCTED); temporarySmall.setStatus(Status.DEDUCTED);
        temporaryBig.setCompanyTruck(null); temporarySmall.setCompanySmallTruck(null);
        assertThrows(ResponseStatusException.class,
                () -> { if (isBig) controller.bigDetails(7L, model); else controller.smallDetails(7L, model); });
    }
}
