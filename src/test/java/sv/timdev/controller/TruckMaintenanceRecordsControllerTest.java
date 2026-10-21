package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.server.ResponseStatusException;
import sv.timdev.dto.TruckMaintenanceFilter;
import sv.timdev.entity.*;
import sv.timdev.enums.TruckMaintenanceStatus;
import sv.timdev.repository.*;
import sv.timdev.service.*;

class TruckMaintenanceRecordsControllerTest {
    private final TruckMaintenanceRepository repository=mock(TruckMaintenanceRepository.class);
    private final TruckMaintenanceService service=mock(TruckMaintenanceService.class);
    private final TruckMaintenanceController controller=new TruckMaintenanceController(repository,service,mock(TruckRepository.class),new TruckMaintenanceExcelService());
    private UsernamePasswordAuthenticationToken auth(String permission){return new UsernamePasswordAuthenticationToken("tester","",List.of(new SimpleGrantedAuthority(permission)));}
    @Test void initialPageDoesNotQueryRecordsAndAjaxSupportsAllPageSizesAndPageWindow() {
        controller.index(new TruckMaintenanceFilter(),new ExtendedModelMap(),auth("ROLE_ADMIN"));verifyNoInteractions(repository);
        for(String size:List.of("25","50","100","200","all")) {
            var filter=new TruckMaintenanceFilter();filter.setSize(size);
            when(repository.findAll(any(Specification.class),any(Pageable.class))).thenAnswer(i->Page.empty(i.getArgument(1)));
            var model=new ExtendedModelMap();controller.ajax(filter,false,false,model,auth("ROLE_ADMIN"));
            var records=(Page<?>)model.get("records");assertEquals(size.equals("all"),records.getPageable().isUnpaged());if(!size.equals("all"))assertEquals(Integer.parseInt(size),records.getPageable().getPageSize());
        }
        when(repository.findAll(any(Specification.class),any(Pageable.class))).thenReturn(new PageImpl<>(List.of(record(1L)),PageRequest.of(2,25),1000));
        var model=new ExtendedModelMap();var filter=new TruckMaintenanceFilter();filter.setPage(2);controller.ajax(filter,false,false,model,auth("ROLE_ADMIN"));assertEquals(List.of(0,1,2,3,4,-1,39),model.get("pageNumbers"));
    }
    @Test void invalidPageSizeAndDateRangeAreRejected() {
        var filter=new TruckMaintenanceFilter();filter.setSize("20");assertEquals(400,assertThrows(ResponseStatusException.class,()->controller.ajax(filter,false,false,new ExtendedModelMap(),auth("ROLE_ADMIN"))).getStatusCode().value());
        filter.setSize("25");filter.setStartDate(LocalDate.of(2026,10,8));filter.setEndDate(LocalDate.of(2026,10,7));assertThrows(ResponseStatusException.class,()->controller.ajax(filter,false,false,new ExtendedModelMap(),auth("ROLE_ADMIN")));
    }
    @Test void selectedExportIsExactAndStatusOnlyCannotExportOpenedRecords() throws Exception {
        var record=record(1L);when(repository.findAllById(List.of(1L))).thenReturn(List.of(record));
        var request=new TruckMaintenanceController.SelectionRequest(List.of(1L,1L));var response=controller.exportSelected(request,true,false,auth("TRUCK_MAINTENANCE_CHANGE_STATUS"));assertEquals(200,response.getStatusCode().value());
        try(var workbook=org.apache.poi.ss.usermodel.WorkbookFactory.create(new java.io.ByteArrayInputStream(response.getBody()))) {assertEquals(1,workbook.getSheetAt(0).getLastRowNum());assertEquals("License Plate",workbook.getSheetAt(0).getRow(0).getCell(2).getStringCellValue());assertEquals("EXPORT-1",workbook.getSheetAt(0).getRow(1).getCell(2).getStringCellValue());}
        record.setStatus(TruckMaintenanceStatus.OPENED);
        assertEquals(409,assertThrows(ResponseStatusException.class,()->controller.exportSelected(request,true,false,auth("TRUCK_MAINTENANCE_CHANGE_STATUS"))).getStatusCode().value());
        assertEquals(200,controller.exportSelected(request,false,true,auth("TRUCK_MAINTENANCE_OPENED_ACCESS")).getStatusCode().value());
    }
    @Test void missingOrEmptySelectionCannotProducePartialExport() {
        assertEquals(400,assertThrows(ResponseStatusException.class,()->controller.exportSelected(new TruckMaintenanceController.SelectionRequest(List.of()),false,false,auth("ROLE_ADMIN"))).getStatusCode().value());
        when(repository.findAllById(List.of(1L,2L))).thenReturn(List.of(record(1L)));
        assertEquals(409,assertThrows(ResponseStatusException.class,()->controller.exportSelected(new TruckMaintenanceController.SelectionRequest(List.of(1L,2L)),false,false,auth("ROLE_ADMIN"))).getStatusCode().value());
    }
    @Test void ajaxSelectionAcceptsExactStringIdsAndBulkDeleteReturnsJson() throws Exception {
        when(repository.findAllById(List.of(1L))).thenReturn(List.of(record(1L)));when(service.deleteSelected(List.of(1L))).thenReturn(1);
        var mvc=org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup(controller).build();
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/truck-maintenance/export/selected").principal(auth("ROLE_ADMIN")).contentType("application/json").content("{\"ids\":[\"1\"]}"))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk()).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Content-Disposition","attachment; filename=\"truck-maintenance-selected.xlsx\""));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/truck-maintenance/delete-selected").principal(auth("ROLE_ADMIN")).contentType("application/json").content("{\"ids\":[\"1\"]}"))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk()).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.deleted").value(1));
        verify(service).deleteSelected(List.of(1L));
    }
    private TruckMaintenance record(Long id){var r=new TruckMaintenance();r.setId(id);var truck=new Truck();truck.setId(10L);truck.setLicensePlate("EXPORT-1");r.setTruck(truck);r.setRequestDate(LocalDate.of(2026,10,7));r.setIntervalKm(new BigDecimal("4000"));r.setCurrentKm(BigDecimal.ZERO);r.setLastChangeKm(BigDecimal.ZERO);r.setNextRange(new BigDecimal("4000"));return r;}
}
