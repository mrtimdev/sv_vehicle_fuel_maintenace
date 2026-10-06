package sv.timdev.controller;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.*;
import org.springframework.http.ResponseEntity;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;
import sv.timdev.service.*;
import sv.timdev.entity.FuelShift;

class AdminFuelShiftControllerTest {
    @Test void exportIncludesEveryFilteredResultRegardlessOfDisplayedPage() throws Exception {
        var shifts=mock(FuelShiftService.class);var exports=mock(FuelShiftExportService.class);
        var controller=new AdminFuelShiftController(mock(FuelShiftSetupService.class),shifts,exports,new sv.timdev.config.WebConfig().messageSource(),mock(FuelCabinetService.class));
        var date=LocalDate.of(2026,10,5);var shift=new FuelShift();
        when(shifts.report(7L,null,date,date,0,201)).thenReturn(new PageImpl<>(List.of(shift)));
        when(exports.workbook(List.of(shift))).thenReturn(new byte[]{1,2,3});
        var result=controller.reports(7L,null,date,date,4,true,new ExtendedModelMap(),new RedirectAttributesModelMap());
        assertInstanceOf(ResponseEntity.class,result);assertArrayEquals(new byte[]{1,2,3},(byte[])((ResponseEntity<?>)result).getBody());
        verify(exports).workbook(List.of(shift));
    }
    @Test void oversizedExportRequiresNarrowerFiltersBeforeReadingPhotos() throws Exception {
        var shifts=mock(FuelShiftService.class);var exports=mock(FuelShiftExportService.class);
        var controller=new AdminFuelShiftController(mock(FuelShiftSetupService.class),shifts,exports,new sv.timdev.config.WebConfig().messageSource(),mock(FuelCabinetService.class));
        when(shifts.report(null,null,null,null,0,201)).thenReturn(new PageImpl<>(List.of(new FuelShift()),PageRequest.of(0,201),300));
        var redirect=new RedirectAttributesModelMap();
        assertEquals("redirect:/admin/fuel-shifts/reports",controller.reports(null,null,null,null,0,true,new ExtendedModelMap(),redirect));
        assertTrue(redirect.getFlashAttributes().containsKey("error"));verifyNoInteractions(exports);
    }
}
