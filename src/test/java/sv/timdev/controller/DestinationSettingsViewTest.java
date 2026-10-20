package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.access.expression.DefaultWebSecurityExpressionHandler;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.context.support.StaticWebApplicationContext;
import org.springframework.web.servlet.support.RequestContext;
import org.thymeleaf.TemplateSpec;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.extras.springsecurity6.dialect.SpringSecurityDialect;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.context.webmvc.SpringWebMvcThymeleafRequestContext;
import org.thymeleaf.spring6.naming.SpringContextVariableNames;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.thymeleaf.web.servlet.JakartaServletWebApplication;
import sv.timdev.entity.DestinationSetting;

class DestinationSettingsViewTest {
    @ParameterizedTest
    @CsvSource({"desktop-view, 0, 25, 1, 10", "desktop-view, 10, 25, 11, 20", "mobile-component, 24, 25, 21, 25", "mobile-component, 0, 1, 1, 1"})
    void rendersNumberedPaginationAndPreservesSearchAndSort(String view, int page, int total, int first, int last) {
        var item = new DestinationSetting(); item.setId(1L); item.setCode("D-1"); item.setName("Depot"); item.setDistance(125D);
        var model = new HashMap<String, Object>(); model.put("data", List.of(item)); model.put("search", "Depot");
        model.put("sortBy", "distance"); model.put("order", "asc"); model.put("pageSize", "20"); model.put("pageSizeNumber", 20);
        model.put("currentPage", page); model.put("totalPages", total); model.put("totalElements", 500L); model.put("startIndex", 1); model.put("endIndex", 20);
        String html = render(view, model);
        assertTrue(html.contains("ds-action-edit")); assertTrue(html.contains("ds-action-delete"));
        if (total > 1) {
            assertTrue(html.contains("search=Depot")); assertTrue(html.contains("sortBy=distance")); assertTrue(html.contains("size=20"));
            assertTrue(html.contains("aria-current=\"page\""));
            for (int i = first; i <= last; i++) assertTrue(html.contains(">" + i + "</a>"));
            assertTrue(html.contains("Prev")); assertTrue(html.contains("Next"));
            assertTrue(html.contains("…"));
        } else assertFalse(html.contains("aria-label=\"Destination settings pages\""));
        if (view.equals("desktop-view")) {
            assertTrue(html.contains("class=\"ds-table\"")); assertTrue(html.contains("ds-table-scroll"));
            assertEquals(2, html.split("class=\"ds-distance", -1).length - 1);
            assertEquals(2, html.split("class=\"ds-actions", -1).length - 1);
        }
    }

    @org.junit.jupiter.api.Test
    void detailsButtonRequiresPermissionAndActionsHaveIcons() {
        var item = new DestinationSetting(); item.setId(7L); item.setCode("D-5514");
        var model = new HashMap<String,Object>(); model.put("item",item);
        String hidden = render("actions",model);
        assertFalse(hidden.contains("/ajax/details/7"));
        assertTrue(hidden.contains("<svg"));
        String allowed = render("actions",model,true);
        assertTrue(allowed.contains("/ajax/details/7"));
        assertTrue(allowed.contains("ds-action-details"));
    }

    @org.junit.jupiter.api.Test
    void detailsRenderAuditFieldsAndEscapeDestinationContent() {
        var item = new DestinationSetting(); item.setCode("D-5514"); item.setName("<script>alert(1)</script>"); item.setDistance(25);
        var user = new sv.timdev.entity.User(); user.setFirstName("Say"); user.setLastName("Ren"); user.setUsername("sayren");
        item.setCreatedBy(user); item.setCreatedAt(java.time.LocalDateTime.of(2026,10,20,15,30));
        var model = new HashMap<String,Object>(); model.put("item",item);
        String html = render("details",model);
        assertTrue(html.contains("Say Ren")); assertTrue(html.contains("@sayren"));
        assertTrue(html.contains("03:30 PM")); assertTrue(html.contains("25 km"));
        assertTrue(html.contains("&lt;script&gt;")); assertFalse(html.contains("<script>alert"));
    }

    private String render(String view, Map<String,Object> model) { return render(view,model,false); }
    private String render(String view, Map<String, Object> model, boolean details) {
        var authorities = new ArrayList<SimpleGrantedAuthority>();
        authorities.add(new SimpleGrantedAuthority("DESTINATION_SETTINGS_UPDATE"));
        authorities.add(new SimpleGrantedAuthority("DESTINATION_SETTINGS_DELETE"));
        if (details) authorities.add(new SimpleGrantedAuthority("DESTINATION_SETTINGS_VIEW_DETAILS"));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("tester", null,authorities));
        var servlet = new MockServletContext(); var app = new StaticWebApplicationContext(); app.setServletContext(servlet);
        app.getBeanFactory().registerSingleton("webSecurityExpressionHandler", new DefaultWebSecurityExpressionHandler()); app.refresh();
        servlet.setAttribute(WebApplicationContext.ROOT_WEB_APPLICATION_CONTEXT_ATTRIBUTE, app);
        var request = new MockHttpServletRequest(servlet); request.setRequestURI("/destination-settings");
        request.setUserPrincipal(SecurityContextHolder.getContext().getAuthentication()); var response = new MockHttpServletResponse();
        var context = new WebContext(JakartaServletWebApplication.buildApplication(servlet).buildExchange(request, response), Locale.ENGLISH, model);
        var requestContext = new RequestContext(request, response, servlet, model);
        context.setVariable(SpringContextVariableNames.SPRING_REQUEST_CONTEXT, requestContext);
        context.setVariable(SpringContextVariableNames.THYMELEAF_REQUEST_CONTEXT, new SpringWebMvcThymeleafRequestContext(requestContext, request));
        var resolver = new ClassLoaderTemplateResolver(); resolver.setPrefix("templates/"); resolver.setSuffix(".html");
        var engine = new SpringTemplateEngine(); engine.setTemplateResolver(resolver); engine.addDialect(new SpringSecurityDialect());
        try {
            return engine.process(new TemplateSpec("destination-settings/" + view, Set.of(view.equals("desktop-view") ? "desktop-view" : view.equals("mobile-component") ? "mobile-view" : view.equals("actions") ? "buttons" : "details"), TemplateMode.HTML, null), context);
        } finally { app.close(); SecurityContextHolder.clearContext(); }
    }
}
