package sv.timdev.config;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import sv.timdev.listener.SessionTracker;
import sv.timdev.service.UserLandingPageService;

class MenuAuthenticationSuccessHandlerTest {
    @Test void tracksLoginAndUsesAllowedLandingInsteadOfCachedAdminRequest() throws Exception {
        var landing=mock(UserLandingPageService.class);var tracker=mock(SessionTracker.class);
        var auth=mock(Authentication.class);when(auth.getName()).thenReturn("sayren");
        when(landing.forAuthentication(auth)).thenReturn("/fuel-shifts?required=true&returnTo=/company-trucks/user-record");
        var request=new MockHttpServletRequest();request.setContextPath("/fuel");request.setRequestURI("/fuel/admin/dashboard");
        var response=new MockHttpServletResponse();var cache=new HttpSessionRequestCache();cache.saveRequest(request,response);
        new MenuAuthenticationSuccessHandler(landing,tracker).onAuthenticationSuccess(request,response,auth);
        verify(tracker).trackLogin("sayren",request.getSession().getId());
        assertEquals("/fuel/fuel-shifts?required=true&returnTo=/company-trucks/user-record",response.getRedirectedUrl());
        assertNull(cache.getRequest(request,response));
    }
}
