package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.context.request.*;
import sv.timdev.dto.CustomUserDetails;
import sv.timdev.entity.*;
import sv.timdev.enums.RoleType;
import sv.timdev.repository.*;

class UserPermissionLogoutTest {
    @AfterEach void cleanup() { SecurityContextHolder.clearContext(); RequestContextHolder.resetRequestAttributes(); }
    User user(long id,String username) { var user = new User();user.setId(id);user.setUsername(username);user.setRole(RoleType.USER); return user; }
    @Test void editUserChangesRevisionAndPublishesRevocationOnlyWhenIdsChange() {
        var users = mock(UserRepository.class); var events = mock(ApplicationEventPublisher.class);var service = new UserService();
        ReflectionTestUtils.setField(service,"userRepository",users);ReflectionTestUtils.setField(service,"events",events);
        var user = user(7,"target");user.setPermissionVersion(3);user.setFuelCabinetNos(Set.of(1));
        var permission = new Permission();permission.setId(1L);
        when(users.findPermissionsByUserId(7L)).thenAnswer(i -> new ArrayList<>(user.getPermissions()));
        when(users.lockForPermissionUpdate(7L)).thenReturn(Optional.of(user));when(users.save(any())).thenAnswer(i->i.getArgument(0));
        service.updateUserWithPermissions(user,Set.of(permission));
        assertEquals(4,user.getPermissionVersion());assertEquals(Set.of(permission),user.getPermissions());assertEquals(Set.of(1),user.getFuelCabinetNos());
        verify(events).publishEvent(new UserPermissionsChanged(7L));
        clearInvocations(events);
        var sameId = new Permission();sameId.setId(1L);
        service.updateUserWithPermissions(user,Set.of(sameId));
        assertEquals(4,user.getPermissionVersion());verifyNoInteractions(events);
        service.updateUserWithPermissions(user,Set.of());
        assertEquals(5,user.getPermissionVersion());verify(events).publishEvent(new UserPermissionsChanged(7L));
    }
    @Test void staleProfileCannotResetACommittedPermissionRevisionOrPermissionSelection() {
        var users=mock(UserRepository.class);var service=new UserService();ReflectionTestUtils.setField(service,"userRepository",users);
        var saved=user(7,"target");var permission=new Permission();permission.setId(2L);saved.setPermissions(Set.of(permission));
        when(users.lockForPermissionUpdate(7L)).thenReturn(Optional.of(saved));when(users.findPermissionVersionById(7L)).thenReturn(Optional.of(5L));
        when(users.findPermissionsByUserId(7L)).thenReturn(List.of(permission));
        var stale=user(7,"target");service.updateUser(stale);
        assertEquals(5,stale.getPermissionVersion());assertEquals(Set.of(permission),stale.getPermissions());
    }
    @Test void terminationExpiresEveryTargetSessionIncludingOldUsernameButLeavesAdminLoggedIn() {
        var registry = new SessionRegistryImpl();var users=mock(UserRepository.class);var records=mock(UserSessionRepository.class);
        var service=new SessionTerminationService();ReflectionTestUtils.setField(service,"sessionRegistry",registry);ReflectionTestUtils.setField(service,"userRepository",users);ReflectionTestUtils.setField(service,"userSessionRepository",records);
        var target=user(7,"new-name");var old=new CustomUserDetails(user(7,"old-name"));var current=new CustomUserDetails(target);var admin=new CustomUserDetails(user(1,"admin"));
        registry.registerNewSession("target-1",old);registry.registerNewSession("target-2",current);registry.registerNewSession("admin",admin);
        var record=new UserSession();record.setActive(true);when(users.findById(7L)).thenReturn(Optional.of(target));when(records.findByUserAndActiveTrue(target)).thenReturn(List.of(record));
        var auth=new UsernamePasswordAuthenticationToken(admin,null,admin.getAuthorities());SecurityContextHolder.getContext().setAuthentication(auth);
        service.terminateAllUserSessions(7L);
        assertTrue(registry.getSessionInformation("target-1").isExpired());assertTrue(registry.getSessionInformation("target-2").isExpired());assertFalse(registry.getSessionInformation("admin").isExpired());assertFalse(record.isActive());assertSame(auth,SecurityContextHolder.getContext().getAuthentication());
    }
    @Test void selfPermissionChangeInvalidatesCurrentSessionAndClearsAuthentication() {
        var registry=new SessionRegistryImpl();var users=mock(UserRepository.class);var records=mock(UserSessionRepository.class);var service=new SessionTerminationService();
        ReflectionTestUtils.setField(service,"sessionRegistry",registry);ReflectionTestUtils.setField(service,"userRepository",users);ReflectionTestUtils.setField(service,"userSessionRepository",records);
        var target=user(7,"target");when(users.findById(7L)).thenReturn(Optional.of(target));when(records.findByUserAndActiveTrue(target)).thenReturn(List.of());
        var principal=new CustomUserDetails(target);SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal,null,principal.getAuthorities()));
        var request=new MockHttpServletRequest();var session=new MockHttpSession();request.setSession(session);var response=new MockHttpServletResponse();RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request,response));
        service.terminateAllUserSessions(7L);
        assertTrue(session.isInvalid());assertNull(SecurityContextHolder.getContext().getAuthentication());assertEquals(0,response.getCookie("remember-me").getMaxAge());
    }
}
