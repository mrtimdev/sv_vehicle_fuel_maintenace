package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.ui.ExtendedModelMap;
import sv.timdev.repository.*;
import sv.timdev.service.DriverAppBlockingService;
import sv.timdev.enums.DriverAppStatus;

class DriverAppBlockingSecurityTest {
    @Configuration @EnableMethodSecurity static class Config {
        @Bean DriverAppBlockingController controller() {
            return new DriverAppBlockingController(mock(DriverAppBlockingRepository.class),
                    mock(DriverAppStatusHistoryRepository.class),mock(TruckRepository.class),mock(DriverAppBlockingService.class));
        }
    }
    @Test void everyEndpointRequiresDedicatedPermission() {
        try (var context = new AnnotationConfigApplicationContext(Config.class)) {
            var controller = context.getBean(DriverAppBlockingController.class);
            var auth = new UsernamePasswordAuthenticationToken("user", "", List.of(new SimpleGrantedAuthority("TRUCK_MAINTENANCE_MANAGE")));
            SecurityContextHolder.getContext().setAuthentication(auth);
            assertThrows(AccessDeniedException.class, () -> controller.index("",null,0,"25",new ExtendedModelMap()));
            assertThrows(AccessDeniedException.class, () -> controller.form(new ExtendedModelMap()));
            assertThrows(AccessDeniedException.class, () -> controller.newModal(new ExtendedModelMap()));
            assertThrows(AccessDeniedException.class, () -> controller.createAjax(null,1L,"reason",auth));
            assertThrows(AccessDeniedException.class, () -> controller.editModal(1L,new ExtendedModelMap()));
            assertThrows(AccessDeniedException.class, () -> controller.edit(1L,0L,null,"reason",auth));
            assertThrows(AccessDeniedException.class, () -> controller.delete(1L,0L));
            assertThrows(AccessDeniedException.class, () -> controller.trucks("",1));
            assertThrows(AccessDeniedException.class, () -> controller.details(1L,0,new ExtendedModelMap()));
            assertThrows(AccessDeniedException.class, () -> controller.create(null,1L,"reason",auth,null));
            assertThrows(AccessDeniedException.class, () -> controller.status(1L,0L,DriverAppStatus.OPENED,"reason",auth));
            var manager = new UsernamePasswordAuthenticationToken("manager", "", List.of(new SimpleGrantedAuthority("DRIVER_APP_BLOCKING_MANAGE")));
            SecurityContextHolder.getContext().setAuthentication(manager);
            assertEquals("driver-app-blocking/form", controller.form(new ExtendedModelMap()));
            assertEquals(200, controller.status(1L,0L,DriverAppStatus.OPENED,"Approved",manager).getStatusCode().value());
        } finally { SecurityContextHolder.clearContext(); }
    }
}
