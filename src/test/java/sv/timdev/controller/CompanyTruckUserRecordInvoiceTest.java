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
import sv.timdev.dto.Measurement;
import sv.timdev.entity.ApplicationSetting;
import sv.timdev.entity.CompanyTruck;
import sv.timdev.entity.Truck;
import sv.timdev.entity.Destination;
import sv.timdev.entity.DestinationInvoiceVerify;

class CompanyTruckUserRecordInvoiceTest {
    @ParameterizedTest
    @CsvSource({"true, false", "false, false", "true, true", "false, true"})
    void showsOnlyOtherReasonForZeroInvoicesAndRestoresCompletion(boolean desktop, boolean complete) {
        Destination destination = new Destination();
        destination.setKhb(0);
        destination.setOther(0);
        destination.setTotal(0);
        destination.getInvoice().setId(12L);
        if (complete) {
            var verification = new DestinationInvoiceVerify();
            verification.setInvoice(destination.getInvoice());
            verification.setOtherVerified(false);
            verification.setOtherReason("No slips were issued");
            destination.getInvoice().setVerify(verification);
        }

        String html = render(desktop, destination);

        assertEquals(1, html.split("class=\"invoice-field-card", -1).length - 1);
        assertTrue(html.contains("មូលហេតុបន្ថែម (តម្រូវឱ្យបញ្ចូល)"));
        assertTrue(html.contains("name=\"otherReason\""));
        assertTrue(html.contains("data-reason-only=\"true\""));
        assertFalse(html.contains("invoice-verify-check"));
        assertFalse(html.contains("Total: 0"));
        assertTrue(html.contains(complete ? ">1/1</span>" : ">0/1</span>"));
        assertEquals(complete, html.contains("No slips were issued</textarea>"));
        assertButtonLocked(html, !complete);
    }

    @ParameterizedTest
    @CsvSource({"true, false", "false, false", "true, true", "false, true"})
    void showsOnlyPositiveInvoicesAndCountsOnlyTheirActions(boolean desktop, boolean complete) {
        Destination destination = new Destination();
        destination.setKhb(2);
        destination.setReceipt(1);
        destination.setOther(0);
        destination.getInvoice().setId(12L);
        var verification = new DestinationInvoiceVerify();
        verification.setInvoice(destination.getInvoice());
        verification.setKhbVerified(true);
        // Old actions on zero quantities must not count toward progress.
        verification.setGeneralCargoVerified(true);
        if (complete) {
            verification.setReceiptVerified(false);
            verification.setReceiptReason("Missing receipt");
            verification.setOtherReason("Additional explanation");
        }
        destination.getInvoice().setVerify(verification);

        String html = render(desktop, destination);

        assertEquals(3, html.split("class=\"invoice-field-card", -1).length - 1);
        assertTrue(html.contains("data-field=\"khb\""));
        assertTrue(html.contains("data-field=\"receipt\""));
        assertTrue(html.contains("data-field=\"other\""));
        assertFalse(html.contains("data-field=\"generalCargo\""));
        assertTrue(html.contains("invoice-zero-reason"));
        assertTrue(html.contains("គ្រប់"));
        assertTrue(html.contains("មិនគ្រប់"));
        assertTrue(html.contains(complete ? ">3/3</span>" : ">1/3</span>"));
        assertButtonLocked(html, !complete);
    }

    @ParameterizedTest
    @CsvSource({"true", "false"})
    void positiveOtherQuantityHidesCustomReason(boolean desktop) {
        Destination destination = new Destination(); destination.setOther(1); destination.getInvoice().setId(12L);
        String html = render(desktop, destination);
        assertFalse(html.contains("invoice-zero-reason"));
        assertFalse(html.contains("data-reason-only=\"true\""));
        assertTrue(html.contains("invoice-verify-check"));
        assertTrue(html.contains(">0/1</span>"));
    }

    private void assertButtonLocked(String html, boolean locked) {
        var button = java.util.regex.Pattern.compile("<button[^>]*class=\"mark-deducted-submit[^>]*>")
                .matcher(html);
        assertTrue(button.find());
        assertEquals(locked, button.group().contains("disabled"));
    }

    private String render(boolean desktop, Destination destination) {
        var balance = CompanyTruckFuelBalance.from(50.0, BigDecimal.ZERO, BigDecimal.ZERO);
        var record = record(1L);
        record.setDestination(destination);
        var setting = new ApplicationSetting(); setting.setShowFatsAndOilMaintenance(false);
        var request = new MockHttpServletRequest(new MockServletContext());
        request.setRequestURI("/company-trucks/user-record");
        var exchange = JakartaServletWebApplication.buildApplication(request.getServletContext())
                .buildExchange(request, new MockHttpServletResponse());
        var context = new WebContext(exchange, Locale.ENGLISH, Map.of(
                "trucks", List.of(record), "fuelLoanBalances", Map.of(1L, balance),
                "truckStatuses", Map.of(), "setting", setting, "currentPage", 0, "pageSizeNumber", 20,
                "requestPathWithParams", "/company-trucks/user-record"));
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/"); resolver.setSuffix(".html"); resolver.setTemplateMode(TemplateMode.HTML);
        var engine = new SpringTemplateEngine(); engine.setTemplateResolver(resolver);
        String template = desktop ? "user-mark-desktop-view" : "user-mark-mobile-component";
        String fragment = desktop ? "desktop-view" : "mobile-view";
        return engine.process(new TemplateSpec("company-trucks/" + template,
                Set.of(fragment), TemplateMode.HTML, null), context);
    }

    private CompanyTruck record(Long id) {
        var record = new CompanyTruck(); record.setId(id); record.setDate(LocalDate.of(2026, 9, 10));
        record.setTotalOilsChange(50.0); record.setLitreQuantity(50.0); record.setMeasurement(Measurement.MODERATE);
        var truck = new Truck(); truck.setId(id); truck.setLicensePlate("TEST-" + id); record.setTruck(truck);
        return record;
    }
}
