package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.thymeleaf.extras.springsecurity6.dialect.SpringSecurityDialect;
import org.springframework.format.support.DefaultFormattingConversionService;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;
import org.springframework.validation.DataBinder;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.context.support.StaticWebApplicationContext;
import org.springframework.web.servlet.support.RequestContext;
import org.thymeleaf.TemplateSpec;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.context.webmvc.SpringWebMvcThymeleafRequestContext;
import org.thymeleaf.spring6.naming.SpringContextVariableNames;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.thymeleaf.web.servlet.JakartaServletWebApplication;

import sv.timdev.dto.Status;
import sv.timdev.dto.TemporaryCompanySmallTruckRequestDTO;
import sv.timdev.entity.TemporaryCompanySmallTruck;
import sv.timdev.entity.Truck;

class TemporaryCompanySmallTruckViewTest {
    @BeforeEach void authenticateAdmin() { authenticate("ROLE_ADMIN"); }
    @AfterEach void clearAuthentication() { SecurityContextHolder.clearContext(); }

    private void authenticate(String... authorities) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("tester", null,
                java.util.Arrays.stream(authorities).filter(authority -> !authority.isBlank()).map(SimpleGrantedAuthority::new).toList()));
    }


    @Test
    void actionsDependOnPermissionsInEveryStatus() {
        var entry = new TemporaryCompanySmallTruck(); entry.setId(7L); entry.setTruck(truck());
        entry.setDate(LocalDate.of(2026, 9, 11)); entry.setMeasurement("MODERATE");
        entry.setLitreQuantity(50.0);
        var linked = new sv.timdev.entity.CompanySmallTruck(); linked.setId(8L); entry.setCompanySmallTruck(linked);
        var model = new HashMap<String, Object>(Map.of("trucks", List.of(entry), "pageSize", "20",
                "startIndex", 1, "endIndex", 1, "totalElements", 1, "currentPage", 0, "totalPages", 1));
        for (Status status : Status.values()) {
            entry.setStatus(status);
            for (String permission : List.of("", "TEMPORARY_COMPANY_SMALL_TRUCK_UPDATE", "TEMPORARY_COMPANY_SMALL_TRUCK_DELETE", "ROLE_ADMIN")) {
                authenticate("ROLE_USER", "TEMPORARY_COMPANY_SMALL_TRUCK_ACCESS", permission);
                String html = render("index", model);
                assertEquals(status == Status.DEDUCTED, html.contains("/temporary/company-small-trucks/7/company-details"));
                boolean edit = permission.equals("ROLE_ADMIN") || permission.endsWith("_UPDATE");
                boolean delete = permission.equals("ROLE_ADMIN") || permission.endsWith("_DELETE");
                assertEquals(edit, html.contains("href=\"/temporary/company-small-trucks/edit/7\""));
                assertEquals(delete, html.contains("action=\"/temporary/company-small-trucks/delete/7\""));
                assertEquals(!edit, html.contains("title=\"Edit permission is required\""));
                assertEquals(!delete, html.contains("title=\"Delete permission is required\""));
                assertTrue(html.contains("data-preserve-actions=\"true\""));
            }
        }
    }

    @Test
    void rendersListAndPaginationWithOnlyTemporaryActions() {
        var entry = new TemporaryCompanySmallTruck(); entry.setId(7L); entry.setDate(LocalDate.of(2026, 9, 11));
        entry.setDeductionDate(LocalDate.of(2026, 9, 12));
        var invoice = new sv.timdev.entity.TemporarySmallTruckInvoice(); invoice.setTemporaryCompanySmallTruck(entry); invoice.setKhb(2); entry.setInvoice(invoice);
        entry.setTruck(truck()); entry.setTotalDestination("Depot to Port"); entry.setTotalKm(100.5);
        entry.setMeasurement("Per trip"); entry.setLitreQuantity(40.2);
        entry.setTotalOilsChange(35.2); entry.setNote("<script>alert(1)</script>");
        Map<String, Object> model = new HashMap<>();
        model.put("trucks", List.of(entry)); model.put("pageSize", "20"); model.put("startIndex", 21);
        model.put("endIndex", 40); model.put("totalElements", 45); model.put("currentPage", 1);
        model.put("totalPages", 3); model.put("query", "Port"); model.put("startDate", entry.getDate());
        String html = render("index", model);
        assertTrue(html.contains("/temporary/company-small-trucks/create"));
        assertTrue(html.contains("/temporary/company-small-trucks/edit/7"));
        assertTrue(html.contains("/temporary/company-small-trucks/import"));
        assertTrue(html.contains("action=\"/temporary/company-small-trucks/delete/7\""));
        assertTrue(html.contains("method=\"post\""));
        assertTrue(html.contains("return confirm("));
        assertTrue(html.contains("bg-red-600 hover:bg-red-700 text-white"));
        assertTrue(html.contains("bg-blue-600 hover:bg-blue-700 text-white"));
        assertTrue(html.contains("border-collapse"));
        assertTrue(html.contains("<td class=\"border border-gray-300 dark:border-gray-600"));
        assertTrue(html.contains(">PENDING</span>"));
        assertTrue(html.contains("Depot to Port"));
        assertTrue(html.contains("35.20 L"));
        assertTrue(html.contains("page=2"));
        assertTrue(html.contains("query=Port"));
        assertTrue(html.contains("&lt;script&gt;"));
        assertFalse(html.contains("/company-small-trucks/status"));
        assertFalse(html.contains("reviseStatus"));

        assertFalse(html.contains("/temporary/company-small-trucks/7/company-details"));
        var linked = new sv.timdev.entity.CompanySmallTruck(); linked.setId(8L); entry.setCompanySmallTruck(linked);
        entry.setStatus(Status.DEDUCTED);
        String deducted = render("index", model);
        assertTrue(deducted.contains(">DEDUCTED</span>"));
        assertTrue(deducted.contains("/temporary/company-small-trucks/7/company-details"));
        assertTrue(deducted.contains("aria-label=\"View linked company truck record\""));
        assertTrue(deducted.contains("/temporary/company-small-trucks/edit/7"));
        assertTrue(deducted.contains("/temporary/company-small-trucks/delete/7"));
        assertEquals(0, deducted.split("aria-disabled=\"true\"", -1).length - 1);
        entry.setStatus(Status.COMPLETED);
        assertTrue(render("index", model).contains(">COMPLETED</span>"));

        entry.setTotalKm(null); entry.setTotalOilsChange(null);
        String missingNumbers = render("index", model);
        assertTrue(missingNumbers.contains(">—</td>"));
        assertFalse(missingNumbers.contains("null L"));
        assertFalse(missingNumbers.contains("null km"));

        model.put("trucks", List.of()); model.put("totalPages", 0);
        assertTrue(render("index", model).contains("No temporary company small truck entries found."));
    }

    @Test
    void rendersEditableFreeTextAndRedisplaysErrors() {
        var dto = new TemporaryCompanySmallTruckRequestDTO(); dto.setId(7L); dto.setTruckId(3L);
        dto.setDate(LocalDate.of(2026, 9, 11)); dto.setTotalDestination("Depot to Port"); dto.setMeasurement("Per trip");
        DataBinder binder = new DataBinder(dto, "truckDto");
        binder.setConversionService(new DefaultFormattingConversionService());
        binder.getBindingResult().reject("invalidEntry", "Total Fuel is required");
        Map<String, Object> model = new HashMap<>(binder.getBindingResult().getModel());
        model.put("trucks", List.of(truck()));
        model.put("statuses", Status.values()); dto.setStatus(Status.DEDUCTED);
        String html = render("form", model);
        assertTrue(html.contains("action=\"/temporary/company-small-trucks/save\""));
        assertTrue(html.contains("name=\"id\" value=\"7\""));
        assertTrue(html.contains("name=\"totalDestination\""));
        assertTrue(html.contains("value=\"Depot to Port\""));
        assertTrue(html.contains("name=\"measurement\" value=\"Per trip\""));
        assertTrue(html.contains("Total Fuel is required"));
        assertTrue(html.contains("name=\"status\""));
        assertTrue(html.contains("name=\"deductionDate\""));
        assertTrue(html.contains("name=\"khb\""));
        assertTrue(html.contains("name=\"coke\""));
        assertTrue(html.contains("name=\"fsmcg\""));
        assertTrue(html.contains("name=\"other\""));
        assertTrue(html.contains("value=\"DEDUCTED\" selected=\"selected\""));
        assertFalse(html.contains("destinationId"));
        assertFalse(html.contains("/destinations/"));
        assertFalse(html.contains("style=\"display: none;\""));
        assertFalse(html.matches("(?s).*<input[^>]*id=\"date\"[^>]*readonly.*"));
    }

    @Test
    void rendersImportWithTheSmallTruckFormat() {
        String html = render("import", Map.of());
        assertTrue(html.contains("/temporary/company-small-trucks/import/template"));
        assertTrue(html.contains("action=\"/temporary/company-small-trucks/import\""));
        assertTrue(html.contains("records from row 4"));
        assertTrue(html.contains("Destinations and measurements accept text"));
        assertFalse(html.contains("assigned to that truck"));
    }

    private Truck truck() {
        Truck truck = new Truck(); truck.setId(3L); truck.setLicensePlate("00123"); return truck;
    }

    private String render(String template, Map<String, Object> model) {
        var servletContext = new MockServletContext();
        var applicationContext = new StaticWebApplicationContext();
        applicationContext.setServletContext(servletContext);
        applicationContext.getBeanFactory().registerSingleton("webSecurityExpressionHandler", new org.springframework.security.web.access.expression.DefaultWebSecurityExpressionHandler());
        applicationContext.refresh();
        servletContext.setAttribute(WebApplicationContext.ROOT_WEB_APPLICATION_CONTEXT_ATTRIBUTE, applicationContext);
        var request = new MockHttpServletRequest(servletContext);
        request.setRequestURI("/temporary/company-small-trucks"); request.addPreferredLocale(Locale.ENGLISH);
        request.setUserPrincipal(SecurityContextHolder.getContext().getAuthentication());
        var response = new MockHttpServletResponse();
        var exchange = JakartaServletWebApplication.buildApplication(servletContext).buildExchange(request, response);
        var context = new WebContext(exchange, Locale.ENGLISH, model);
        var requestContext = new RequestContext(request, response, servletContext, model);
        context.setVariable(SpringContextVariableNames.SPRING_REQUEST_CONTEXT, requestContext);
        context.setVariable(SpringContextVariableNames.THYMELEAF_REQUEST_CONTEXT,
                new SpringWebMvcThymeleafRequestContext(requestContext, request));
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/"); resolver.setSuffix(".html"); resolver.setTemplateMode(TemplateMode.HTML);
        var engine = new SpringTemplateEngine(); engine.setTemplateResolver(resolver); engine.addDialect(new SpringSecurityDialect());
        try {
            return engine.process(new TemplateSpec("temporary/company-small-trucks/" + template,
                    Set.of("content"), TemplateMode.HTML, null), context);
        } finally {
            applicationContext.close();
        }
    }
}
