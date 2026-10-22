package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.validation.BeanPropertyBindingResult;
import sv.timdev.dto.AccountProfileForm;
import sv.timdev.entity.User;
import sv.timdev.enums.RoleType;
import sv.timdev.repository.UserRepository;

class AccountProfileServiceTest {
    final UserRepository users=mock(UserRepository.class);
    final PasswordEncoder encoder=mock(PasswordEncoder.class);
    final ApplicationEventPublisher events=mock(ApplicationEventPublisher.class);
    final AccountProfileService service=new AccountProfileService(users,encoder,events);
    User user; AccountProfileForm form;
    @BeforeEach void setup() {
        user=new User();user.setId(7L);user.setUsername("owner");user.setEmail("owner@example.com");user.setPassword("original-hash");user.setRole(RoleType.USER);user.setActive(true);
        when(users.lockForPermissionUpdate(7L)).thenReturn(Optional.of(user));
        form=new AccountProfileForm();form.setUsername("owner");form.setEmail("owner@example.com");form.setFirstName("Updated");
    }
    @Test void optionalPasswordsPreserveHashPermissionsRoleAndStatus() {
        var errors=new BeanPropertyBindingResult(form,"profile");assertFalse(service.update(7L,form,errors));assertFalse(errors.hasErrors());
        assertEquals("Updated",user.getFirstName());assertEquals("original-hash",user.getPassword());assertEquals(RoleType.USER,user.getRole());assertTrue(user.isActive());assertEquals(0,user.getPermissionVersion());verifyNoInteractions(encoder,events);
    }
    @Test void usernameChangeRequiresCurrentPasswordAndDoesNotSaveOnError() {
        form.setUsername("new-owner");var errors=new BeanPropertyBindingResult(form,"profile");service.update(7L,form,errors);
        assertTrue(errors.hasFieldErrors("currentPassword"));assertEquals("owner",user.getUsername());verify(users,never()).saveAndFlush(any());verifyNoInteractions(events);
    }
    @Test void credentialChangeEncodesPasswordAndRevokesAllOldAuthentication() {
        form.setUsername("new-owner");form.setCurrentPassword("old-password");form.setNewPassword("new-password");form.setConfirmPassword("new-password");
        when(encoder.matches("old-password","original-hash")).thenReturn(true);when(encoder.encode("new-password")).thenReturn("new-hash");
        var errors=new BeanPropertyBindingResult(form,"profile");assertTrue(service.update(7L,form,errors));assertFalse(errors.hasErrors());
        assertEquals("new-owner",user.getUsername());assertEquals("new-hash",user.getPassword());assertEquals(1,user.getPermissionVersion());verify(events).publishEvent(new UserPermissionsChanged(7L));
    }
    @Test void duplicateUsernameEmailAndMismatchedPasswordsPreventAllWrites() {
        var other=new User();other.setId(8L);when(users.findByUsername("taken")).thenReturn(Optional.of(other));when(users.findByEmail("taken@example.com")).thenReturn(Optional.of(other));
        form.setUsername("taken");form.setEmail("taken@example.com");form.setCurrentPassword("old-password");form.setNewPassword("new-password");form.setConfirmPassword("different");
        when(encoder.matches("old-password","original-hash")).thenReturn(true);
        var errors=new BeanPropertyBindingResult(form,"profile");service.update(7L,form,errors);
        assertTrue(errors.hasFieldErrors("username"));assertTrue(errors.hasFieldErrors("email"));assertTrue(errors.hasFieldErrors("confirmPassword"));verify(users,never()).saveAndFlush(any());
    }
}
