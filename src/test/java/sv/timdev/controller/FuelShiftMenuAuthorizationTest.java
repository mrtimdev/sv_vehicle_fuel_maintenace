package sv.timdev.controller;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.ui.ExtendedModelMap;
import sv.timdev.dto.CustomUserDetails;
import sv.timdev.entity.User;
import sv.timdev.service.FuelShiftService;

class FuelShiftMenuAuthorizationTest {
    @Configuration @EnableMethodSecurity static class Config {
        @Bean AdminFuelShiftDetailsController details() { return new AdminFuelShiftDetailsController(mock(sv.timdev.service.FuelShiftDetailReportService.class)); }
        @Bean AdminFuelShiftController admin() { return new AdminFuelShiftController(mock(sv.timdev.service.FuelShiftSetupService.class),mock(FuelShiftService.class),mock(sv.timdev.service.FuelShiftExportService.class),new sv.timdev.config.WebConfig().messageSource(),mock(sv.timdev.service.FuelCabinetService.class)); }
        @Bean AdminFuelCabinetController cabinets() { return new AdminFuelCabinetController(mock(sv.timdev.service.FuelCabinetService.class),new sv.timdev.config.WebConfig().messageSource()); }
        @Bean ApplicationSettingController settings() { return new ApplicationSettingController(mock(sv.timdev.service.ApplicationSettingService.class),new sv.timdev.config.WebConfig().messageSource()); }
        @Bean FuelShiftController shifts() { var service=mock(FuelShiftService.class);when(service.canViewHistory(any())).thenReturn(true);return new FuelShiftController(service,new sv.timdev.config.WebConfig().messageSource()); }
    }
    AnnotationConfigApplicationContext context;
    @BeforeEach void setup(){context=new AnnotationConfigApplicationContext(Config.class);}
    @AfterEach void cleanup(){SecurityContextHolder.clearContext();context.close();}
    void authenticate(String... grants) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("tester",null,Arrays.stream(grants).map(SimpleGrantedAuthority::new).toList()));
    }
    @Test void fuelShiftReportsRequireExistingCompanyTruckPermissionOrSupervisorRole() {
        var controller=context.getBean(FuelShiftController.class);var principal=new CustomUserDetails(new User());
        authenticate("ROLE_USER","SUB_TRUCK_Fill");
        assertThrows(AccessDeniedException.class,()->controller.history(principal,0,new ExtendedModelMap()));
        authenticate("ROLE_USER","COMPANY_TRUCK_VIEW");
        assertEquals("fuel-shifts/history",controller.history(principal,0,new ExtendedModelMap()));
        authenticate("ROLE_USER","FUEL_SHIFT_MANAGE");assertEquals("fuel-shifts/history",controller.history(principal,0,new ExtendedModelMap()));
        authenticate("ROLE_MANAGER");assertThrows(AccessDeniedException.class,()->controller.history(principal,0,new ExtendedModelMap()));
    }
    @Test void cabinetSetupAndImageExportsAreAdminOnly() {
        var controller=context.getBean(AdminFuelShiftController.class);
        for(String role:List.of("ROLE_USER","ROLE_MANAGER","ROLE_ADMIN")) {
            authenticate(role,"COMPANY_TRUCK_VIEW");
            assertThrows(AccessDeniedException.class,()->context.getBean(ApplicationSettingController.class).updateFuelCabinetSetup(true,new CustomUserDetails(new User()),new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap()));
            assertThrows(AccessDeniedException.class,()->context.getBean(AdminFuelShiftDetailsController.class).details(1L,new CustomUserDetails(new User()),new ExtendedModelMap()));
            assertThrows(AccessDeniedException.class,()->controller.verify(1L,new CustomUserDetails(new User()),new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap()));
            assertThrows(AccessDeniedException.class,()->controller.delete(1L,new CustomUserDetails(new User()),new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap()));
            assertThrows(AccessDeniedException.class,()->context.getBean(AdminFuelCabinetController.class).index(null,new ExtendedModelMap()));
            assertThrows(AccessDeniedException.class,()->controller.setup(null,null,new ExtendedModelMap()));
            assertThrows(AccessDeniedException.class,()->controller.reports(null,null,null,null,0,true,new ExtendedModelMap(),new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap()));
        }
        authenticate("ROLE_USER","FUEL_SHIFT_MANAGE");assertEquals("fuel-shifts/setup",controller.setup(null,null,new ExtendedModelMap()));
    }

}
