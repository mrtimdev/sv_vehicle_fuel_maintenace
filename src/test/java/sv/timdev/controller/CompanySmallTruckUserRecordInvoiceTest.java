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

class CompanySmallTruckUserRecordInvoiceTest {
    @ParameterizedTest
    @CsvSource({"true, pending", "false, pending", "true, complete", "false, complete",
            "true, missing-other-reason", "false, missing-other-reason", "true, legacy", "false, legacy"})
    void verificationComesBeforeDeductionAndRequiresEveryAction(boolean desktop, String state) {
        double oil = 50; String used = "20";
        CompanySmallTruck record = new CompanySmallTruck();
        record.setId(1L); record.setDate(LocalDate.of(2026, 9, 10)); record.setLitreQuantity(oil);
        record.setTotalOilsChange(oil);
        if (!state.equals("legacy")) {
            var invoice = new sv.timdev.entity.SmallTruckInvoice(); invoice.setId(12L);
            invoice.setCompanySmallTruck(record); invoice.setKhb(1); invoice.setCoke(2); invoice.setFsmcg(3); invoice.setOther(0);
            var verify = new sv.timdev.entity.SmallTruckInvoicesVerify(); verify.setInvoice(invoice);
            if (!state.equals("pending")) {
                verify.setKhbVerified(true); verify.setCokeVerified(false); verify.setCokeReason("Missing Coke invoice"); verify.setFsmcgVerified(true);
                if (state.equals("complete")) verify.setOtherReason("No other invoices");
            }
            invoice.setVerify(verify); record.setSmallTruckInvoice(invoice);
        }
        Truck truck = new Truck(); truck.setId(1L); truck.setLicensePlate("TEST-1"); record.setTruck(truck);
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

        String html = engine.process(new TemplateSpec("company-small-trucks/" + (desktop ? "user-mark-desktop-view" : "user-mark-mobile-component"), Set.of(desktop ? "desktop-view" : "mobile-view"), TemplateMode.HTML, null), context);

        if (state.equals("legacy")) {
            assertFalse(html.contains("small-mark-deducted-submit"));
            assertTrue(html.contains("action=DEDUCTED"));
            return;
        }
        assertTrue(html.contains("Invoices Verify"));
        assertTrue(html.contains("Coke")); assertTrue(html.contains("FSMCG"));
        assertTrue(html.contains("data-reason-only=\"true\""));
        assertTrue(html.contains("small-mark-deducted-submit"));
        assertEquals(!state.equals("complete"), html.contains("disabled=\"disabled\""));
        assertTrue(html.indexOf("small-user-invoice") < html.indexOf("small-mark-deducted-submit"));
        if (!state.equals("pending")) assertTrue(html.contains("Missing Coke invoice"));
        if (!desktop) {
            boolean locked = !state.equals("complete");
            assertEquals(locked, html.contains("class=\"invoice-gated hidden\""));
            assertEquals(locked, html.contains("inert=\"inert\""));
            assertTrue(html.contains("Complete the required invoice information to proceed"));
            assertTrue(html.indexOf("small-user-invoice") < html.indexOf("invoice-gated"));
            assertTrue(html.indexOf("invoice-gated") < html.indexOf("truck-destination"));
        }
    }

}
