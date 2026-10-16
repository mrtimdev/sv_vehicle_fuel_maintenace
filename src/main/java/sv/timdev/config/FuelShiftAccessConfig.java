package sv.timdev.config;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import jakarta.servlet.http.*;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.*;
import org.springframework.web.servlet.config.annotation.*;
import sv.timdev.dto.CustomUserDetails;
import sv.timdev.service.*;
@Configuration @RequiredArgsConstructor
public class FuelShiftAccessConfig implements WebMvcConfigurer {
    private final FuelShiftService shifts;
    private final ApplicationSettingService settings;
    @Override public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
                var setting = settings.getSetting();
                if (!setting.isRequireFuelShift() && !setting.isRequireFuelCabinetSetup()) return true;
                var auth = SecurityContextHolder.getContext().getAuthentication();
                if (auth == null || !(auth.getPrincipal() instanceof CustomUserDetails principal)) return true;
                String path = request.getRequestURI().substring(request.getContextPath().length());
                if (shifts.assignedCabinets(principal.getUser()).isEmpty()) {
                    if (principal.getUser().getRole() == sv.timdev.enums.RoleType.ADMIN || !setting.isRequireFuelCabinetSetup()) return true;
                    response.sendRedirect(request.getContextPath()+"/fuel-shifts?setupRequired=true&returnTo="+URLEncoder.encode(path,StandardCharsets.UTF_8));
                    return false;
                }
                if (!setting.isRequireFuelShift()) return true;
                var active = shifts.activeForUser(principal.getUser());
                if (active.isPresent() && shifts.canOperate(active.get(),principal.getUser())) return true;
                response.sendRedirect(request.getContextPath()+"/fuel-shifts?required=true&returnTo="+URLEncoder.encode(path,StandardCharsets.UTF_8));
                return false;
            }
        }).addPathPatterns("/company-trucks/user-record", "/company-small-trucks/user-record");
    }
}
