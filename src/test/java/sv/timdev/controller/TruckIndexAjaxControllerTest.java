package sv.timdev.controller;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.mock.web.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import sv.timdev.service.*;

class TruckIndexAjaxControllerTest {
    @Configuration @EnableMethodSecurity(proxyTargetClass = true) static class Config {
        @Bean TruckIndexOperations operations(){return mock(TruckIndexOperations.class);}
        @Bean TruckArrivals arrivals(){return mock(TruckArrivals.class);}
        @Bean TruckQuickLinks links(){return new TruckQuickLinks("");}
        @Bean CompanyTruckController big(){return mock(CompanyTruckController.class);}
        @Bean CompanySmallTruckController small(){return mock(CompanySmallTruckController.class);}
        @Bean TruckReportClearService clearService(){return mock(TruckReportClearService.class);}
        @Bean TruckIndexAjaxController controller(TruckIndexOperations operations, CompanyTruckController big, CompanySmallTruckController small, TruckReportClearService clearService){
            return new TruckIndexAjaxController(operations, big, small, clearService);
        }
    }
    AnnotationConfigApplicationContext context;MockMvc mvc;TruckIndexOperations operations;
    @BeforeEach void setup(){context=new AnnotationConfigApplicationContext(Config.class);operations=context.getBean(TruckIndexOperations.class);mvc=MockMvcBuilders.standaloneSetup(context.getBean(TruckIndexAjaxController.class)).build();auth("ROLE_ADMIN");}
    @AfterEach void close(){SecurityContextHolder.clearContext();context.close();}
    void auth(String permission){SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("user",null,List.of(new SimpleGrantedAuthority(permission))));}
    @Test void deleteRequestsDispatchToTheCorrectTruckType() throws Exception {
        when(operations.deleteBig(List.of(1L,2L))).thenReturn(2);when(operations.deleteSmall(List.of(3L))).thenReturn(1);
        mvc.perform(post("/company-trucks/ajax/delete").servletPath("/company-trucks/ajax/delete").contentType("application/json").content("{\"ids\":[1,2]}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.count").value(2));
        mvc.perform(post("/company-small-trucks/ajax/delete").servletPath("/company-small-trucks/ajax/delete").contentType("application/json").content("{\"ids\":[3]}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.count").value(1));
        verify(operations).deleteBig(List.of(1L,2L));verify(operations).deleteSmall(List.of(3L));
    }
    @Test void exportCarriesDateSearchLicenseStatusPageAndSelection() throws Exception {
        when(operations.bigExport(any(),any(),anyInt(),any(),any())).thenReturn(List.of());
        mvc.perform(post("/company-trucks/ajax/export").servletPath("/company-trucks/ajax/export").param("scope","selected").param("page","2").param("size","20").param("query","KHB").param("licensePlate","3H").param("startDate","Oct 01, 2026").param("endDate","Oct 20, 2026").param("status","PENDING").param("reviseStatus","REVISED").param("clearStatus","CLEARED").contentType("application/json").content("{\"ids\":[1,3]}"))
            .andExpect(status().isOk());
        verify(operations).bigExport(argThat(f->"KHB".equals(f.query()) && "3H".equals(f.licensePlate()) && f.startDate().getDayOfMonth()==1 && f.endDate().getDayOfMonth()==20 && f.status()==sv.timdev.dto.Status.PENDING && f.reviseStatus()==sv.timdev.enums.ReviseStatus.REVISED && f.clearStatus()==sv.timdev.enums.ClearStatus.CLEARED),eq("selected"),eq(2),eq("20"),eq(List.of(1L,3L)));
    }
    @Test void exportHandlesEmptyParametersAndVariousPageSizes() throws Exception {
        when(operations.bigExport(any(),any(),anyInt(),any(),any())).thenReturn(List.of());
        when(operations.smallExport(any(),any(),anyInt(),any(),any())).thenReturn(List.of());
        mvc.perform(post("/company-trucks/ajax/export")
                .servletPath("/company-trucks/ajax/export")
                .param("page", "1")
                .param("size", "50")
                .param("query", "")
                .param("startDate", "")
                .param("endDate", "")
                .param("reviseStatus", "")
                .param("clearStatus", "")
                .param("status", "PENDING")
                .param("scope", "page")
                .contentType("application/json")
                .content("{}"))
            .andExpect(status().isOk());
        mvc.perform(post("/company-trucks/ajax/export")
                .servletPath("/company-trucks/ajax/export")
                .param("page", "0")
                .param("size", "all")
                .param("scope", "all")
                .contentType("application/json")
                .content("{}"))
            .andExpect(status().isOk());
        mvc.perform(post("/company-small-trucks/ajax/export")
                .servletPath("/company-small-trucks/ajax/export")
                .param("page", "1")
                .param("size", "all")
                .param("scope", "page")
                .contentType("application/json")
                .content("{}"))
            .andExpect(status().isOk());
    }
    @Test void exportResponsesAreReadableExcelFilesForBothTruckTypes() throws Exception {
        var bigRecord=new sv.timdev.entity.CompanyTruck();var smallRecord=new sv.timdev.entity.CompanySmallTruck();
        var truck=new sv.timdev.entity.Truck();truck.setLicensePlate("3H-2026");truck.setSizeOfTruck("5T");
        bigRecord.setId(1L);bigRecord.setTruck(truck);bigRecord.setDate(java.time.LocalDate.of(2026,10,20));bigRecord.setStatus(sv.timdev.dto.Status.PENDING);
        var smallRecordNullTruck = new sv.timdev.entity.CompanySmallTruck();
        smallRecordNullTruck.setId(3L);
        smallRecord.setId(2L);smallRecord.setTruck(truck);smallRecord.setDate(java.time.LocalDate.of(2026,10,20));
        when(operations.bigExport(any(),eq("selected"),anyInt(),any(),any())).thenReturn(List.of(bigRecord));
        when(operations.smallExport(any(),eq("selected"),anyInt(),any(),any())).thenReturn(List.of(smallRecord, smallRecordNullTruck));
        var bigFormatter=new CompanyTruckController(null,null,null,null,null,null,null,null,null,null);
        var smallFormatter=new CompanySmallTruckController(null,null,null,null,null,null,null,null,null);
        var download=MockMvcBuilders.standaloneSetup(new TruckIndexAjaxController(operations,bigFormatter,smallFormatter,context.getBean(TruckReportClearService.class))).build();
        for(String base:List.of("/company-trucks","/company-small-trucks")) {
            var response=download.perform(post(base+"/ajax/export").servletPath(base+"/ajax/export").param("scope","selected").contentType("application/json").content("{\"ids\":[1]}"))
                .andExpect(status().isOk()).andExpect(content().contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")).andReturn().getResponse();
            try(var workbook=new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(response.getContentAsByteArray()))) {
                var sheet=workbook.getSheetAt(0);boolean found=false;
                for(var row:sheet)for(var cell:row)if(cell.toString().contains("3H-2026"))found=true;
                assertTrue(found);assertTrue(sheet.getMergedRegions().size()>0);assertNotNull(sheet.getPaneInformation());
            }
        }
    }
    @Test void modulePermissionIsRequiredAndDatabaseErrorsDoNotLeakSql() throws Exception {
        auth("ROLE_USER");var controller=context.getBean(TruckIndexAjaxController.class);
        assertThrows(org.springframework.security.access.AccessDeniedException.class,()->controller.delete(new TruckIndexAjaxController.Selection(List.of(1L)),new MockHttpServletRequest()));
        verifyNoInteractions(operations);
        auth("ROLE_ADMIN");when(operations.deleteBig(any())).thenThrow(new org.springframework.dao.DataIntegrityViolationException("sensitive SQL statement"));
        mvc.perform(post("/company-trucks/ajax/delete").servletPath("/company-trucks/ajax/delete").contentType("application/json").content("{\"ids\":[1]}"))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("A selected record has linked data and cannot be deleted. No records were deleted."));
    }
}
