package sv.timdev.controller;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import sv.timdev.service.*;
class TruckIndexShellTest {
    @Test void bothShellsAvoidDataQueriesAndFragmentsLoadOnlyOnDataRequests() throws Exception {
        var big=mock(CompanyTruckService.class);var small=mock(CompanySmallTruckService.class);var loans=mock(FuelLoanService.class);var maintenance=mock(TruckMaintenanceStatusService.class);
        var bigController=new CompanyTruckController(null,big,null,null,null,null,small,maintenance,loans,null);
        var smallController=new CompanySmallTruckController(null,loans,small,null,null,null,null,maintenance,null);
        var fuelLoanController=new FuelLoanController(loans);
        var mvc=MockMvcBuilders.standaloneSetup(bigController,smallController,fuelLoanController).build();
        for(String base:List.of("/company-trucks","/company-small-trucks","/fuel-loans"))mvc.perform(get(base).servletPath(base)).andExpect(status().isOk()).andExpect(view().name(base.substring(1)+"/index")).andExpect(model().attribute("ajaxShell",true));
        for (String base : List.of("/company-trucks", "/company-small-trucks")) {
            mvc.perform(get(base + "/data").servletPath(base + "/data").param("syncStatus", "FAILED"))
                    .andExpect(status().isForbidden());
            mvc.perform(get(base).servletPath(base).with(request -> { request.addUserRole("ADMIN"); return request; })
                    .param("syncStatus", "NOT_SYNCED").param("status", "DEDUCTED"))
                    .andExpect(status().isOk()).andExpect(model().attribute("status", sv.timdev.dto.Status.PENDING))
                    .andExpect(model().attribute("syncStatus", FuelDistanceSync.State.NOT_SYNCED));
        }
        verifyNoInteractions(big,small,maintenance);
        verify(loans, never()).list(any(), any(), any(), any(), any());
        when(big.findReportWithLicensePlate(any(),any(),any(),any(),any(),any())).thenReturn(Page.empty());
        when(small.findByFilterQueriesPageAndStatus(any(),any(),any(),any(),any())).thenReturn(Page.empty());
        when(loans.list(any(),any(),any(),any(),any())).thenReturn(Page.empty());
        for(String base:List.of("/company-trucks","/company-small-trucks","/fuel-loans"))mvc.perform(get(base+"/data").servletPath(base+"/data")).andExpect(status().isOk()).andExpect(view().name(base.substring(1)+"/index :: results")).andExpect(model().attribute("ajaxShell",false));
        verify(big).findReportWithLicensePlate(any(),any(),any(),any(),any(),any());
        verify(small).findByFilterQueriesPageAndStatus(any(),any(),any(),any(),any());
        verify(loans).list(any(),any(),any(),any(),any());
    }
}
