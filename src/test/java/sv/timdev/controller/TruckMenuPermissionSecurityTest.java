package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.lang.reflect.InvocationTargetException;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.*;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.RequestMapping;
import sv.timdev.repository.DestinationSettingRepository;
import sv.timdev.service.*;

class TruckMenuPermissionSecurityTest {
    @Configuration @EnableMethodSecurity
    static class Config {
        @Bean TemporaryLinkedTruckDetailsController linkedDetails() {
            return new TemporaryLinkedTruckDetailsController(temporaryService(), mock(TemporaryCompanySmallTruckService.class), mock(FuelLoanService.class));
        }
        @Bean DuplicateDataService duplicateService() { return mock(DuplicateDataService.class); }
        @Bean DuplicateDataController duplicates() { return new DuplicateDataController(duplicateService()); }
        @Bean TruckRevisionController revisions() { return new TruckRevisionController(mock(TruckRevisionService.class)); }
        @Bean TemporaryCompanyTruckService temporaryService() { return mock(TemporaryCompanyTruckService.class); }
        @Bean TemporaryCompanyTruckController big() {
            return new TemporaryCompanyTruckController(temporaryService(), mock(TruckService.class), mock(DestinationSettingRepository.class));
        }
        @Bean TemporaryCompanySmallTruckService smallService() { return mock(TemporaryCompanySmallTruckService.class); }
        @Bean TemporaryCompanySmallTruckController small() {
            return new TemporaryCompanySmallTruckController(smallService(), mock(TruckService.class));
        }
    }
    private AnnotationConfigApplicationContext context;
    @BeforeEach void setup() { context = new AnnotationConfigApplicationContext(Config.class); }
    @AfterEach void cleanup() { SecurityContextHolder.clearContext(); context.close(); }

    @ParameterizedTest @ValueSource(strings = {"ROLE_USER", "ROLE_MANAGER", "ROLE_ADMIN"})
    void blocksEveryModuleEndpointWhenPermissionIsAbsent(String role) {
        authenticate(role, "COMPANY_TRUCK_VIEW");
        for (Class<?> type : List.of(DuplicateDataController.class, TruckRevisionController.class, TemporaryCompanyTruckController.class, TemporaryCompanySmallTruckController.class, TemporaryLinkedTruckDetailsController.class)) {
            Object controller = context.getBean(type);
            for (var method : type.getDeclaredMethods()) {
                if (!AnnotatedElementUtils.hasAnnotation(method, RequestMapping.class)) continue;
                Object[] args = Arrays.stream(method.getParameterTypes()).map(param -> param == int.class ? 0 : null).toArray();
                var exception = assertThrows(InvocationTargetException.class, () -> method.invoke(controller, args), method.getName());
                assertInstanceOf(AccessDeniedException.class, exception.getCause(), method.getName());
            }
        }
    }

    @ParameterizedTest @ValueSource(strings = {"ROLE_USER", "ROLE_MANAGER", "ROLE_ADMIN"})
    void eachPermissionOpensOnlyItsOwnModule(String role) {
        var revisions = context.getBean(TruckRevisionController.class);
        var big = context.getBean(TemporaryCompanyTruckController.class);
        var small = context.getBean(TemporaryCompanySmallTruckController.class);
        authenticate(role, "TRUCK_REVISION_ACCESS");
        assertEquals("truck-revisions/index", revisions.index());
        assertThrows(AccessDeniedException.class, big::importForm); assertThrows(AccessDeniedException.class, small::importForm);
        authenticate(role, "TEMPORARY_COMPANY_TRUCK_ACCESS");
        assertEquals("temporary/company-trucks/import", big.importForm());
        assertThrows(AccessDeniedException.class, revisions::index); assertThrows(AccessDeniedException.class, small::importForm);
        authenticate(role, "TEMPORARY_COMPANY_SMALL_TRUCK_ACCESS");
        assertEquals("temporary/company-small-trucks/import", small.importForm());
        assertThrows(AccessDeniedException.class, revisions::index); assertThrows(AccessDeniedException.class, big::importForm);
    }

    @org.junit.jupiter.api.Test
    void administratorRoleAloneDoesNotBypassPermissions() {
        authenticate("ROLE_ADMIN");
        assertThrows(AccessDeniedException.class,() -> context.getBean(TruckRevisionController.class).index());
        assertThrows(AccessDeniedException.class,() -> context.getBean(TemporaryCompanyTruckController.class).importForm());
        assertThrows(AccessDeniedException.class,() -> context.getBean(TemporaryCompanySmallTruckController.class).importForm());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ROLE_ADMIN", "TEMPORARY_COMPANY_TRUCK_UPDATE", "TEMPORARY_COMPANY_TRUCK_DELETE", "TEMPORARY_COMPANY_TRUCK_ACCESS"})
    void temporaryActionsRequireTheirOwnPermissionInEveryStatus(String permission) {
        var controller = context.getBean(TemporaryCompanyTruckController.class);
        var service = context.getBean(TemporaryCompanyTruckService.class);
        if (permission.equals("ROLE_ADMIN")) authenticate("ROLE_ADMIN");
        else authenticate("ROLE_USER", "TEMPORARY_COMPANY_TRUCK_ACCESS", permission);
        var model = new org.springframework.ui.ExtendedModelMap();
        var redirect = new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap();
        var user = new sv.timdev.dto.CustomUserDetails(new sv.timdev.entity.User());
        boolean canEdit = permission.endsWith("_UPDATE");
        boolean canDelete = permission.endsWith("_DELETE");
        for (var status : sv.timdev.dto.Status.values()) {
            var dto = new sv.timdev.dto.TemporaryCompanyTruckRequestDTO(); dto.setId(7L); dto.setStatus(status);
            var errors = new org.springframework.validation.BeanPropertyBindingResult(dto, "truckDto");
            when(service.getForm(7L)).thenReturn(dto);
            if (canEdit) {
                assertEquals("temporary/company-trucks/form", controller.edit(7L, model));
                assertEquals("redirect:/temporary/company-trucks", controller.save(dto, errors, user, model, redirect));
                verify(service).saveForm(dto, user.getUser());
            } else {
                assertThrows(AccessDeniedException.class, () -> controller.edit(7L, model));
                assertThrows(AccessDeniedException.class, () -> controller.save(dto, errors, user, model, redirect));
                verify(service, never()).saveForm(any(), any());
            }
            if (canDelete) {
                assertEquals("redirect:/temporary/company-trucks", controller.delete(7L, redirect));
                verify(service).delete(7L);
            } else {
                assertThrows(AccessDeniedException.class, () -> controller.delete(7L, redirect));
                verify(service, never()).delete(any());
            }
            clearInvocations(service);
        }
    }

    @org.junit.jupiter.api.Test
    void actionPermissionsDoNotBypassModuleAccessAndCreatingStillNeedsOnlyAccess() {
        var controller = context.getBean(TemporaryCompanyTruckController.class);
        var dto = new sv.timdev.dto.TemporaryCompanyTruckRequestDTO(); dto.setId(7L);
        var model = new org.springframework.ui.ExtendedModelMap();
        var redirect = new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap();
        var errors = new org.springframework.validation.BeanPropertyBindingResult(dto, "truckDto");
        var user = new sv.timdev.dto.CustomUserDetails(new sv.timdev.entity.User());
        authenticate("ROLE_USER", "TEMPORARY_COMPANY_TRUCK_UPDATE", "TEMPORARY_COMPANY_TRUCK_DELETE");
        assertThrows(AccessDeniedException.class, () -> controller.edit(7L, model));
        assertThrows(AccessDeniedException.class, () -> controller.save(dto, errors, user, model, redirect));
        assertThrows(AccessDeniedException.class, () -> controller.delete(7L, redirect));
        dto.setId(null);
        authenticate("ROLE_USER", "TEMPORARY_COMPANY_TRUCK_ACCESS");
        assertEquals("redirect:/temporary/company-trucks", controller.save(dto, errors, user, model, redirect));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ROLE_ADMIN", "TEMPORARY_COMPANY_SMALL_TRUCK_UPDATE", "TEMPORARY_COMPANY_SMALL_TRUCK_DELETE", "TEMPORARY_COMPANY_SMALL_TRUCK_ACCESS"})
    void smallTemporaryActionsRequireTheirOwnPermissionInEveryStatus(String permission) {
        var controller = context.getBean(TemporaryCompanySmallTruckController.class);
        var service = context.getBean(TemporaryCompanySmallTruckService.class);
        if (permission.equals("ROLE_ADMIN")) authenticate("ROLE_ADMIN");
        else authenticate("ROLE_USER", "TEMPORARY_COMPANY_SMALL_TRUCK_ACCESS", permission);
        var model = new org.springframework.ui.ExtendedModelMap();
        var redirect = new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap();
        var user = new sv.timdev.dto.CustomUserDetails(new sv.timdev.entity.User());
        boolean canEdit = permission.endsWith("_UPDATE");
        boolean canDelete = permission.endsWith("_DELETE");
        for (var status : sv.timdev.dto.Status.values()) {
            var dto = new sv.timdev.dto.TemporaryCompanySmallTruckRequestDTO(); dto.setId(7L); dto.setStatus(status);
            var errors = new org.springframework.validation.BeanPropertyBindingResult(dto, "truckDto");
            when(service.getForm(7L)).thenReturn(dto);
            if (canEdit) {
                assertEquals("temporary/company-small-trucks/form", controller.edit(7L, model));
                assertEquals("redirect:/temporary/company-small-trucks", controller.save(dto, errors, user, model, redirect));
                verify(service).saveForm(dto, user.getUser());
            } else {
                assertThrows(AccessDeniedException.class, () -> controller.edit(7L, model));
                assertThrows(AccessDeniedException.class, () -> controller.save(dto, errors, user, model, redirect));
                verify(service, never()).saveForm(any(), any());
            }
            if (canDelete) {
                assertEquals("redirect:/temporary/company-small-trucks", controller.delete(7L, redirect));
                verify(service).delete(7L);
            } else {
                assertThrows(AccessDeniedException.class, () -> controller.delete(7L, redirect));
                verify(service, never()).delete(any());
            }
            clearInvocations(service);
        }
    }

    @org.junit.jupiter.api.Test
    void smallActionPermissionsDoNotBypassModuleAccessAndCreatingStillNeedsOnlyAccess() {
        var controller = context.getBean(TemporaryCompanySmallTruckController.class);
        var dto = new sv.timdev.dto.TemporaryCompanySmallTruckRequestDTO(); dto.setId(7L);
        var model = new org.springframework.ui.ExtendedModelMap();
        var redirect = new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap();
        var errors = new org.springframework.validation.BeanPropertyBindingResult(dto, "truckDto");
        var user = new sv.timdev.dto.CustomUserDetails(new sv.timdev.entity.User());
        authenticate("ROLE_USER", "TEMPORARY_COMPANY_SMALL_TRUCK_UPDATE", "TEMPORARY_COMPANY_SMALL_TRUCK_DELETE");
        assertThrows(AccessDeniedException.class, () -> controller.edit(7L, model));
        assertThrows(AccessDeniedException.class, () -> controller.save(dto, errors, user, model, redirect));
        assertThrows(AccessDeniedException.class, () -> controller.delete(7L, redirect));
        dto.setId(null);
        authenticate("ROLE_USER", "TEMPORARY_COMPANY_SMALL_TRUCK_ACCESS");
        assertEquals("redirect:/temporary/company-small-trucks", controller.save(dto, errors, user, model, redirect));
    }

    @org.junit.jupiter.api.Test
    void duplicateViewPermissionNeverAllowsReviewMutations() throws Exception {
        var controller = context.getBean(DuplicateDataController.class);
        var service = context.getBean(DuplicateDataService.class);
        var model = new org.springframework.ui.ExtendedModelMap();
        var account = new sv.timdev.entity.User(); account.setRole(sv.timdev.enums.RoleType.ADMIN);
        var principal = new sv.timdev.dto.CustomUserDetails(account);
        authenticate("ROLE_USER", "DUPLICATE_DATA_ACCESS");
        assertEquals("duplicate-data/index", controller.index(model, null));
        assertEquals(false, model.get("canManage"));
        verifyNoInteractions(service);
        controller.data(1, sv.timdev.repository.DuplicateDataRepository.Fleet.BIG, 0, 10, null, null, "", "", "PENDING", "ALL", "PENDING");
        verify(service).list(any(), eq(0), eq(10));
        var response = new org.springframework.mock.web.MockHttpServletResponse();
        controller.export(1, sv.timdev.repository.DuplicateDataRepository.Fleet.SMALL, 0, 10, null, null, "route", "plate", "PENDING", "ALL", "PENDING", "all", response);
        assertEquals("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", response.getContentType());
        assertTrue(response.getHeader("Content-Disposition").contains(".xlsx"));
        verify(service).exportExcel(argThat(filter -> "plate".equals(filter.licensePlate()) && "route".equals(filter.query())), eq(0), eq(10), eq("all"), any());

        assertThrows(AccessDeniedException.class, () -> controller.check(1L, 1, principal));
        assertThrows(AccessDeniedException.class, () -> controller.clear(1L, 1, principal));
        assertThrows(AccessDeniedException.class, () -> controller.clearSmall(1L, 4, principal));
        assertThrows(AccessDeniedException.class, () -> controller.checkSmall(1L, 4, principal));
        verify(service, never()).review(any(), anyInt(), anyBoolean(), any());
        var review=new sv.timdev.entity.Permission();review.setName("DUPLICATE_DATA_REVIEW");account.setPermissions(java.util.Set.of(review));
        authenticate("ROLE_USER","DUPLICATE_DATA_ACCESS","DUPLICATE_DATA_REVIEW");
        assertEquals("duplicate-data/index", controller.index(model, principal));
        assertEquals(true, model.get("canManage"));
        controller.check(1L, 1, principal); controller.clear(1L, 2, principal);
        verify(service).review(1L, 1, false, account);
        verify(service).review(1L, 2, true, account);
        controller.clearSmall(1L, 4, principal);
        verify(service).review(1L, 4, true, account, sv.timdev.repository.DuplicateDataRepository.Fleet.SMALL);
    }

    private void authenticate(String... authorities) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("tester", null,
                Arrays.stream(authorities).map(SimpleGrantedAuthority::new).toList()));
    }
}
