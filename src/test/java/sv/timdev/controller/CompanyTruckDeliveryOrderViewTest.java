package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.web.csrf.DefaultCsrfToken;
import org.thymeleaf.TemplateSpec;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.thymeleaf.web.servlet.JakartaServletWebApplication;
import sv.timdev.dto.Status;
import sv.timdev.entity.*;

class CompanyTruckDeliveryOrderViewTest {
    @ParameterizedTest
    @CsvSource({"false, true, true", "false, false, true", "true, true, true", "true, false, true",
            "false, true, false", "false, false, false", "true, true, false", "true, false, false"})
    void rendersModalControlsExistingDetailsAndCsrfForBothReportLayouts(boolean small, boolean desktop, boolean existing) {
        String html = render(small, desktop, existing);
        String module = small ? "company-small-trucks" : "company-trucks";
        assertTrue(html.contains("data-do-endpoint=\"/" + module + "/user-record/report/7/delivery-order\""));
        assertTrue(html.contains("/" + module + "/user-record/report/7/delivery-order/attachment"));
        if (existing) assertTrue(html.contains("data-do-number=\"DO-&lt;script&gt;\""));
        else assertFalse(html.contains("data-do-number=")); // Thymeleaf omits empty data attributes.
        assertFalse(html.contains("DO-<script>"));
        assertTrue(html.contains(existing ? "Edit DO" : "Add DO"));
        assertEquals(existing, html.contains("proof.png"));
        assertEquals(1, html.split("id=\"delivery-order-dialog\"", -1).length - 1);
        assertEquals(1, html.split("id=\"delivery-order-viewer\"", -1).length - 1);
        assertTrue(html.contains("View full screen"));
        assertTrue(html.contains("accept=\".jpg,.jpeg,.png,.gif,.webp,.bmp\""));
        if (desktop) {
            assertTrue(html.contains("<th scope=\"col\" class=\"do-table-heading\">DO Number</th>"));
            assertTrue(html.contains("<th scope=\"col\" class=\"do-table-heading\">Image</th>"));
            assertEquals(2, html.split("class=\"do-table-cell\"", -1).length - 1);
        } else {
            assertTrue(html.contains("class=\"do-mobile-columns\""));
            assertTrue(html.contains("class=\"do-column-label\">DO Number</p>"));
            assertTrue(html.contains("class=\"do-column-label\">Image</p>"));
        }
        String imageUrl = "/" + module + "/user-record/report/7/delivery-order/image";
        assertEquals(existing, html.contains(" src=\"" + imageUrl + "\""));
        assertTrue(html.contains("id=\"do-viewer-close\""));
        assertTrue(html.contains("id=\"do-viewer-image\""));
        assertTrue(html.contains("aria-haspopup=\"dialog\""));
        assertTrue(html.contains("name=\"doNumber\""));
        assertTrue(html.contains("name=\"attachment\" type=\"file\""));
        assertFalse(html.contains("multiple"));
        assertTrue(html.contains("name=\"_csrf\" value=\"test-token\""));
        assertTrue(html.contains("/js/delivery-order.js"));
        assertTrue(html.contains("/css/delivery-order.css"));
    }

    private String render(boolean small, boolean desktop, boolean existing) {
        var truck = new Truck(); truck.setId(3L); truck.setLicensePlate("TEST-123");
        var details = new DeliveryOrderDetails(); details.setNumber("DO-<script>"); details.setAttachmentName("proof.png");
        var big = new CompanyTruck(); big.setId(7L); big.setDate(LocalDate.of(2026, 9, 14)); big.setTruck(truck);
        big.setStatus(Status.DEDUCTED); big.setMeasurement(sv.timdev.dto.Measurement.MODERATE); big.setDeliveryOrder(details);
        var little = new CompanySmallTruck(); little.setId(7L); little.setDate(big.getDate()); little.setTruck(truck);
        little.setStatus(Status.DEDUCTED); little.setMeasurement("Per trip"); little.setDeliveryOrder(details);
        if (!existing) { big.setDeliveryOrder(null); little.setDeliveryOrder(null); }
        String module = small ? "company-small-trucks" : "company-trucks";
        var request = new MockHttpServletRequest(new MockServletContext()); request.setRequestURI("/" + module + "/user-record/report");
        var exchange = JakartaServletWebApplication.buildApplication(request.getServletContext())
                .buildExchange(request, new MockHttpServletResponse());
        var model = new HashMap<String, Object>();
        model.put("fuelLoanBalances", java.util.Map.of(7L, new sv.timdev.dto.CompanyTruckFuelBalance(java.math.BigDecimal.ZERO, java.math.BigDecimal.ZERO)));
        model.put("showAll", false);
        model.put("trucks", small ? List.of(little) : List.of(big)); model.put("isDesktop", desktop);
        model.put("pageSize", "20"); model.put("pageSizeNumber", 20); model.put("currentPage", 0); model.put("totalPages", 1);
        model.put("requestPathWithParams", request.getRequestURI()); model.put("deliveryOrderMaxFileSize", 5242880);
        model.put("_csrf", new DefaultCsrfToken("X-CSRF-TOKEN", "_csrf", "test-token"));
        var context = new WebContext(exchange, Locale.ENGLISH, model);
        var resolver = new ClassLoaderTemplateResolver(); resolver.setPrefix("templates/"); resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        var engine = new SpringTemplateEngine(); engine.setTemplateResolver(resolver);
        return engine.process(new TemplateSpec(module + "/trucks_for_users_mark_report", Set.of("content"), TemplateMode.HTML, null), context);
    }
}
