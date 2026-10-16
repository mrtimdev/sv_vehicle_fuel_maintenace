package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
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
import sv.timdev.dto.Measurement;
import sv.timdev.dto.Status;
import sv.timdev.entity.ApplicationSetting;
import sv.timdev.entity.CompanyTruck;
import sv.timdev.entity.Destination;
import sv.timdev.entity.DestinationInvoice;
import sv.timdev.entity.DestinationInvoiceVerify;
import sv.timdev.entity.Truck;

class CompanyTruckInvoiceViewTest {

    @Test
    void rendersMergedInvoiceAndVerificationColumnsInDesktopTable() {
        String html = render(true, "table");

        assertFalse(html.contains("Destination Invoices (ចំនួនបុងដឹកទំនិញ)"));
        assertTrue(html.contains("colspan=\"8\""));
        assertTrue(html.contains("Cleared Status"));
        assertTrue(html.contains("View cleared record details"));
        assertFalse(html.contains("class=\"deduction-date-btn"));
        assertTrue(html.indexOf("Revise Status") < html.indexOf("Cleared Status"));
        assertTrue(html.contains("Invoices Verify (ផ្ទៀងផ្ទាត់បុង)"));
        assertEquals(8, html.split("class=\"invoice-verify-cell", -1).length - 1);
        assertEquals(8, html.split("class=\"invoice-verify-content", -1).length - 1);
        assertTrue(html.contains("invoice-verify-approved"));
        assertTrue(html.contains("invoice-verify-rejected"));
        assertTrue(html.contains("invoice-verify-pending"));
        assertTrue(html.contains(">Reason:</span>"));
        assertTrue(html.contains("Missing receipt"));
    }

    @Test
    void rendersInvoiceAndVerificationStatusInMobileCard() {
        String html = render(false, "article");

        assertTrue(html.contains("Invoices Verify (ផ្ទៀងផ្ទាត់បុង)"));
        assertTrue(html.contains("Total: 36"));
        assertTrue(html.contains("General Cargo"));
        assertTrue(html.contains("invoice-verify-approved"));
        assertTrue(html.contains("invoice-verify-rejected"));
        assertTrue(html.contains("invoice-verify-pending"));
        assertTrue(html.contains(">Reason:</span>"));
    }

    private String render(boolean desktop, String selector) {
        CompanyTruck record = record();
        ApplicationSetting setting = new ApplicationSetting();
        setting.setShowFatsAndOilMaintenance(false);

        Map<String, Object> model = new HashMap<>();
        model.put("trucks", List.of(record));
        model.put("fuelLoanBalances", Map.of(record.getId(),
                CompanyTruckFuelBalance.from(50D, BigDecimal.TEN, BigDecimal.ZERO)));
        model.put("truckStatuses", Map.of());
        model.put("setting", setting);
        model.put("currentPage", 0);
        model.put("pageSizeNumber", 20);
        model.put("isDesktop", desktop);
        model.put("requestPathWithParams", "/company-trucks");

        MockServletContext servletContext = new MockServletContext();
        MockHttpServletRequest request = new MockHttpServletRequest(servletContext);
        request.setRequestURI("/company-trucks");
        MockHttpServletResponse response = new MockHttpServletResponse();
        var exchange = JakartaServletWebApplication.buildApplication(servletContext)
                .buildExchange(request, response);
        WebContext context = new WebContext(exchange, Locale.ENGLISH, model);

        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        return engine.process(new TemplateSpec("company-trucks/index", Set.of(selector), TemplateMode.HTML, null),
                context);
    }

    private CompanyTruck record() {
        Truck truck = new Truck();
        truck.setId(11L);
        truck.setLicensePlate("3H-2026");

        Destination destination = new Destination();
        destination.setId(12L);
        destination.setKhb(1);
        destination.setGeneralCargo(2);
        destination.setBlSoNo(3);
        destination.setEirOut(4);
        destination.setEirIn(5);
        destination.setDeliveryNote(6);
        destination.setReceipt(7);
        destination.setOther(8);

        DestinationInvoice invoice = destination.getInvoice();
        invoice.setTotal(36);
        DestinationInvoiceVerify verify = new DestinationInvoiceVerify();
        verify.setInvoice(invoice);
        verify.setKhbVerified(true);
        verify.setGeneralCargoVerified(false);
        verify.setGeneralCargoReason("Missing receipt");
        invoice.setVerify(verify);

        CompanyTruck record = new CompanyTruck();
        record.setClearStatus(sv.timdev.enums.ClearStatus.CLEARED);
        record.setId(10L);
        record.setDate(LocalDate.of(2026, 9, 18));
        record.setCreatedAt(LocalDateTime.of(2026, 9, 18, 8, 30));
        record.setTruck(truck);
        record.setDestination(destination);
        record.setTotalDestination("Port");
        record.setTotalKm(50D);
        record.setAverage(2.5D);
        record.setMeasurement(Measurement.MODERATE);
        record.setLitreQuantity(50D);
        record.setTotalOilsChange(50D);
        record.setOtherOils("—");
        record.setStatus(Status.PENDING);
        return record;
    }
}
