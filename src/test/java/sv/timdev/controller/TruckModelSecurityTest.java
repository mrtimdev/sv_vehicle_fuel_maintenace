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
import sv.timdev.service.TruckModelService;

class TruckModelSecurityTest {
    @Configuration @EnableMethodSecurity static class Config {
        @Bean TruckModelController controller() { return new TruckModelController(mock(TruckModelService.class)); }
    }
    @Test void modelEntriesAndQuickAddAreAdminOnly() {
        try(var context=new AnnotationConfigApplicationContext(Config.class)) {
            var controller=context.getBean(TruckModelController.class);
            for(String role:List.of("ROLE_USER","ROLE_MANAGER","ROLE_ADMIN")) {
                SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("user","",List.of(new SimpleGrantedAuthority(role))));
                assertThrows(AccessDeniedException.class,()->controller.index(new ExtendedModelMap()));
                assertThrows(AccessDeniedException.class,()->controller.quickAdd(new TruckModelController.NewModelRequest("HINO")));
                assertThrows(AccessDeniedException.class,()->controller.save(null,"HINO",null));
            }
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("admin","",List.of(new SimpleGrantedAuthority("TRUCK_MANAGE"))));
            assertEquals("trucks/models",controller.index(new ExtendedModelMap()));
        } finally {SecurityContextHolder.clearContext();}
    }
}
