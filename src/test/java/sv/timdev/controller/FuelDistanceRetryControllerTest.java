package sv.timdev.controller;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import sv.timdev.dto.CompanyTruckFuelBalance;
import sv.timdev.dto.Status;
import sv.timdev.entity.*;
import sv.timdev.repository.*;
import sv.timdev.service.*;

class FuelDistanceRetryControllerTest {
    @Test void retriesUseStoredValuesAndRequireAFailedDeduction() throws Exception {
        var big = mock(CompanyTruckRepository.class);
        var small = mock(CompanySmallTruckRepository.class);
        var loans = mock(FuelLoanService.class);
        var sync = mock(FuelDistanceSync.class);
        var mvc = MockMvcBuilders.standaloneSetup(new FuelDistanceRetryController(big,small,loans,sync,mock(FuelTripSync.class))).build();
        var truck = new Truck();
        truck.setLicensePlate("TEST");
        var b = new CompanyTruck();
        b.setTruck(truck); b.setId(5L); b.setDate(LocalDate.now()); b.setTotalKm(123d);
        var s = new CompanySmallTruck();
        s.setTruck(truck); s.setId(5L); s.setDate(LocalDate.now()); s.setTotalKm(0d);
        when(big.findById(5L)).thenReturn(Optional.of(b));
        when(small.findById(5L)).thenReturn(Optional.of(s));
        String bigPath = "/company-trucks/ajax/distance-sync/5";
        String smallPath = "/company-small-trucks/ajax/distance-sync/5";
        mvc.perform(post(bigPath)).andExpect(status().isConflict());
        mvc.perform(post(smallPath)).andExpect(status().isConflict());
        verifyNoInteractions(loans);
        b.setStatus(Status.DEDUCTED);
        s.setStatus(Status.DEDUCTED);
        mvc.perform(post(bigPath)).andExpect(status().isConflict());
        mvc.perform(post(smallPath)).andExpect(status().isConflict());
        verifyNoInteractions(loans);
        when(sync.failed("BIG-5")).thenReturn(true);
        when(sync.failed("SMALL-5")).thenReturn(true);
        when(loans.companySmallTruckBalances(List.of(s))).thenReturn(Map.of(5L,
                new CompanyTruckFuelBalance(BigDecimal.ONE, BigDecimal.valueOf(16))));
        when(sync.syncDeduction(b)).thenReturn(FuelDistanceSync.Result.SYNCED, FuelDistanceSync.Result.ALREADY_SYNCED);
        when(sync.syncDeduction(s,BigDecimal.valueOf(16))).thenReturn(FuelDistanceSync.Result.DISABLED,
                FuelDistanceSync.Result.FAILED, FuelDistanceSync.Result.SYNCED);
        mvc.perform(post(bigPath)).andExpect(status().isOk());
        mvc.perform(post(bigPath)).andExpect(status().isConflict());
        mvc.perform(post(smallPath)).andExpect(status().isConflict());
        mvc.perform(post(smallPath)).andExpect(status().isBadGateway());
        mvc.perform(post(smallPath)).andExpect(status().isOk());
        verify(big, never()).save(any());
        verify(small, never()).save(any());
    }
}
