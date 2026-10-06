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

class CompanyTruckFuelLoanReportViewTest {
    @ParameterizedTest
    @CsvSource({"50, 0, 50 L, false", "50, 20, 30 L, false", "50, 50, 0 L, true"})
    void reportsShowPersistedLoanAndRemainingFuel(double oil, String used, String remaining, boolean danger) {
        CompanySmallTruck record = new CompanySmallTruck();
        record.setId(1L); record.setDate(LocalDate.of(2026, 9, 10)); record.setLitreQuantity(oil);
        record.setTotalOilsChange(oil); record.setStatus(sv.timdev.dto.Status.DEDUCTED);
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

        var big = new sv.timdev.entity.CompanyTruck();
        big.setId(1L); big.setDate(record.getDate()); big.setTruck(truck);
        big.setMeasurement(sv.timdev.dto.Measurement.MILD);
        big.setTotalOilsChange(oil); big.setStatus(sv.timdev.dto.Status.DEDUCTED);
        for (String route : List.of("company-trucks", "company-small-trucks")) {
            context.setVariable("trucks", List.of(route.equals("company-trucks") ? big : record));
            for (String view : List.of("desktop-view", "mobile-component")) {
                String fragment = view.equals("desktop-view") ? "desktop-view" : "mobile-view";
                String html = engine.process(new TemplateSpec(route + "/user-mark-report-" + view,
                        Set.of(fragment), TemplateMode.HTML, null), context);
                assertTrue(html.contains("Fuel Loan"), route + view);
                assertTrue(html.contains(used + " L"), route + view);
                assertTrue(html.contains(remaining), route + view);
                assertTrue(html.contains("/user-record/report"), "Keep delivery order report content");
                assertFalse(html.contains("action=DEDUCTED"), "Deducted reports should have no deduction action");
            }
        }
    }
}
