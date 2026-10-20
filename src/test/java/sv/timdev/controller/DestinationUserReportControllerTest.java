package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import sv.timdev.service.DestinationUserReportService;

class DestinationUserReportControllerTest {
    @Configuration @EnableMethodSecurity static class Config {
        @Bean DestinationUserReportService service(){return mock(DestinationUserReportService.class);}
        @Bean DestinationUserReportController controller(){return new DestinationUserReportController(service());}
    }
    private AnnotationConfigApplicationContext context;
    @BeforeEach void setup(){context=new AnnotationConfigApplicationContext(Config.class);}
    @AfterEach void close(){SecurityContextHolder.clearContext();context.close();}
    private void auth(String... authorities){SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("destination",null,Arrays.stream(authorities).map(SimpleGrantedAuthority::new).toList()));}
    @Test void authorizedUserGetsAnEmptyShellThenExplicitDataAndExportRequests() throws Exception {
        auth("ROLE_USER","DESTINATION_VIEW");var controller=context.getBean(DestinationUserReportController.class);var service=context.getBean(DestinationUserReportService.class);
        assertEquals("destinations/user-report",controller.index());verifyNoInteractions(service);
        controller.data("KHB",1,20,"date","desc",null,null);verify(service).data(argThat(f->f.query().equals("KHB")),eq(1),eq(20));
        var response=new org.springframework.mock.web.MockHttpServletResponse();controller.export("KHB",0,20,"date","desc","all",null,null,response);
        verify(service).export(argThat(f->f.query().equals("KHB")),eq(0),eq(20),eq("all"),any());assertTrue(response.getContentType().contains("spreadsheetml"));
    }
    @ParameterizedTest @ValueSource(strings={"ROLE_USER","ROLE_MANAGER","ROLE_ADMIN"})
    void authorityIsRequiredForShellDataAndExport(String role){auth(role);var controller=context.getBean(DestinationUserReportController.class);
        assertThrows(AccessDeniedException.class,controller::index);
        assertThrows(AccessDeniedException.class,()->controller.data("",0,50,"date","desc",null,null));
        assertThrows(AccessDeniedException.class,()->controller.export("",0,50,"date","desc","page",null,null,new org.springframework.mock.web.MockHttpServletResponse()));
        verifyNoInteractions(context.getBean(DestinationUserReportService.class));
    }
}
