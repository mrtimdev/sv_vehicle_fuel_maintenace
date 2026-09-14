package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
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

import sv.timdev.dto.Measurement;
import sv.timdev.dto.Status;
import sv.timdev.dto.TemporaryCompanyTruckRequestDTO;
import sv.timdev.entity.DestinationSetting;
import sv.timdev.entity.TemporaryCompanyTruck;
import sv.timdev.entity.Truck;

class TemporaryCompanyTruckViewTest {
    @Test
    void rendersListAndPaginationWithOnlyTemporaryActions() {
        var entry = new TemporaryCompanyTruck(); entry.setId(7L); entry.setDate(LocalDate.of(2026, 9, 11));
        entry.setTruck(truck()); entry.setTotalDestination("Depot to Port"); entry.setTotalKm(100.5);
        entry.setAverage(0.4); entry.setMeasurement(Measurement.MODERATE); entry.setLitreQuantity(40.2);
        entry.setTotalOilsChange(35.2); entry.setOtherOils("-5"); entry.setNote("<script>alert(1)</script>");
        Map<String, Object> model = new HashMap<>();
        model.put("trucks", List.of(entry)); model.put("pageSize", "20"); model.put("startIndex", 21);
        model.put("endIndex", 40); model.put("totalElements", 45); model.put("currentPage", 1);
        model.put("totalPages", 3); model.put("query", "Port"); model.put("startDate", entry.getDate());
        String html = render("index", model);
        assertTrue(html.contains("/temporary/company-trucks/create"));
        assertTrue(html.contains("/temporary/company-trucks/edit/7"));
        assertTrue(html.contains("/temporary/company-trucks/import"));
        assertTrue(html.contains("action=\"/temporary/company-trucks/delete/7\""));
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
        assertFalse(html.contains("/company-trucks/status"));
        assertFalse(html.contains("reviseStatus"));

        entry.setStatus(Status.DEDUCTED);
        assertTrue(render("index", model).contains(">DEDUCTED</span>"));
        entry.setStatus(Status.COMPLETED);
        assertTrue(render("index", model).contains(">COMPLETED</span>"));

        entry.setTotalKm(null); entry.setAverage(null); entry.setTotalOilsChange(null);
        String missingNumbers = render("index", model);
        assertTrue(missingNumbers.contains(">—</td>"));
        assertFalse(missingNumbers.contains("null L"));
        assertFalse(missingNumbers.contains("null km"));

        model.put("trucks", List.of()); model.put("totalPages", 0);
        assertTrue(render("index", model).contains("No temporary company truck entries found."));
    }

    @Test
    void rendersEditableDateTruckAndSettingSelectionAndRedisplaysErrors() {
        var dto = new TemporaryCompanyTruckRequestDTO(); dto.setId(7L); dto.setTruckId(3L);
        dto.setDate(LocalDate.of(2026, 9, 11)); dto.setTotalDestination("Depot to Port"); dto.setMeasurementId(4L);
        var setting = new DestinationSetting(); setting.setCode("D-1"); setting.setName("Depot to Port"); setting.setDistance(100.5);
        DataBinder binder = new DataBinder(dto, "truckDto");
        binder.setConversionService(new DefaultFormattingConversionService());
        binder.getBindingResult().reject("invalidEntry", "Destination setting not found");
        Map<String, Object> model = new HashMap<>(binder.getBindingResult().getModel());
        model.put("trucks", List.of(truck())); model.put("destinationSettings", List.of(setting));
        model.put("statuses", Status.values()); dto.setStatus(Status.DEDUCTED);
        String html = render("form", model);
        assertTrue(html.contains("action=\"/temporary/company-trucks/save\""));
        assertTrue(html.contains("name=\"id\" value=\"7\""));
        assertTrue(html.contains("name=\"totalDestination\""));
        assertTrue(html.contains("value=\"Depot to Port\""));
        assertTrue(html.contains("data-distance=\"100.5\""));
        assertTrue(html.contains("data-selected=\"4\""));
        assertTrue(html.contains("Destination setting not found"));
        assertTrue(html.contains("name=\"status\""));
        assertTrue(html.contains("value=\"DEDUCTED\" selected=\"selected\""));
        assertFalse(html.contains("destinationId"));
        assertFalse(html.contains("/destinations/"));
        assertFalse(html.contains("style=\"display: none;\""));
        assertFalse(html.matches("(?s).*<input[^>]*id=\"date\"[^>]*readonly.*"));
    }

    @Test
    void rendersImportWithTemporaryTemplateAndSettingInstructions() {
        String html = render("import", Map.of());
        assertTrue(html.contains("/temporary/company-trucks/import/template"));
        assertTrue(html.contains("action=\"/temporary/company-trucks/import\""));
        assertTrue(html.contains("a destination name or code from Destination Settings"));
        assertFalse(html.contains("assigned to that truck"));
    }

    private Truck truck() {
        Truck truck = new Truck(); truck.setId(3L); truck.setLicensePlate("00123"); return truck;
    }

    private String render(String template, Map<String, Object> model) {
        var servletContext = new MockServletContext();
        var applicationContext = new StaticWebApplicationContext();
        applicationContext.setServletContext(servletContext); applicationContext.refresh();
        servletContext.setAttribute(WebApplicationContext.ROOT_WEB_APPLICATION_CONTEXT_ATTRIBUTE, applicationContext);
        var request = new MockHttpServletRequest(servletContext);
        request.setRequestURI("/temporary/company-trucks"); request.addPreferredLocale(Locale.ENGLISH);
        var response = new MockHttpServletResponse();
        var exchange = JakartaServletWebApplication.buildApplication(servletContext).buildExchange(request, response);
        var context = new WebContext(exchange, Locale.ENGLISH, model);
        var requestContext = new RequestContext(request, response, servletContext, model);
        context.setVariable(SpringContextVariableNames.SPRING_REQUEST_CONTEXT, requestContext);
        context.setVariable(SpringContextVariableNames.THYMELEAF_REQUEST_CONTEXT,
                new SpringWebMvcThymeleafRequestContext(requestContext, request));
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/"); resolver.setSuffix(".html"); resolver.setTemplateMode(TemplateMode.HTML);
        var engine = new SpringTemplateEngine(); engine.setTemplateResolver(resolver);
        try {
            return engine.process(new TemplateSpec("temporary/company-trucks/" + template,
                    Set.of("content"), TemplateMode.HTML, null), context);
        } finally {
            applicationContext.close();
        }
    }
}
