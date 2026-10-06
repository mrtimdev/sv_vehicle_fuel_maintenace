package sv.timdev.controller;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.Authentication;
import org.springframework.ui.ExtendedModelMap;
import sv.timdev.service.UserLandingPageService;

class LoginLandingControllerTest {
    @Test void authenticatedRootAndLoginUseTheSameLandingAsSuccessfulSignIn() {
        var landing=mock(UserLandingPageService.class);var auth=mock(Authentication.class);
        when(auth.isAuthenticated()).thenReturn(true);
        when(landing.forAuthentication(auth)).thenReturn("/fuel-shifts?required=true&returnTo=/company-trucks/user-record");
        var request=new MockHttpServletRequest();
        assertEquals("redirect:/fuel-shifts?required=true&returnTo=/company-trucks/user-record",new HomeController(landing).handleRootRequest(auth,request.getSession()));
        assertEquals("redirect:/fuel-shifts?required=true&returnTo=/company-trucks/user-record",new LoginController(mock(AuthenticationManager.class),landing).showLoginForm(auth,null,null,new ExtendedModelMap(),request));
    }
    @Test void loginErrorWithoutExistingSessionDoesNotThrow() {
        var model=new ExtendedModelMap();
        assertEquals("auth/login",new LoginController(mock(AuthenticationManager.class),mock(UserLandingPageService.class)).showLoginForm(null,"true",null,model,new MockHttpServletRequest()));
        assertTrue(model.containsAttribute("error"));
    }
}
