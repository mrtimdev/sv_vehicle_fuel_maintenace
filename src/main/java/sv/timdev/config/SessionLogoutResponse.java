package sv.timdev.config;

import java.io.IOException;
import jakarta.servlet.http.*;
import org.springframework.security.core.context.SecurityContextHolder;

public final class SessionLogoutResponse {
    private SessionLogoutResponse() {}

    public static void logout(HttpServletRequest request, HttpServletResponse response) throws IOException {
        HttpSession session = request.getSession(false);
        if (session != null) {
            try { session.invalidate(); } catch (IllegalStateException ignored) { }
        }
        SecurityContextHolder.clearContext();
        for (String name : new String[] {"JSESSIONID", "remember-me"}) {
            Cookie cookie = new Cookie(name, "");
            cookie.setPath(request.getContextPath().isEmpty() ? "/" : request.getContextPath());
            cookie.setHttpOnly(true);
            cookie.setSecure(request.isSecure());
            cookie.setMaxAge(0);
            response.addCookie(cookie);
        }
        response.setHeader("Cache-Control", "no-store");
        if ("XMLHttpRequest".equals(request.getHeader("X-Requested-With")) || request.getRequestURI().startsWith("/api/")) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.getWriter().write("{\"message\":\"Your session ended. Please sign in again.\"}");
        } else {
            response.sendRedirect(request.getContextPath() + "/auth/login?expired=true");
        }
    }
}
