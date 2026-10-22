package sv.timdev.config;

import java.io.IOException;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.access.AccessDeniedHandlerImpl;
import org.springframework.security.web.csrf.CsrfException;

/** Recover an expired login form without relaxing CSRF checks on any request. */
public class LoginCsrfAccessDeniedHandler implements AccessDeniedHandler {
    private final AccessDeniedHandler fallback = new AccessDeniedHandlerImpl();
    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException exception)
            throws IOException, ServletException {
        if (exception instanceof CsrfException && "POST".equals(request.getMethod())
                && (request.getContextPath() + "/auth/login").equals(request.getRequestURI())) {
            response.sendRedirect(request.getContextPath() + "/auth/login?formExpired=true");
            return;
        }
        fallback.handle(request,response,exception);
    }
}
