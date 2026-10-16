package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;
import org.thymeleaf.TemplateSpec;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.thymeleaf.web.servlet.JakartaServletWebApplication;
import sv.timdev.dto.CompanyTruckFuelBalance;
import sv.timdev.entity.ApplicationSetting;
import sv.timdev.entity.CompanySmallTruck;
import sv.timdev.entity.Truck;

class CompanySmallTruckInvoiceViewTest {
    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {true, false})
    void rendersInvoiceCategoriesAndReviewStatus(boolean desktop) {
        double oil = 50; String used = "20";
        CompanySmallTruck record = new CompanySmallTruck();
        record.setId(1L); record.setDate(LocalDate.of(2026, 9, 10)); record.setLitreQuantity(oil);
        record.setTotalOilsChange(oil);
        Truck truck = new Truck(); truck.setId(1L); truck.setLicensePlate("TEST-1"); record.setTruck(truck);
        record.setDeductionDate(LocalDate.of(2026, 10, 14));
        record.setClearStatus(sv.timdev.enums.ClearStatus.CLEARED);
        var clearer = new sv.timdev.entity.User(); clearer.setFirstName("Admin"); clearer.setLastName("User");
        record.setClearedBy(clearer); record.setClearedAt(java.time.LocalDateTime.of(2026, 10, 15, 10, 30));
        var invoice = new sv.timdev.entity.SmallTruckInvoice(); invoice.setId(12L);
        invoice.setCompanySmallTruck(record); invoice.setKhb(1); invoice.setCoke(2); invoice.setFsmcg(3); invoice.setOther(4);
        var verify = new sv.timdev.entity.SmallTruckInvoicesVerify(); verify.setInvoice(invoice);
        verify.setKhbVerified(true); verify.setCokeVerified(false); verify.setCokeReason("Missing Coke invoice");
        invoice.setVerify(verify); record.setSmallTruckInvoice(invoice);
        ApplicationSetting setting = new ApplicationSetting(); setting.setShowFatsAndOilMaintenance(false);
        var servletContext = new MockServletContext();
        var request = new MockHttpServletRequest(servletContext); request.setRequestURI("/company-small-trucks");
        var exchange = JakartaServletWebApplication.buildApplication(servletContext)
                .buildExchange(request, new MockHttpServletResponse());
        var context = new WebContext(exchange, Locale.ENGLISH, Map.of(
                "trucks", List.of(record), "fuelLoanBalances", Map.of(1L,
                        CompanyTruckFuelBalance.from(oil, new BigDecimal(used), new BigDecimal(used))),
                "truckStatuses", Map.of(), "setting", setting, "currentPage", 0, "pageSizeNumber", 20,
                "isDesktop", desktop, "requestPathWithParams", "/company-small-trucks"));
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/"); resolver.setSuffix(".html"); resolver.setTemplateMode(TemplateMode.HTML);
        var engine = new SpringTemplateEngine(); engine.setTemplateResolver(resolver);

        String html = engine.process(new TemplateSpec("company-small-trucks/index", Set.of(desktop ? "table" : "article"), TemplateMode.HTML, null), context);

        assertTrue(html.contains("Cleared Status"));
        assertTrue(html.contains("CLEARED"));
        assertTrue(html.contains("View cleared record details"));
        assertFalse(html.contains("class=\"deduction-date-btn"));
        assertTrue(html.contains("Cleared by Admin User"));
        assertTrue(html.indexOf("Revise Status") < html.indexOf("Cleared Status"));
        assertTrue(html.contains("Invoices Verify"));
        assertTrue(html.contains("FSMCG"));
        assertTrue(html.contains("2026-10-14"));
        assertTrue(html.contains(desktop ? "invoice-verify-approved" : "Sufficient"));
        assertTrue(html.contains("Missing Coke invoice"));
        assertTrue(html.contains(desktop ? "invoice-verify-pending" : "Pending"));
        if (desktop) {
            assertEquals(4, html.split("class=\"invoice-verify-cell", -1).length - 1);
            assertTrue(html.contains("invoice-verify-group-heading"));
            assertTrue(html.contains("invoice-verify-rejected"));
            assertTrue(html.contains("invoice-verify-reason"));
        }
        assertEquals(desktop ? 0 : 4, html.split("class=\"small-invoice-review", -1).length - 1);
    }

}
