package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.Test;
import sv.timdev.dto.CompanyTruckFuelBalance;
import sv.timdev.entity.*;
import sv.timdev.repository.*;

class FuelShiftDetailReportServiceTest {
    @Test void usesLinkedRecordsAndExistingLoanBalancesForBothTruckTypes() {
        var shifts = mock(FuelShiftService.class);
        var trucks = mock(CompanyTruckRepository.class);
        var smallTrucks = mock(CompanySmallTruckRepository.class);
        var loans = mock(FuelLoanService.class);
        var service = new FuelShiftDetailReportService(shifts, trucks, smallTrucks, loans);
        var admin = new User();
        var shift = new FuelShift(); shift.setGrandTotal(new BigDecimal("110"));
        var truck = new Truck(); truck.setLicensePlate("TEST-123");
        var company = new CompanyTruck(); company.setId(1L); company.setTruck(truck); company.setTotalOilsChange(100.0);
        var small = new CompanySmallTruck(); small.setId(2L); small.setTruck(truck); small.setTotalOilsChange(50.0);
        when(shifts.details(7L, admin)).thenReturn(shift);
        when(trucks.findByFuelShift_IdOrderByIdAsc(7L)).thenReturn(List.of(company));
        when(smallTrucks.findByFuelShift_IdOrderByIdAsc(7L)).thenReturn(List.of(small));
        when(loans.companyTruckBalances(List.of(company))).thenReturn(Map.of(1L, CompanyTruckFuelBalance.from(100.0, new BigDecimal("30"), new BigDecimal("30"))));
        when(loans.companySmallTruckBalances(List.of(small))).thenReturn(Map.of(2L, CompanyTruckFuelBalance.from(50.0, new BigDecimal("10"), new BigDecimal("10"))));
        var report = service.details(7L, admin);
        assertEquals(2, report.recordCount());
        assertEquals(0, new BigDecimal("150").compareTo(report.fuel()));
        assertEquals(0, new BigDecimal("40").compareTo(report.loan()));
        assertEquals(0, new BigDecimal("110").compareTo(report.remaining()));
        assertEquals(0, report.difference().signum());
        assertEquals("TEST-123", report.smallTrucks().rows().get(0).plate());
        verify(loans).companyTruckBalances(List.of(company));
        verify(loans).companySmallTruckBalances(List.of(small));
        verifyNoMoreInteractions(loans);
    }
    @Test void emptyOpenShiftHasNoMeterDifference() {
        var shifts = mock(FuelShiftService.class); var trucks = mock(CompanyTruckRepository.class);
        var small = mock(CompanySmallTruckRepository.class); var loans = mock(FuelLoanService.class);
        when(shifts.details(eq(7L), any())).thenReturn(new FuelShift());
        when(trucks.findByFuelShift_IdOrderByIdAsc(7L)).thenReturn(List.of());
        when(small.findByFuelShift_IdOrderByIdAsc(7L)).thenReturn(List.of());
        var report = new FuelShiftDetailReportService(shifts, trucks, small, loans).details(7L, new User());
        assertEquals(0, report.recordCount()); assertEquals(BigDecimal.ZERO, report.remaining()); assertNull(report.difference());
    }
}
