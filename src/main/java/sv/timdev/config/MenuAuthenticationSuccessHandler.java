package sv.timdev.config;

import java.io.IOException;
import jakarta.servlet.http.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.stereotype.Component;
import sv.timdev.listener.SessionTracker;
import sv.timdev.service.UserLandingPageService;

@Component
@RequiredArgsConstructor
public class MenuAuthenticationSuccessHandler implements AuthenticationSuccessHandler {
    private final UserLandingPageService landing;
    private final SessionTracker sessionTracker;

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
            Authentication authentication) throws IOException {
        sessionTracker.trackLogin(authentication.getName(), request.getSession().getId());
        new HttpSessionRequestCache().removeRequest(request, response);
        response.sendRedirect(request.getContextPath() + landing.forAuthentication(authentication));
    }
}
