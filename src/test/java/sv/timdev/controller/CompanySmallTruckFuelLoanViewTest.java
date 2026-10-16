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

class CompanySmallTruckFuelLoanViewTest {
    @ParameterizedTest
    @CsvSource({"50, 50, 0 L, true", "50, 60, 0 L, true", "50, 20, 30 L, false",
            "419, 5, 414 L, false", "5, 5, 0 L, true"})
    void rendersLoanColumnRemainingFuelAndDangerRow(double oil, String used, String remaining, boolean danger) {
        CompanySmallTruck record = new CompanySmallTruck();
        record.setId(1L); record.setDate(LocalDate.of(2026, 9, 10)); record.setLitreQuantity(oil);
        record.setTotalOilsChange(oil);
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
                "isDesktop", true, "requestPathWithParams", "/company-small-trucks"));
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/"); resolver.setSuffix(".html"); resolver.setTemplateMode(TemplateMode.HTML);
        var engine = new SpringTemplateEngine(); engine.setTemplateResolver(resolver);

        String html = engine.process(new TemplateSpec("company-small-trucks/index", Set.of("tr"), TemplateMode.HTML, null), context);

        assertTrue(html.contains("ប្រេងខ្ចី (Loan)"));
        assertTrue(html.contains(">" + remaining + "</td>"));
        assertTrue(html.contains(">" + used + " L</td>"));
        assertEquals(danger, html.contains("fuel-loan-danger"));
    }
    @ParameterizedTest
    @CsvSource({"50, 50, 0 L, true", "50, 60, 0 L, true", "50, 20, 30 L, false",
            "419, 5, 414 L, false", "5, 5, 0 L, true"})
    void userRecordDisablesDeductionOnlyWhenFuelIsDepleted(double oil, String used, String remaining, boolean danger) {
        CompanySmallTruck record = new CompanySmallTruck();
        record.setId(1L); record.setDate(LocalDate.of(2026, 9, 10)); record.setLitreQuantity(oil);
        record.setTotalOilsChange(oil);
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
                "isDesktop", true, "requestPathWithParams", "/company-small-trucks"));
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/"); resolver.setSuffix(".html"); resolver.setTemplateMode(TemplateMode.HTML);
        var engine = new SpringTemplateEngine(); engine.setTemplateResolver(resolver);

        for (String view : List.of("user-mark-desktop-view", "user-mark-mobile-component")) {
            String fragment = view.contains("desktop") ? "desktop-view" : "mobile-view";
            String html = engine.process(new TemplateSpec("company-small-trucks/" + view,
                    Set.of(fragment), TemplateMode.HTML, null), context);
            assertEquals(danger, html.contains("fuel-loan-danger"), view);
            assertEquals(danger, html.contains("aria-disabled=\"true\""), view);
            assertEquals(!danger, html.contains("action=DEDUCTED"), view);
            assertEquals(danger, html.contains("/user-record/1/clear"), view);
            context.setVariable("maintenanceGateStatuses", Map.of(1L,
                    new sv.timdev.service.TruckMaintenanceOperationGate.State(List.of(), true)));
            String blockedHtml = engine.process(new TemplateSpec("company-small-trucks/" + view,
                    Set.of(fragment), TemplateMode.HTML, null), context);
            assertFalse(blockedHtml.contains("/user-record/1/clear"), view);
            context.setVariable("maintenanceGateStatuses", Map.of());
            assertTrue(html.contains(remaining), view);
            assertTrue(html.contains(used + " L"), view);
        }
    }

}
