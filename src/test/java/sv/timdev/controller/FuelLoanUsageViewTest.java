package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.domain.PageImpl;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;
import org.thymeleaf.TemplateSpec;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.thymeleaf.web.servlet.JakartaServletWebApplication;
import sv.timdev.entity.FuelLoan;
import sv.timdev.entity.Truck;

class FuelLoanUsageViewTest {
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void rendersUsageActionAndDisablesDeleteOnlyWhenBlocked(boolean blocked) {
        Truck truck = new Truck();
        truck.setId(1L);
        truck.setLicensePlate("TEST-1");
        FuelLoan loan = new FuelLoan();
        loan.setId(7L);
        loan.setTruck(truck);
        loan.setDate(LocalDate.of(2026, 9, 10));
        loan.setQuantity(new BigDecimal("60.00"));
        loan.setCreatedAt(LocalDateTime.of(2026, 9, 10, 9, 0));
        loan.setCreatedBy("tester");
        loan.setSource("MANUAL");

        var servletContext = new MockServletContext();
        var request = new MockHttpServletRequest(servletContext);
        request.setRequestURI("/fuel-loans");
        var exchange = JakartaServletWebApplication.buildApplication(servletContext)
                .buildExchange(request, new MockHttpServletResponse());
        var context = new WebContext(exchange, Locale.ENGLISH, Map.of(
                "items", new PageImpl<>(List.of(loan)),
                "deleteBlockedLoanIds", blocked ? Set.of(7L) : Set.of()));
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        var engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);

        String html = engine.process(new TemplateSpec("fuel-loans/index",
                Set.of("tr", "dialog"), TemplateMode.HTML, null), context);

        assertTrue(html.contains("data-loan-usage-url=\"/fuel-loans/usage/7\""));
        assertTrue(html.contains("fas fa-eye"));
        assertTrue(html.contains("id=\"fuel-loan-usage-modal\""));
        assertTrue(html.contains("aria-label=\"Close loan usage\""));
        var deleteButton = Pattern.compile("<button[^>]*data-loan-delete[^>]*>").matcher(html);
        assertTrue(deleteButton.find());
        assertEquals(blocked, deleteButton.group().contains("disabled=\"disabled\""));
        assertEquals(blocked, deleteButton.group().contains("a linked company truck is DEDUCTED"));
    }
}
