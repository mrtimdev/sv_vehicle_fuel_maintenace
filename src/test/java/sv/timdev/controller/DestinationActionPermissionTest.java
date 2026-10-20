package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.Arrays;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;
import sv.timdev.service.*;

class DestinationActionPermissionTest {
    @Configuration @EnableMethodSecurity static class Config {
        @Bean DestinationService service() { return mock(DestinationService.class); }
        @Bean TruckService trucks() { return mock(TruckService.class); }
        @Bean PermissionChecker checker() { return mock(PermissionChecker.class); }
        @Bean DestinationController controller() { return new DestinationController(service(), mock(DestinationInvoiceService.class), null, trucks(), null, checker()); }
    }
    AnnotationConfigApplicationContext context;
    DestinationController controller;
    @BeforeEach void setup() { context = new AnnotationConfigApplicationContext(Config.class); controller = context.getBean(DestinationController.class); }
    @AfterEach void close() { SecurityContextHolder.clearContext(); context.close(); }
    void auth(String... permissions) { SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("user", null, Arrays.stream(permissions).map(SimpleGrantedAuthority::new).toList())); }
    @Test void viewPermissionDoesNotAllowMutations() {
        auth("ROLE_USER", "DESTINATION_VIEW");
        assertThrows(AccessDeniedException.class, () -> controller.edit(1L, new ExtendedModelMap()));
        assertThrows(AccessDeniedException.class, () -> controller.updateInvoice(1L,0,0,0,0,0,0,0,0,new RedirectAttributesModelMap()));
        assertThrows(AccessDeniedException.class, () -> controller.delete(1L,new RedirectAttributesModelMap()));
        assertThrows(AccessDeniedException.class, () -> controller.deleteByUser(1L,new RedirectAttributesModelMap()));
        verifyNoInteractions(context.getBean(DestinationService.class));
    }
    @Test void ordinaryUserWithUpdateCanOpenInvoiceAction() {
        auth("ROLE_USER", "DESTINATION_UPDATE");
        assertEquals("redirect:/destinations/u", controller.updateInvoice(1L,0,0,0,0,0,0,0,0,new RedirectAttributesModelMap()));
        verify(context.getBean(DestinationService.class)).findById(1L);
        assertThrows(AccessDeniedException.class, () -> controller.deleteByUser(1L,new RedirectAttributesModelMap()));
    }
    @Test void deletePermissionAllowsEitherListActionWithoutGrantingUpdate() {
        auth("ROLE_USER", "DESTINATION_DELETE");
        controller.delete(1L,new RedirectAttributesModelMap());
        controller.deleteByUser(1L,new RedirectAttributesModelMap());
        verify(context.getBean(DestinationService.class), times(2)).findById(1L);
        assertThrows(AccessDeniedException.class, () -> controller.edit(1L,new ExtendedModelMap()));
    }
    @Test void viewPermissionLoadsDetailsWithoutAllowingEdits() {
        auth("ROLE_USER", "DESTINATION_VIEW");
        var destination = new sv.timdev.entity.Destination();
        when(context.getBean(DestinationService.class).findById(9L)).thenReturn(destination);
        var model = new ExtendedModelMap();
        assertEquals("destinations/details :: record", controller.details(9L, model));
        assertSame(destination, model.get("item"));
        assertThrows(AccessDeniedException.class, () -> controller.edit(9L, model));
    }
    @Test void detailsRequireViewPermissionAndMissingRecordsReturnNotFound() {
        auth("ROLE_USER");
        assertThrows(AccessDeniedException.class, () -> controller.details(9L, new ExtendedModelMap()));
        verifyNoInteractions(context.getBean(DestinationService.class));
        auth("ROLE_USER", "DESTINATION_VIEW");
        var error = assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> controller.details(9L, new ExtendedModelMap()));
        assertEquals(org.springframework.http.HttpStatus.NOT_FOUND, error.getStatusCode());
    }
}
