package sv.timdev.controller;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import sv.timdev.service.*;
import sv.timdev.repository.*;
import sv.timdev.enums.TruckMaintenanceStatus;

class TruckMaintenanceAjaxTest {
    private final TruckMaintenanceService service=mock(TruckMaintenanceService.class);
    private MockMvc mvc;
    private final UsernamePasswordAuthenticationToken user=new UsernamePasswordAuthenticationToken("user38","",List.of(new SimpleGrantedAuthority("ROLE_USER"),new SimpleGrantedAuthority("TRUCK_MAINTENANCE_CHANGE_STATUS")));
    @BeforeEach void setup(){mvc=MockMvcBuilders.standaloneSetup(new TruckMaintenanceController(mock(TruckMaintenanceRepository.class),service,mock(TruckRepository.class),new TruckMaintenanceExcelService())).build();}
    @Test void ajaxSubmitsDateAndReasonAndReturnsJsonWithoutRedirect() throws Exception {
        mvc.perform(post("/truck-maintenance/1/status/ajax").principal(user).param("status","OPENED").param("date","2026-10-07").param("reason","Due for service"))
            .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith("application/json")).andExpect(jsonPath("$.recordId").value(1)).andExpect(jsonPath("$.status").value("OPENED"));
        verify(service).changeStatus(1L,TruckMaintenanceStatus.OPENED,"Due for service",LocalDate.of(2026,10,7),"user38",false);
    }
    @Test void invalidOpeningReturnsMessageAndRollbackConflictReturns409() throws Exception {
        doThrow(new IllegalArgumentException("Opening requires a reason and date.")).when(service).changeStatus(eq(1L),eq(TruckMaintenanceStatus.OPENED),anyString(),any(),eq("user38"),eq(false));
        mvc.perform(post("/truck-maintenance/1/status/ajax").principal(user).param("status","OPENED"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Opening requires a reason and date."));
        doThrow(new IllegalStateException("Rollback is not allowed.")).when(service).changeStatus(eq(1L),eq(TruckMaintenanceStatus.CLOSED),anyString(),any(),eq("user38"),eq(false));
        mvc.perform(post("/truck-maintenance/1/status/ajax").principal(user).param("status","CLOSED"))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("Rollback is not allowed."));
    }
    @Test void ajaxImportRejectsBadWorkbookWithoutRedirectOrPartialSuccess() throws Exception {
        doThrow(new IllegalArgumentException("Import rejected. No records imported. Row 3: Duplicate of row 2.")).when(service).importWorkbookWithResult(any(),eq("user38"));
        var file=new org.springframework.mock.web.MockMultipartFile("file","report.xlsx","application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",new byte[]{1});
        mvc.perform(multipart("/truck-maintenance/import/ajax").file(file).principal(user)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Import rejected. No records imported. Row 3: Duplicate of row 2."));
    }
    @Test void missingRecordReturns404AndInvalidEnumCannotReachService() throws Exception {
        doThrow(new NoSuchElementException()).when(service).changeStatus(eq(999L),any(),anyString(),any(),anyString(),anyBoolean());
        mvc.perform(post("/truck-maintenance/999/status/ajax").principal(user).param("status","OPENED"))
            .andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value("Maintenance record not found."));
        clearInvocations(service);
        mvc.perform(post("/truck-maintenance/1/status/ajax").principal(user).param("status","INVALID")).andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
}
