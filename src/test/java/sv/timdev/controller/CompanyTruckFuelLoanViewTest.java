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
import sv.timdev.entity.CompanyTruck;
import sv.timdev.entity.Truck;

class CompanyTruckFuelLoanViewTest {
    @ParameterizedTest
    @CsvSource({"50, 60, 50, 0 L, true", "50, 100, 60, 0 L, true", "50, 60, 20, 30.00 L, false"})
    void rendersLoanColumnRemainingFuelAndDangerRow(double oil, String loanQuantity, String used, String remaining, boolean danger) {
        CompanyTruck record = new CompanyTruck();
        record.setId(1L); record.setDate(LocalDate.of(2026, 9, 10)); record.setLitreQuantity(oil);
        record.setTotalOilsChange(oil);
        Truck truck = new Truck(); truck.setId(1L); truck.setLicensePlate("TEST-1"); record.setTruck(truck);
        ApplicationSetting setting = new ApplicationSetting(); setting.setShowFatsAndOilMaintenance(false);
        var servletContext = new MockServletContext();
        var request = new MockHttpServletRequest(servletContext); request.setRequestURI("/company-trucks");
        var exchange = JakartaServletWebApplication.buildApplication(servletContext)
                .buildExchange(request, new MockHttpServletResponse());
        var context = new WebContext(exchange, Locale.ENGLISH, Map.of(
                "trucks", List.of(record), "fuelLoanBalances", Map.of(1L,
                        CompanyTruckFuelBalance.from(oil, new BigDecimal(loanQuantity), new BigDecimal(used))),
                "truckStatuses", Map.of(), "setting", setting, "currentPage", 0, "pageSizeNumber", 20,
                "isDesktop", true, "requestPathWithParams", "/company-trucks"));
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/"); resolver.setSuffix(".html"); resolver.setTemplateMode(TemplateMode.HTML);
        var engine = new SpringTemplateEngine(); engine.setTemplateResolver(resolver);

        String html = engine.process(new TemplateSpec("company-trucks/index", Set.of("tr"), TemplateMode.HTML, null), context);

        assertTrue(html.indexOf("ប្រេងផ្សេងៗ") < html.indexOf("ប្រេងខ្ចី (Loan)"));
        assertTrue(html.indexOf("ប្រេងខ្ចី (Loan)") < html.indexOf("សរុបប្រេងចាក់អោយឡាន"));
        assertTrue(html.contains(">" + remaining + "</td>"));
        assertTrue(html.contains(">" + loanQuantity + ".00 L</td>"));
        assertEquals(danger, html.contains("fuel-loan-danger"));
    }
}
