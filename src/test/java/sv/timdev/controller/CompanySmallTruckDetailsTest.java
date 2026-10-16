package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.server.ResponseStatusException;
import org.thymeleaf.TemplateSpec;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.thymeleaf.web.servlet.JakartaServletWebApplication;
import sv.timdev.dto.CompanyTruckFuelBalance;
import sv.timdev.entity.*;
import sv.timdev.service.*;

class CompanySmallTruckDetailsTest {
    @Test void remoteDetailsRenderReadOnlyDataAndEscapeNotesAndReasons() {
        var records = mock(CompanySmallTruckService.class); var loans = mock(FuelLoanService.class);
        var controller = new CompanySmallTruckController(null, loans, records, null, null, null, null, null, null);
        var record = new CompanySmallTruck(); record.setId(8L); record.setDate(LocalDate.of(2026, 10, 15));
        var truck = new Truck(); truck.setLicensePlate("3D-0122"); record.setTruck(truck);
        record.setNote("<script>unsafe</script>"); record.setLitreQuantity(40D);
        var invoice = new SmallTruckInvoice(); invoice.setCoke(2); invoice.setCompanySmallTruck(record); record.setSmallTruckInvoice(invoice);
        var verify = new SmallTruckInvoicesVerify(); verify.setInvoice(invoice); verify.setCokeVerified(false); verify.setCokeReason("Missing <receipt>"); invoice.setVerify(verify);
        var author = new User(); author.setUsername("reviewer"); record.setCreatedBy(author); verify.setVerifiedBy(author);
        when(records.findById(8L)).thenReturn(Optional.of(record));
        when(loans.companySmallTruckBalances(List.of(record))).thenReturn(Map.of(8L, new CompanyTruckFuelBalance(BigDecimal.TEN, BigDecimal.ZERO)));
        var model = new ExtendedModelMap(); assertEquals("company-small-trucks/details :: details", controller.details(8L, model));
        var servlet = new MockServletContext(); var request = new MockHttpServletRequest(servlet);
        var context = new WebContext(JakartaServletWebApplication.buildApplication(servlet).buildExchange(request, new MockHttpServletResponse()), Locale.ENGLISH, model);
        var resolver = new ClassLoaderTemplateResolver(); resolver.setPrefix("templates/"); resolver.setSuffix(".html");
        var engine = new SpringTemplateEngine(); engine.setTemplateResolver(resolver);
        String html = engine.process(new TemplateSpec("company-small-trucks/details", Set.of("details"), TemplateMode.HTML, null), context);
        assertTrue(html.contains("3D-0122")); assertTrue(html.contains("0 L")); assertTrue(html.contains("Coke"));
        assertTrue(html.contains("Missing &lt;receipt&gt;")); assertTrue(html.contains("&lt;script&gt;unsafe&lt;/script&gt;"));
        assertFalse(html.contains("<form")); assertFalse(html.contains("<script"));
    }
    @Test void missingRecordReturns404WithoutCalculatingBalances() {
        var records = mock(CompanySmallTruckService.class); var loans = mock(FuelLoanService.class);
        var controller = new CompanySmallTruckController(null, loans, records, null, null, null, null, null, null);
        when(records.findById(99L)).thenReturn(Optional.empty());
        var error = assertThrows(ResponseStatusException.class, () -> controller.details(99L, new ExtendedModelMap()));
        assertEquals(404, error.getStatusCode().value()); verifyNoInteractions(loans);
    }
}
