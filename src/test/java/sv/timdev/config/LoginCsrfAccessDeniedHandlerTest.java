package sv.timdev.config;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.csrf.*;

class LoginCsrfAccessDeniedHandlerTest {
    private final LoginCsrfAccessDeniedHandler handler=new LoginCsrfAccessDeniedHandler();
    @Test void missingLoginTokenRedirectsToFreshFormWithoutAuthenticating() throws Exception {
        var request=new MockHttpServletRequest("POST","/auth/login");var response=new MockHttpServletResponse();
        handler.handle(request,response,new MissingCsrfTokenException(null));
        assertEquals(302,response.getStatus());assertEquals("/auth/login?formExpired=true",response.getRedirectedUrl());assertNull(request.getSession(false));
    }
    @Test void staleTokenRedirectWorksUnderContextPath() throws Exception {
        var request=new MockHttpServletRequest("POST","/app/auth/login");request.setContextPath("/app");var response=new MockHttpServletResponse();
        handler.handle(request,response,new InvalidCsrfTokenException(new DefaultCsrfToken("X-CSRF-TOKEN","_csrf","current"),"stale"));
        assertEquals("/app/auth/login?formExpired=true",response.getRedirectedUrl());
    }
    @Test void csrfFilterRejectsMissingAndStaleTokensButPassesValidLoginToken() throws Exception {
        for(String supplied : new String[]{null,"stale","current"}) {
            var repository=new HttpSessionCsrfTokenRepository();
            var filter=new CsrfFilter(repository);filter.setAccessDeniedHandler(handler);
            var request=new MockHttpServletRequest("POST","/auth/login");var response=new MockHttpServletResponse();
            repository.saveToken(new DefaultCsrfToken("X-CSRF-TOKEN","_csrf","current"),request,response);
            var csrfHandler=new CsrfTokenRequestAttributeHandler();filter.setRequestHandler(csrfHandler);
            if(supplied!=null) request.setParameter("_csrf",supplied);
            var reached=new java.util.concurrent.atomic.AtomicBoolean();
            filter.doFilter(request,response,(req,res)->reached.set(true));
            assertEquals("current".equals(supplied),reached.get());
            if(!reached.get()) assertEquals("/auth/login?formExpired=true",response.getRedirectedUrl());
        }
    }
    @Test void otherFormsAndOrdinaryAccessDenialsStillReturnForbidden() throws Exception {
        for(var path:new String[]{"/admin/permissions/create","/auth/login"}) {
            var response=new MockHttpServletResponse();handler.handle(new MockHttpServletRequest("POST",path),response,
                path.equals("/auth/login") ? new AccessDeniedException("Denied") : new MissingCsrfTokenException(null));
            assertEquals(403,response.getStatus());assertNull(response.getRedirectedUrl());
        }
    }
}
