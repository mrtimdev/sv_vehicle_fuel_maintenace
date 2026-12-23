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
        var cache = new HttpSessionRequestCache();
        var saved = cache.getRequest(request, response);
        cache.removeRequest(request, response);
        if (saved instanceof org.springframework.security.web.savedrequest.DefaultSavedRequest original) {
            String path = original.getRequestURI();
            String context = request.getContextPath();
            if (path.startsWith(context) && path.substring(context.length()).matches(
                    "/company-(?:small-)?trucks/[A-Za-z0-9_-]{48}/details")
                    && java.util.Arrays.equals(original.getParameterValues("quickView"), new String[]{"true"})) {
                response.sendRedirect(path + "?quickView=true");
                return;
            }
        }
        response.sendRedirect(request.getContextPath() + landing.forAuthentication(authentication));
    }
}
