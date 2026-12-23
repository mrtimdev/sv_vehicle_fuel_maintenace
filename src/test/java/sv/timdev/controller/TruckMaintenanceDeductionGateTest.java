package sv.timdev.controller;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.*;
import java.time.LocalDate;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;
import sv.timdev.entity.*;
import sv.timdev.service.*;
import sv.timdev.dto.*;

class TruckMaintenanceDeductionGateTest {
    @ParameterizedTest @ValueSource(booleans={false,true})
    void directDeductionCannotBypassClosedMaintenance(boolean small){
        var gate=mock(TruckMaintenanceOperationGate.class);when(gate.blockedForOperation(1L)).thenReturn(true);when(gate.blockedMessage()).thenReturn("Closed maintenance");var shifts=mock(FuelShiftService.class);var loans=mock(FuelLoanService.class);var principal=mock(CustomUserDetails.class);when(principal.getUser()).thenReturn(new User());var truck=new Truck();truck.setId(1L);var flash=new RedirectAttributesModelMap();
        if(small){
            var service=mock(CompanySmallTruckService.class);var record=new CompanySmallTruck();record.setId(1L);record.setTruck(truck);record.setDate(LocalDate.now());when(service.findById(1L)).thenReturn(Optional.of(record));var controller=new CompanySmallTruckController(shifts,loans,service,null,null,null,null,null,gate);
            assertEquals("redirect:/company-small-trucks/user-record",controller.changeOilStatus(1L,"DEDUCTED","/company-small-trucks/user-record",null,null,null,null,flash,principal));assertEquals(Status.PENDING,record.getStatus());verify(service,never()).saveTruck(any());verify(service,never()).saveDeduction(any(),any());
        }else{
            var service=mock(CompanyTruckService.class);var record=new CompanyTruck();record.setId(1L);record.setTruck(truck);record.setDate(LocalDate.now());when(service.findById(1L)).thenReturn(Optional.of(record));var controller=new CompanyTruckController(shifts,service,null,null,null,null,null,null,loans,gate);
            assertEquals("redirect:/company-trucks/user-record",controller.changeOilStatus(1L,"DEDUCTED","/company-trucks/user-record",null,null,null,null,flash,principal));assertEquals(Status.PENDING,record.getStatus());verify(service,never()).saveTruck(any());verify(service,never()).saveDeduction(any());
        }
        assertTrue(flash.getFlashAttributes().get("error").toString().contains("Closed maintenance"));verifyNoInteractions(shifts,loans);
    }
}
