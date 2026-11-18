package sv.timdev.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import lombok.RequiredArgsConstructor;
import sv.timdev.dto.CustomUserDetails;
import sv.timdev.repository.UserRepository;

@Component
@RequiredArgsConstructor
public class SessionValidationFilter extends OncePerRequestFilter {
    private final SessionRegistry sessionRegistry;
    private final UserRepository users;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        HttpSession session = request.getSession(false);
        var info = session == null ? null : sessionRegistry.getSessionInformation(session.getId());
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        boolean revoked = info != null && info.isExpired();
        if (!revoked && authentication != null && authentication.getPrincipal() instanceof CustomUserDetails details) {
            long current = users.findPermissionVersionById(details.getUser().getId()).orElse(-1L);
            revoked = current != details.getPermissionVersion();
        }
        if (revoked) { SessionLogoutResponse.logout(request, response); return; }
        chain.doFilter(request, response);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        return path.equals("/auth/login") || path.equals("/auth/logout") || path.equals("/auth/register")
                || path.startsWith("/css/") || path.startsWith("/js/") || path.startsWith("/images/")
                || path.startsWith("/webjars/") || path.equals("/error") || path.startsWith("/api/v1/auth/")
                || path.startsWith("/api/v1/all/");
    }
}
