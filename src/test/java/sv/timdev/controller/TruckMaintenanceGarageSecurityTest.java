package sv.timdev.controller;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.access.AccessDeniedException;
import sv.timdev.service.CompanyTruckGarageArrivalService;
import sv.timdev.service.TruckMaintenanceGarageNotificationService;

class TruckMaintenanceGarageSecurityTest {
    @Configuration @EnableMethodSecurity static class Config {
        @Bean CompanyTruckGarageArrivalService notifications(){var service=mock(CompanyTruckGarageArrivalService.class);var notice=new TruckMaintenanceGarageNotificationService.Notice(java.time.LocalDateTime.of(2026,10,8,13,29),false);when(service.notifyBigArrival(anyLong())).thenReturn(notice);when(service.notifySmallArrival(anyLong())).thenReturn(notice);return service;}
        @Bean TruckMaintenanceGarageController controller(){var messages=new org.springframework.context.support.StaticMessageSource();messages.addMessage("maintenance.gate.sent",Locale.ENGLISH,"Sent");messages.addMessage("maintenance.gate.arrived",Locale.ENGLISH,"arrived at Garage {0}");return new TruckMaintenanceGarageController(notifications(),messages);}
    }
    @Test void reminderResponseForPermittedOperator() {
        try (var context = new AnnotationConfigApplicationContext(Config.class)) {
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    "sambath", "", List.of(new SimpleGrantedAuthority("COMPANY_TRUCK_VIEW"))));
            var service = context.getBean(CompanyTruckGarageArrivalService.class);
            var lines = List.of("11:11:11 PM · អ្នកជូនដំណឹង៖ sambath");
            var notice = new TruckMaintenanceGarageNotificationService.Notice(
                    java.time.LocalDateTime.now(), false, lines, 299, false);
            when(service.notifyBigArrival(1L)).thenReturn(notice);
            when(service.notifySmallArrival(1L)).thenReturn(notice);
            var controller = context.getBean(TruckMaintenanceGarageController.class);
            for (var result : List.of(controller.notifyBigArrival(1L,Locale.ENGLISH),
                    controller.notifySmallArrival(1L,Locale.ENGLISH))) {
                assertEquals(lines, result.get("history"));
                assertEquals(299L, result.get("waitSeconds"));
                assertEquals(false, result.get("coolingDown"));
            }
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
    @Test void onlyCompanyTruckOperatorsOrAdminCanNotify(){
        try(var context=new AnnotationConfigApplicationContext(Config.class)){
            var controller=context.getBean(TruckMaintenanceGarageController.class);
            for(String grant:List.of("ROLE_ADMIN","ROLE_MANAGER","COMPANY_TRUCK_VIEW")){SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("operator","",List.of(new SimpleGrantedAuthority(grant))));assertEquals("Sent",controller.notifyBigArrival(1L,Locale.ENGLISH).get("message"));assertEquals("Sent",controller.notifySmallArrival(1L,Locale.ENGLISH).get("message"));}
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("user","",List.of(new SimpleGrantedAuthority("ROLE_USER"),new SimpleGrantedAuthority("TRUCK_MAINTENANCE_OPENED_ACCESS"))));assertThrows(AccessDeniedException.class,()->controller.notifyBigArrival(1L,Locale.ENGLISH));assertThrows(AccessDeniedException.class,()->controller.notifySmallArrival(1L,Locale.ENGLISH));
        }finally{SecurityContextHolder.clearContext();}
    }
}
