package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.core.convert.support.DefaultConversionService;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.context.support.StaticWebApplicationContext;
import org.springframework.web.servlet.support.RequestContext;
import org.thymeleaf.TemplateSpec;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.context.webmvc.SpringWebMvcThymeleafRequestContext;
import org.thymeleaf.spring6.expression.ThymeleafEvaluationContext;
import org.thymeleaf.spring6.naming.SpringContextVariableNames;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.thymeleaf.web.servlet.JakartaServletWebApplication;

import sv.timdev.config.SettingConfig;
import sv.timdev.dto.Status;
import sv.timdev.entity.Destination;
import sv.timdev.entity.DestinationSetting;
import sv.timdev.entity.Truck;

class DestinationReportViewTest {

    @Test
    void rendersStickyReportColumnsAndInvoiceFieldsOnDesktopAndMobile() {
        Map<String, Object> model = model();

        model.put("isDesktop", true);
        String desktop = render(model);
        assertTrue(desktop.contains("destination-report-table-wrap"));
        assertTrue(desktop.contains("report-col-date"));
        assertTrue(desktop.contains("report-col-truck"));
        assertTrue(desktop.contains("report-col-distance"));
        assertTrue(desktop.contains("report-col-status"));
        assertTrue(desktop.contains("General Cargo"));
        assertTrue(desktop.contains("Delivery Note"));
        assertTrue(desktop.contains(">36</td>"));

        model.put("isDesktop", false);
        String mobile = render(model);
        assertTrue(mobile.contains("Invoice / Slips"));
        assertTrue(mobile.contains("Total: 36"));
        assertTrue(mobile.contains("BL/SO"));
    }

    private Map<String, Object> model() {
        Truck truck = new Truck();
        truck.setLicensePlate("3H-1234");

        DestinationSetting setting = new DestinationSetting();
        setting.setCode("D-01");
        setting.setName("Port");
        setting.setDistance(25);

        Destination destination = new Destination();
        destination.setId(7L);
        destination.setDate(LocalDate.of(2026, 9, 18));
        destination.setCreatedAt(LocalDateTime.of(2026, 9, 18, 9, 30));
        destination.setTruck(truck);
        destination.setSetting(setting);
        destination.setStatus(Status.PENDING);
        destination.setKhb(1);
        destination.setGeneralCargo(2);
        destination.setBlSoNo(3);
        destination.setEirOut(4);
        destination.setEirIn(5);
        destination.setDeliveryNote(6);
        destination.setReceipt(7);
        destination.setOther(8);

        Map<String, Object> model = new HashMap<>();
        model.put("data", List.of(destination));
        model.put("currentPage", 0);
        model.put("totalPages", 1);
        model.put("pageSize", "20");
        model.put("pageSizeNumber", 20);
        model.put("query", "");
        model.put("showAll", false);
        model.put("sortBy", "id");
        model.put("order", "desc");
        return model;
    }

    private String render(Map<String, Object> model) {
        MockServletContext servletContext = new MockServletContext();
        StaticWebApplicationContext applicationContext = new StaticWebApplicationContext();
        applicationContext.setServletContext(servletContext);
        applicationContext.getBeanFactory().registerSingleton("setting", new SettingConfig(null));
        applicationContext.refresh();
        servletContext.setAttribute(WebApplicationContext.ROOT_WEB_APPLICATION_CONTEXT_ATTRIBUTE,
                applicationContext);

        MockHttpServletRequest request = new MockHttpServletRequest(servletContext);
        request.setRequestURI("/destinations/u/report");
        request.addPreferredLocale(Locale.ENGLISH);
        MockHttpServletResponse response = new MockHttpServletResponse();
        var exchange = JakartaServletWebApplication.buildApplication(servletContext)
                .buildExchange(request, response);
        WebContext context = new WebContext(exchange, Locale.ENGLISH, model);
        RequestContext requestContext = new RequestContext(request, response, servletContext, model);
        context.setVariable(SpringContextVariableNames.SPRING_REQUEST_CONTEXT, requestContext);
        context.setVariable(SpringContextVariableNames.THYMELEAF_REQUEST_CONTEXT,
                new SpringWebMvcThymeleafRequestContext(requestContext, request));
        context.setVariable(ThymeleafEvaluationContext.THYMELEAF_EVALUATION_CONTEXT_CONTEXT_VARIABLE_NAME,
                new ThymeleafEvaluationContext(applicationContext, new DefaultConversionService()));

        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);

        try {
            return engine.process(new TemplateSpec("destinations/index_own_records_report",
                    Set.of("content"), TemplateMode.HTML, null), context);
        } finally {
            applicationContext.close();
        }
    }
}
