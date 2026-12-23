package sv.timdev.controller;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import org.junit.jupiter.api.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import sv.timdev.service.ApplicationSettingService;
import sv.timdev.entity.User;
import sv.timdev.dto.CustomUserDetails;

class ApplicationSettingsSaveTest {
    final ApplicationSettingService service=mock(ApplicationSettingService.class);
    final User admin=new User();
    MockMvc mvc;
    @BeforeEach void setup(){admin.setUsername("admin");admin.setRole(sv.timdev.enums.RoleType.ADMIN);var principal=new CustomUserDetails(admin);SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal,"",principal.getAuthorities()));mvc=MockMvcBuilders.standaloneSetup(new ApplicationSettingController(service,new sv.timdev.config.WebConfig().messageSource())).setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();}
    @AfterEach void cleanup(){SecurityContextHolder.clearContext();}
    @Test void oneSubmitSavesAllCheckboxValues() throws Exception {
        mvc.perform(post("/settings").param("arrivalReminderMinutes","7").param("fuelDistanceSync","true").param("fuelTripSync","true").param("arrivalAutoReply","true").param("allowTruckMaintenanceStatus","true").param("requireFuelShift","true").param("duplicateFields","TRUCK","CURRENT_KM"))
            .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/settings")).andExpect(flash().attributeExists("success"));
        verify(service).updateSettings(false,true,false,true,java.util.EnumSet.of(sv.timdev.enums.TruckMaintenanceDuplicateField.TRUCK,sv.timdev.enums.TruckMaintenanceDuplicateField.CURRENT_KM),true,true,true,7,admin);
    }
    @Test void rejectZeroIntervalBeforeSavingAnything() throws Exception {
        mvc.perform(post("/settings").param("arrivalReminderMinutes","0"))
            .andExpect(redirectedUrl("/settings")).andExpect(flash().attributeExists("error"));
        org.mockito.Mockito.verifyNoInteractions(service);
    }
    @Test void omittedCheckboxesPersistOffAndFailedWritesNeverReportSuccess() throws Exception {
        mvc.perform(post("/settings")).andExpect(redirectedUrl("/settings"));verify(service).updateSettings(false,false,false,false,java.util.Set.of(),false,false,false,null,admin);
        doThrow(new IllegalStateException("No row updated")).when(service).updateSettings(false,false,false,false,java.util.Set.of(),false,false,false,null,admin);
        mvc.perform(post("/settings")).andExpect(flash().attributeExists("error")).andExpect(flash().attributeCount(1));
    }
}
