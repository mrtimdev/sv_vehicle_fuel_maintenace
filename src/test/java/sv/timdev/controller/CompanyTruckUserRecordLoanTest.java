package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.data.domain.PageImpl;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;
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
import sv.timdev.entity.Truck;
import sv.timdev.service.CompanyTruckService;
import sv.timdev.service.FuelLoanService;
import sv.timdev.service.TruckMaintenanceStatusService;

class CompanyTruckUserRecordLoanTest {
    @ParameterizedTest
    @CsvSource({"false, false", "true, false", "false, true", "true, true"})
    void providesBalancesForDisplayedRecordsOnPagedAllAndEmptyResults(boolean showAll, boolean empty) throws Exception {
        var service = mock(CompanyTruckService.class);
        var loans = mock(FuelLoanService.class);
        var maintenance = mock(TruckMaintenanceStatusService.class);
        var controller = new CompanyTruckController(null, service, null, null, null, null, null, maintenance, loans,org.mockito.Mockito.mock(sv.timdev.service.TruckMaintenanceOperationGate.class));
        var first = record(1L);
        var second = record(2L);
        List<CompanyTruck> all = empty ? List.of() : List.of(first, second);
        List<CompanyTruck> page = empty ? List.of() : List.of(first);
        List<CompanyTruck> displayed = showAll ? all : page;
        when(service.findByFilterQueriesListAndSortAndStatus(any(), any(), any(), any(), eq(Status.PENDING)))
                .thenReturn(all);
        when(service.findByFilterQueriesPageAndStatus(any(), any(), any(), any(), eq(Status.PENDING)))
                .thenReturn(new PageImpl<>(page));
        Map<Long, CompanyTruckFuelBalance> balances = new java.util.HashMap<>();
        displayed.forEach(record -> balances.put(record.getId(),
                CompanyTruckFuelBalance.from(50.0, new BigDecimal("20"), new BigDecimal("20"))));
        when(loans.companyTruckBalances(displayed)).thenReturn(balances);
        var model = new ExtendedModelMap();

        Object view = controller.companyTrucksForUser(model, 0, "20", showAll, null, null, null, null, null,
                new MockHttpServletResponse(), new RedirectAttributesModelMap());

        assertEquals("company-trucks/trucks_for_users_mark", view);
        assertEquals(displayed, model.getAttribute("trucks"));
        assertSame(balances, model.getAttribute("fuelLoanBalances"));
        verify(loans).companyTruckBalances(displayed);
        verifyNoMoreInteractions(loans);
    }

    @ParameterizedTest
    @CsvSource({
            "true, 0, 0, 0 L, 50 L, false", "false, 0, 0, 0 L, 50 L, false",
            "true, 20, 20, 20 L, 30 L, false", "false, 20, 20, 20 L, 30 L, false",
            "true, 50, 50, 50 L, 0 L, true", "false, 50, 50, 50 L, 0 L, true",
            "true, 60, 60, 60 L, 0 L, true", "false, 60, 60, 60 L, 0 L, true"
    })
    void rendersLoanAndRemainingFuelOnDesktopAndMobile(boolean desktop, String loan, String used,
            String expectedLoan, String expectedRemaining, boolean depleted) {
        var balance = CompanyTruckFuelBalance.from(50.0, new BigDecimal(loan), new BigDecimal(used));
        var setting = new ApplicationSetting(); setting.setShowFatsAndOilMaintenance(false);
        var request = new MockHttpServletRequest(new MockServletContext());
        request.setRequestURI("/company-trucks/user-record");
        var exchange = JakartaServletWebApplication.buildApplication(request.getServletContext())
                .buildExchange(request, new MockHttpServletResponse());
        var context = new WebContext(exchange, Locale.ENGLISH, Map.of(
                "trucks", List.of(record(1L)), "fuelLoanBalances", Map.of(1L, balance),
                "truckStatuses", Map.of(), "setting", setting, "currentPage", 0, "pageSizeNumber", 20,
                "requestPathWithParams", "/company-trucks/user-record"));
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/"); resolver.setSuffix(".html"); resolver.setTemplateMode(TemplateMode.HTML);
        var engine = new SpringTemplateEngine(); engine.setTemplateResolver(resolver);
        String template = desktop ? "user-mark-desktop-view" : "user-mark-mobile-component";
        String fragment = desktop ? "desktop-view" : "mobile-view";

        String html = engine.process(new TemplateSpec("company-trucks/" + template,
                Set.of(fragment), TemplateMode.HTML, null), context);

        assertTrue(html.contains("ប្រេងខ្ចី (Loan)"));
        String tag = desktop ? "td" : "p";
        assertTrue(html.contains(">" + expectedLoan + "</" + tag + ">"));
        assertTrue(html.contains(">" + expectedRemaining + "</" + tag + ">"));
        assertEquals(depleted, html.contains("fuel-loan-danger"));
        assertEquals(!depleted, html.contains("/company-trucks/status/update"));
        assertEquals(!depleted, html.contains("backUrl=/company-trucks/user-record"));
        assertEquals(depleted, html.matches("(?s).*<button\\b[^>]*\\sdisabled(?:\\s|=|>).*"));
        assertEquals(depleted, html.contains("aria-disabled=\"true\""));
    }

    private CompanyTruck record(Long id) {
        var record = new CompanyTruck(); record.setId(id); record.setDate(LocalDate.of(2026, 9, 10));
        record.setTotalOilsChange(50.0); record.setLitreQuantity(50.0); record.setMeasurement(Measurement.MODERATE);
        var truck = new Truck(); truck.setId(id); truck.setLicensePlate("TEST-" + id); record.setTruck(truck);
        return record;
    }
}
