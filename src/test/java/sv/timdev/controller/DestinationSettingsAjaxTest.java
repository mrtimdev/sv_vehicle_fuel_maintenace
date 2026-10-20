package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.data.domain.*;
import org.springframework.mock.web.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.ui.ExtendedModelMap;
import sv.timdev.dto.CustomUserDetails;
import sv.timdev.entity.*;
import sv.timdev.service.*;

class DestinationSettingsAjaxTest {
    @Configuration @EnableMethodSecurity static class Config {
        @Bean DestinationSettingService service() { return mock(DestinationSettingService.class); }
        @Bean DestinationSettingController controller() { return new DestinationSettingController(service(), mock(PermissionChecker.class)); }
    }
    AnnotationConfigApplicationContext context;
    DestinationSettingController controller;
    DestinationSettingService service;
    @BeforeEach void setup() { context = new AnnotationConfigApplicationContext(Config.class); controller = context.getBean(DestinationSettingController.class); service = context.getBean(DestinationSettingService.class); }
    @AfterEach void close() { SecurityContextHolder.clearContext(); context.close(); }
    void auth(String... permissions) { SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("user",null,Arrays.stream(permissions).map(SimpleGrantedAuthority::new).toList())); }
    @Test void shellDoesNotLoadRecordsAndAjaxLoadsBoundedFilteredPage() throws Exception {
        auth("DESTINATION_SETTINGS");
        var request = new MockHttpServletRequest();
        assertEquals("destination-settings/index", controller.index("",0,"200",false,"code","desc",null,new MockHttpServletResponse(),request,new ExtendedModelMap()));
        verifyNoInteractions(service);
        request.addHeader("X-Requested-With","XMLHttpRequest");
        when(service.getAllWithPageable(eq("KHB"), any(), any())).thenReturn(new PageImpl<>(List.of(),PageRequest.of(0,1000),0));
        var model = new ExtendedModelMap();
        assertEquals("destination-settings/index :: results",controller.index("KHB",-1,"999999",false,"invalid","asc",null,new MockHttpServletResponse(),request,model));
        verify(service).getAllWithPageable(eq("KHB"),argThat(page -> page.getPageSize()==1000 && page.getPageNumber()==0),eq(Sort.by(Sort.Direction.ASC,"id")));
        assertEquals("1000",model.get("pageSize"));
    }
    @Test void allOptionKeepsFilteringAndReturnsOneAjaxPage() throws Exception {
        auth("DESTINATION_SETTINGS");
        var request = new MockHttpServletRequest(); request.addHeader("X-Requested-With","XMLHttpRequest");
        var setting = new DestinationSetting(); setting.setCode("D-1");
        when(service.getAllFiltered(eq("Depot"), any())).thenReturn(List.of(setting));
        var model = new ExtendedModelMap();
        controller.index("Depot",5,"all",false,"code","desc",null,new MockHttpServletResponse(),request,model);
        assertEquals("all",model.get("pageSize")); assertEquals(0,model.get("currentPage"));
        assertEquals(1,model.get("totalPages")); assertEquals(List.of(setting),model.get("data"));
        verify(service,never()).getAllWithPageable(any(),any(),any());
    }
    @Test void mutationsRequireTheirSpecificPermission() {
        auth("DESTINATION_SETTINGS");
        assertThrows(AccessDeniedException.class, () -> controller.editor(null,new ExtendedModelMap()));
        assertThrows(AccessDeniedException.class, () -> controller.editor(1L,new ExtendedModelMap()));
        assertThrows(AccessDeniedException.class, () -> controller.saveEditor(null,"",true,"Route",20,new CustomUserDetails(new User())));
        assertThrows(AccessDeniedException.class, () -> controller.deleteEditor(1L));
        assertThrows(AccessDeniedException.class, () -> controller.importEditor());
        verifyNoInteractions(service);
    }
    @Test void createAndUpdatePermissionsStaySeparateAndSaveReturnsJson() {
        auth("DESTINATION_SETTINGS_CREATE");
        assertEquals("destination-settings/editor :: editor",controller.editor(null,new ExtendedModelMap()));
        assertThrows(AccessDeniedException.class, () -> controller.editor(1L,new ExtendedModelMap()));
        var user = new User(); var setting = new DestinationSetting(); setting.setCode("D-5514");
        when(service.saveFromEditor(null,"",true,"Route",20,user)).thenReturn(setting);
        var response = controller.saveEditor(null,"",true,"Route",20,new CustomUserDetails(user));
        assertEquals(200,response.getStatusCode().value());
        assertTrue(response.getBody().toString().contains("D-5514"));
        auth("DESTINATION_SETTINGS_UPDATE");
        assertThrows(AccessDeniedException.class, () -> controller.editor(null,new ExtendedModelMap()));
        when(service.findById(1L)).thenReturn(setting);
        assertEquals("destination-settings/editor :: editor",controller.editor(1L,new ExtendedModelMap()));
    }
    @Test void conflictsRemainActionableAndReferencedSettingsCannotBeDeleted() {
        auth("DESTINATION_SETTINGS_CREATE");
        when(service.saveFromEditor(any(),any(),anyBoolean(),any(),anyDouble(),any())).thenThrow(new org.springframework.dao.DataIntegrityViolationException("duplicate"));
        assertEquals(409,controller.saveEditor(null,"D-1",false,"Route",20,new CustomUserDetails(new User())).getStatusCode().value());
        auth("DESTINATION_SETTINGS_DELETE");
        var setting = new DestinationSetting(); setting.getDestinations().add(new Destination());
        when(service.findById(1L)).thenReturn(setting);
        assertEquals(409,controller.deleteEditor(1L).getStatusCode().value());
        verify(service,never()).deleteById(any());
    }
    @Test void detailsRequireTheDedicatedPermissionEvenForAdmin() {
        for (String permission : List.of("DESTINATION_SETTINGS", "DESTINATION_SETTINGS_UPDATE", "ROLE_ADMIN")) {
            auth(permission);
            assertThrows(AccessDeniedException.class, () -> controller.details(1L,new ExtendedModelMap()));
        }
        verifyNoInteractions(service);
        auth("DESTINATION_SETTINGS_VIEW_DETAILS");
        var setting = new DestinationSetting(); setting.setCode("D-5514");
        when(service.findById(1L)).thenReturn(setting);
        var model = new ExtendedModelMap();
        assertEquals("destination-settings/details :: details",controller.details(1L,model));
        assertSame(setting,model.get("item"));
        var error = assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> controller.details(2L,new ExtendedModelMap()));
        assertEquals(404,error.getStatusCode().value());
        assertThrows(AccessDeniedException.class, () -> controller.editor(1L,new ExtendedModelMap()));
    }
}
