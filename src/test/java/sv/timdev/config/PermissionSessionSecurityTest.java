package sv.timdev.config;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.mock.web.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.core.userdetails.UserDetailsService;
import sv.timdev.dto.CustomUserDetails;
import sv.timdev.entity.User;
import sv.timdev.enums.RoleType;
import sv.timdev.repository.UserRepository;

class PermissionSessionSecurityTest {
    final UserRepository users = mock(UserRepository.class);
    final SessionRegistryImpl registry = new SessionRegistryImpl();
    @AfterEach void cleanup() { SecurityContextHolder.clearContext(); }
    CustomUserDetails principal(long version) {
        var user = new User(); user.setId(7L); user.setUsername("target"); user.setPassword("encoded-password"); user.setActive(true); user.setRole(RoleType.USER); user.setPermissionVersion(version);
        return new CustomUserDetails(user);
    }
    void auth(CustomUserDetails principal) { SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal,null,principal.getAuthorities())); }
    @Test void permissionRevisionRejectsOldSessionBeforeProtectedHandlerAndClearsCookies() throws Exception {
        var old = principal(0); auth(old); old.getUser().setPermissionVersion(1); // Cached principal must keep its original snapshot.
        when(users.findPermissionVersionById(7L)).thenReturn(Optional.of(1L));
        var request = new MockHttpServletRequest("POST","/destinations/store"); request.addHeader("X-Requested-With","XMLHttpRequest");
        var session = new MockHttpSession(); request.setSession(session);
        var response = new MockHttpServletResponse();
        var chain = mock(jakarta.servlet.FilterChain.class);
        new SessionValidationFilter(registry,users).doFilter(request,response,chain);
        verifyNoInteractions(chain); assertEquals(401,response.getStatus()); assertTrue(session.isInvalid());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertEquals(0,response.getCookie("remember-me").getMaxAge()); assertEquals(0,response.getCookie("JSESSIONID").getMaxAge());
    }
    @Test void unchangedRevisionAllowsRequestAndExpiredRegistryRedirectsToLogin() throws Exception {
        var principal = principal(2); auth(principal);
        when(users.findPermissionVersionById(7L)).thenReturn(Optional.of(2L));
        var request = new MockHttpServletRequest("GET","/destinations/u"); var session = new MockHttpSession(); request.setSession(session);
        var response = new MockHttpServletResponse(); var chain = mock(jakarta.servlet.FilterChain.class);
        var filter = new SessionValidationFilter(registry,users);
        filter.doFilter(request,response,chain); verify(chain).doFilter(request,response);
        registry.registerNewSession(session.getId(),principal); registry.getSessionInformation(session.getId()).expireNow();
        var rejected = mock(jakarta.servlet.FilterChain.class); var expiredResponse = new MockHttpServletResponse();
        filter.doFilter(request,expiredResponse,rejected);
        verifyNoInteractions(rejected); assertEquals("/auth/login?expired=true",expiredResponse.getRedirectedUrl());
    }
    @Test void oldRememberMeCookieCannotRestoreLoginAfterChangeButNewLoginWorks() {
        var details = mock(UserDetailsService.class);
        var old = principal(0);
        when(details.loadUserByUsername("target")).thenReturn(old);
        when(users.findPermissionVersionByUsername("target")).thenReturn(Optional.of(0L));
        var remember = new PermissionRememberMeServices("test-key",details,users);
        var issueRequest = new MockHttpServletRequest(); var issueResponse = new MockHttpServletResponse();
        var authentication = new UsernamePasswordAuthenticationToken(old,null,old.getAuthorities());
        remember.onLoginSuccess(issueRequest,issueResponse,authentication);
        var cookie = issueResponse.getCookie("remember-me"); assertNotNull(cookie);
        var request = new MockHttpServletRequest(); request.setCookies(cookie);
        assertNotNull(remember.autoLogin(request,new MockHttpServletResponse()));
        var fresh = principal(1); when(details.loadUserByUsername("target")).thenReturn(fresh);
        when(users.findPermissionVersionByUsername("target")).thenReturn(Optional.of(1L));
        var rejected = new MockHttpServletResponse(); assertNull(remember.autoLogin(request,rejected));
        assertEquals(0,rejected.getCookie("remember-me").getMaxAge());
        var freshResponse = new MockHttpServletResponse(); remember.onLoginSuccess(issueRequest,freshResponse,new UsernamePasswordAuthenticationToken(fresh,null,fresh.getAuthorities()));
        var freshRequest = new MockHttpServletRequest(); freshRequest.setCookies(freshResponse.getCookie("remember-me"));
        assertNotNull(remember.autoLogin(freshRequest,new MockHttpServletResponse()));
    }
}
