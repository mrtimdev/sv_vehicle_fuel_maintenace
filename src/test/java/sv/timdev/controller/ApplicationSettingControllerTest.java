package sv.timdev.controller;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.util.List;
import org.junit.jupiter.api.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import sv.timdev.dto.CustomUserDetails;
import sv.timdev.entity.User;
import sv.timdev.service.ApplicationSettingService;

class ApplicationSettingControllerTest {
    @AfterEach void cleanup() { SecurityContextHolder.clearContext(); }
    @Test void cabinetSetupCheckboxCanBeEnabledAndDisabledIndependently() throws Exception {
        var service=mock(ApplicationSettingService.class);var user=new User();
        var principal=new CustomUserDetails(user);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal,"",List.of()));
        var mvc=MockMvcBuilders.standaloneSetup(new ApplicationSettingController(service,new sv.timdev.config.WebConfig().messageSource()))
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();
        mvc.perform(post("/settings/fuel-cabinet-setup").param("requireFuelCabinetSetup","true"))
                .andExpect(redirectedUrl("/settings")).andExpect(flash().attributeExists("success"));
        verify(service).updateFuelCabinetSetupRequirement(true,user);
        mvc.perform(post("/settings/fuel-cabinet-setup")).andExpect(redirectedUrl("/settings"));
        verify(service).updateFuelCabinetSetupRequirement(false,user);
        verify(service,never()).updateFuelShiftRequirement(anyBoolean(),any());
    }
}
