package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;
import sv.timdev.entity.Permission;
import sv.timdev.repository.PermissionRepository;

class PermissionAdministrationControllerTest {
    private final PermissionRepository repository=mock(PermissionRepository.class);
    private final PermissionAdministrationController controller=new PermissionAdministrationController(repository,mock(sv.timdev.service.PermissionDeletionService.class));
    private PermissionAdministrationController.PermissionForm form(String code,String label) {
        var form=new PermissionAdministrationController.PermissionForm();form.setName(code);form.setDisplayName(label);return form;
    }
    @Test void duplicateCodeReturnsFormWithoutSaving() {
        var form=form("USER_VIEW","View users");when(repository.findFirstByName("USER_VIEW")).thenReturn(Optional.of(new Permission()));
        var errors=new BeanPropertyBindingResult(form,"permissionForm");
        assertEquals("admin/permissions/form",controller.saveNew(form,errors,new ExtendedModelMap(),new RedirectAttributesModelMap()));
        assertTrue(errors.hasFieldErrors("name"));verify(repository,never()).save(any());
    }
    @Test void createsTrimmedLabel() {
        var form=form("NEW_VIEW"," New label ");when(repository.findFirstByName("NEW_VIEW")).thenReturn(Optional.empty());
        assertEquals("redirect:/admin/permissions",controller.saveNew(form,new BeanPropertyBindingResult(form,"permissionForm"),new ExtendedModelMap(),new RedirectAttributesModelMap()));
        verify(repository).save(argThat(p -> p.getName().equals("NEW_VIEW") && p.getDisplayName().equals("New label")));
    }
    @Test void editCannotChangeSecurityCode() {
        var permission=new Permission();permission.setId(1L);permission.setName("USER_VIEW");when(repository.findById(1L)).thenReturn(Optional.of(permission));
        var form=form("USER_CREATE","Renamed label");
        controller.saveEdit(1L,form,new BeanPropertyBindingResult(form,"permissionForm"),new ExtendedModelMap(),new RedirectAttributesModelMap());
        assertEquals("USER_VIEW",permission.getName());assertEquals("Renamed label",permission.getDisplayName());
    }
    @Test void remoteValidationReturnsEditorAndSuccessReturnsMarker() {
        var form=form("USER_VIEW","View users");
        when(repository.findFirstByName("USER_VIEW")).thenReturn(Optional.of(new Permission()));
        assertEquals("admin/permissions/form :: editor",controller.remoteSaveNew(form,new BeanPropertyBindingResult(form,"permissionForm"),new ExtendedModelMap()));
        verify(repository,never()).save(any());
        when(repository.findFirstByName("USER_VIEW")).thenReturn(Optional.empty());
        assertEquals("admin/permissions/form :: saved",controller.remoteSaveNew(form,new BeanPropertyBindingResult(form,"permissionForm"),new ExtendedModelMap()));
    }
    @Test void pageRequiresExplicitPermission() {
        assertEquals("hasAuthority('PERMISSION_MANAGE')",PermissionAdministrationController.class.getAnnotation(org.springframework.security.access.prepost.PreAuthorize.class).value());
    }
}
