package sv.timdev.controller;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.util.List;
import org.junit.jupiter.api.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import sv.timdev.dto.*;
import sv.timdev.entity.*;
import sv.timdev.service.FuelShiftService;

class FuelShiftControllerTest {
    private FuelShiftService service;
    private MockMvc mvc;
    private User user;
    @BeforeEach void setup() {
        service=mock(FuelShiftService.class);user=new User();user.setId(1L);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new CustomUserDetails(user),"",List.of()));
        mvc=MockMvcBuilders.standaloneSetup(new FuelShiftController(service, new sv.timdev.config.WebConfig().messageSource()))
            .setLocaleResolver(new sv.timdev.config.WebConfig().localeResolver())
            .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();
    }
    @AfterEach void clean() { SecurityContextHolder.clearContext(); }
    @Test void openControlRequiresAnAssignedCabinetAndNoExistingOrConflictingShift() throws Exception {
        when(service.openingMeters(user)).thenReturn(List.of(new FuelShiftMeterStart(2,1,null,null),new FuelShiftMeterStart(2,2,null,null)));
        // Even a stale meter form cannot authorize an account with no cabinet assignment.
        mvc.perform(get("/fuel-shifts")).andExpect(model().attribute("canOpen",false));
        when(service.assignedCabinets(user)).thenReturn(List.of(2));
        mvc.perform(get("/fuel-shifts")).andExpect(model().attribute("canOpen",true)).andExpect(model().attribute("assignedCabinets",List.of(2)));
        var active=new FuelShift();active.setId(12L);var meter=new FuelShiftMeter();meter.setCabinetNo(2);active.getMeters().add(meter);
        when(service.activeShifts()).thenReturn(List.of(active));
        mvc.perform(get("/fuel-shifts")).andExpect(model().attribute("canOpen",false));
        when(service.activeForUser(user)).thenReturn(java.util.Optional.of(active));
        mvc.perform(get("/fuel-shifts")).andExpect(model().attribute("canOpen",false));
    }
    @Test void unconfiguredAccountsCannotSeeOldActiveShiftOrBrowseHistory() throws Exception {
        var legacy=new FuelShift();legacy.setId(77L);
        when(service.activeForUser(user)).thenReturn(java.util.Optional.of(legacy));
        when(service.cabinetSetupRequired(user)).thenReturn(true);
        mvc.perform(get("/fuel-shifts")).andExpect(model().attribute("canOpen",false))
            .andExpect(model().attribute("cabinetSetupRequired",true)).andExpect(model().attributeDoesNotExist("activeShift"));
        verify(service,never()).activeForUser(user);verify(service,never()).activeShifts();
        mvc.perform(get("/fuel-shifts/history")).andExpect(redirectedUrl("/fuel-shifts?setupRequired=true"));
        verify(service,never()).history(any(),anyInt());
        when(service.canViewHistory(user)).thenReturn(true);
        mvc.perform(get("/fuel-shifts/history")).andExpect(view().name("fuel-shifts/history"));
        verify(service).history(user,0);
    }
    @Test void openReturnsToRequestedFuelPageAndRejectsExternalRedirect() throws Exception {
        mvc.perform(post("/fuel-shifts/open").param("readings[0]","1").param("readings[1]","2").param("readings[2]","3").param("readings[3]","4").param("returnTo","/company-small-trucks/user-record"))
            .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/company-small-trucks/user-record"));
        verify(service).open(argThat(form -> form.getReadings().size()==4),same(user));
        mvc.perform(post("/fuel-shifts/open").param("returnTo","https://example.com"))
            .andExpect(redirectedUrl("/company-trucks/user-record"));
    }
    @Test void invalidNumericInputReturnsFriendlyErrorWithoutCallingService() throws Exception {
        mvc.perform(post("/fuel-shifts/1/close").param("readings[0]","invalid"))
            .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/fuel-shifts/1"))
            .andExpect(flash().attributeExists("error"));
        verify(service,never()).close(any(),any(),any());
    }
    @Test void openServiceValidationErrorPreservesForm() throws Exception {
        when(service.open(any(),same(user))).thenThrow(new IllegalArgumentException("A fuel shift is already open."));
        mvc.perform(post("/fuel-shifts/open").param("readings[0]","1"))
            .andExpect(redirectedUrl("/fuel-shifts?returnTo=/company-trucks/user-record"))
            .andExpect(flash().attribute("error","A fuel shift is already open."));
    }
    @Test void khmerSuccessAndNumericValidationMessagesFollowTheSessionLocale() throws Exception {
        var session=new org.springframework.mock.web.MockHttpSession();
        session.setAttribute(org.springframework.web.servlet.i18n.SessionLocaleResolver.LOCALE_SESSION_ATTRIBUTE_NAME,java.util.Locale.forLanguageTag("km"));
        mvc.perform(post("/fuel-shifts/open").session(session).param("readings[0]","1"))
            .andExpect(flash().attribute("success","បានបើកវេនចាក់ប្រេង។"));
        mvc.perform(post("/fuel-shifts/1/close").session(session).param("readings[0]","invalid"))
            .andExpect(flash().attribute("error","សូមបញ្ចូលលេខកុងទ័រដែលត្រឹមត្រូវសម្រាប់កុងទ័រទាំងអស់ដែលបានកំណត់។"));
    }

    @Test void multipartBindsSparsePhotosToTheirMeterAndClearsFilesOnRetry() throws Exception {
        var file=new org.springframework.mock.web.MockMultipartFile("photos[1]","meter.png","image/png",new byte[]{1,2,3});
        mvc.perform(multipart("/fuel-shifts/open").file(file).param("cabinetNos[0]","2").param("readings[0]","10").param("readings[1]","20"))
            .andExpect(redirectedUrl("/company-trucks/user-record"));
        verify(service).open(argThat(f -> f.getPhotos().size()==2 && f.getPhotos().get(0)==null && f.getPhotos().get(1).getOriginalFilename().equals("meter.png") && f.getCabinetNos().equals(List.of(2))),same(user));
        when(service.open(any(),same(user))).thenThrow(new IllegalArgumentException("Busy"));
        var result=mvc.perform(multipart("/fuel-shifts/open").file(file).param("readings[0]","10")).andReturn();
        org.junit.jupiter.api.Assertions.assertTrue(((FuelShiftRequest)result.getFlashMap().get("shiftForm")).getPhotos().isEmpty());
    }
    @Test void privatePhotoRequiresAuthorizedShiftAndMatchingMeter() throws Exception {
        var shift=new FuelShift();var meter=new FuelShiftMeter();meter.setId(10L);meter.setOpeningPhotoKey("key");meter.setOpeningPhotoName("meter.png");shift.getMeters().add(meter);
        when(service.details(1L,user)).thenReturn(shift);when(service.photo("key")).thenReturn(new byte[]{1,2,3});
        mvc.perform(get("/fuel-shifts/1/meters/10/photo/opening")).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store")).andExpect(content().contentType("image/png"));
        mvc.perform(get("/fuel-shifts/1/meters/11/photo/opening")).andExpect(status().isNotFound());
        mvc.perform(get("/fuel-shifts/1/meters/10/photo/closing")).andExpect(status().isNotFound());
        when(service.photo("key")).thenThrow(new java.nio.file.NoSuchFileException("key"));
        mvc.perform(get("/fuel-shifts/1/meters/10/photo/opening")).andExpect(status().isNotFound());
    }

    @Test void openingFormBindsMetersForMoreThanTwoCabinets() throws Exception {
        var post=post("/fuel-shifts/open");for(int i=0;i<6;i++)post.param("readings["+i+"]",String.valueOf(100+i));
        post.param("cabinetNos[0]","1").param("cabinetNos[1]","3").param("cabinetNos[2]","5");
        mvc.perform(post).andExpect(redirectedUrl("/company-trucks/user-record"));
        verify(service).open(argThat(form -> form.getReadings().size()==6 && form.getCabinetNos().equals(List.of(1,3,5))),same(user));
    }

}
