package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.*;
import org.thymeleaf.TemplateSpec;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.thymeleaf.web.servlet.JakartaServletWebApplication;
import sv.timdev.dto.*;
import sv.timdev.entity.*;
import sv.timdev.enums.*;

class SmallTruckAdminClearViewTest {
    @ParameterizedTest
    @CsvSource({"ADMIN, 0, PENDING, true", "USER, 0, PENDING, false", "MANAGER, 0, PENDING, false", "ADMIN, 1, PENDING, false", "ADMIN, 0, CLEARED, false"})
    void onlyAdminsSeeUnclearedZeroFuelAction(RoleType role, int remaining, ClearStatus clearStatus, boolean visible) {
        var record = new CompanySmallTruck(); record.setId(7L); record.setClearStatus(clearStatus);
        var user = new User(); user.setRole(role);
        var servlet = new MockServletContext(); var request = new MockHttpServletRequest(servlet);
        var context = new WebContext(JakartaServletWebApplication.buildApplication(servlet).buildExchange(request, new MockHttpServletResponse()), Locale.ENGLISH,
                Map.of("record", record, "currentUser", new CustomUserDetails(user), "fuelBalance", new CompanyTruckFuelBalance(BigDecimal.TEN, BigDecimal.valueOf(remaining))));
        var resolver = new ClassLoaderTemplateResolver(); resolver.setPrefix("templates/"); resolver.setSuffix(".html");
        var engine = new SpringTemplateEngine(); engine.setTemplateResolver(resolver);
        String html = engine.process(new TemplateSpec("partials/truck-clear-report", Set.of("admin-small-index"), TemplateMode.HTML, null), context);
        assertEquals(visible, html.contains("/company-small-trucks/7/clear"));
    }
}
