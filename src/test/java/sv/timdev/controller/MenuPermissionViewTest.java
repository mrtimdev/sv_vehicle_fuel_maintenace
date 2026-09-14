package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
import sv.timdev.entity.Permission;
import sv.timdev.entity.User;
import sv.timdev.enums.MenuPermission;
import sv.timdev.enums.RoleType;

class MenuPermissionViewTest {
    @AfterEach void cleanup() { SecurityContextHolder.clearContext(); }

    @ParameterizedTest @ValueSource(booleans = {true, false})
    void sidebarShowsOnlyAuthorizedModulesAndHidesAnEmptyTemporaryGroup(boolean desktop) {
        for (String role : List.of("ROLE_USER", "ROLE_MANAGER", "ROLE_ADMIN")) {
            for (String permission : List.of("", "TRUCK_REVISION_ACCESS", "TEMPORARY_COMPANY_TRUCK_ACCESS", "TEMPORARY_COMPANY_SMALL_TRUCK_ACCESS")) {
                var authorities = new ArrayList<>(List.of(new SimpleGrantedAuthority(role)));
                if (!permission.isBlank()) authorities.add(new SimpleGrantedAuthority(permission));
                SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("tester", null, authorities));
                String html = render("partials/sidebar", "sidebar", new HashMap<>(Map.of("isDesktop", desktop,
                        "requestURI", "/temporary/company-trucks/import")));
                boolean admin = role.equals("ROLE_ADMIN");
                assertEquals(admin || permission.equals("TRUCK_REVISION_ACCESS"), html.contains("href=\"/truck-revisions\""));
                assertEquals(admin || permission.equals("TEMPORARY_COMPANY_TRUCK_ACCESS"), html.contains("href=\"/temporary/company-trucks\""));
                assertEquals(admin || permission.equals("TEMPORARY_COMPANY_SMALL_TRUCK_ACCESS"), html.contains("href=\"/temporary/company-small-trucks\""));
                assertEquals(admin || permission.startsWith("TEMPORARY_"), html.contains(">Temporary</h3>"));
                assertEquals(admin, html.contains("href=\"/admin/users\""));
                assertTrue(html.split("href=\"/truck-revisions\"", -1).length <= 2);
            }
        }
    }

    @ParameterizedTest @ValueSource(booleans = {true, false})
    void userFormsGroupNewPermissionsAndSelectUsingPersistentIds(boolean editing) {
        var user = new User(); user.setRole(RoleType.USER); if (editing) user.setId(7L);
        var permissions = new ArrayList<Permission>();
        for (var menu : MenuPermission.values()) {
            var permission = new Permission(); permission.setId((long) permissions.size() + 1);
            permission.setName(menu.name()); permission.setDisplayName(menu.getDisplayName()); permissions.add(permission);
        }
        var legacy = new Permission(); legacy.setId(4L); legacy.setName("COMPANY_TRUCK_VIEW"); legacy.setDisplayName("Company Trucks"); permissions.add(legacy);
        // Separate entity instances reproduce reloaded selections on the edit/error forms.
        var selected = new Permission(); selected.setId(2L); user.setPermissions(Set.of(selected));
        var model = new HashMap<String, Object>(); model.put("user", user); model.put("permissions", permissions);
        model.put("roleTypes", RoleType.values()); model.put("menuPermissionNames", Arrays.stream(MenuPermission.values()).map(Enum::name).toList());
        String html = render("admin/users/form", "content", model);
        assertTrue(html.contains(editing ? "action=\"/admin/users/edit/7\"" : "action=\"/admin/users/create\""));
        assertTrue(html.contains("<optgroup label=\"Truck Revisions and Temporary\">"));
        for (var permission : permissions) assertEquals(1, html.split(">" + permission.getDisplayName() + "</option>", -1).length - 1);
        assertTrue(html.contains("value=\"2\" selected=\"selected\">Temporary Company Trucks</option>"));
        assertFalse(html.contains("value=\"1\" selected=\"selected\""));
        assertTrue(html.contains("name=\"permissionIds\""));
        assertTrue(html.contains("/js/user-permissions.js"));
    }

    private String render(String template, String fragment, Map<String, Object> model) {
        var servlet = new MockServletContext();
        var application = new StaticWebApplicationContext(); application.setServletContext(servlet);
        application.getBeanFactory().registerSingleton("webSecurityExpressionHandler", new DefaultWebSecurityExpressionHandler());
        application.refresh(); servlet.setAttribute(WebApplicationContext.ROOT_WEB_APPLICATION_CONTEXT_ATTRIBUTE, application);
        var request = new MockHttpServletRequest(servlet); request.setRequestURI("/admin/users/create");
        request.setUserPrincipal(SecurityContextHolder.getContext().getAuthentication());
        var response = new MockHttpServletResponse();
        var exchange = JakartaServletWebApplication.buildApplication(servlet).buildExchange(request, response);
        var context = new WebContext(exchange, Locale.ENGLISH, model);
        var requestContext = new RequestContext(request, response, servlet, model);
        context.setVariable(SpringContextVariableNames.SPRING_REQUEST_CONTEXT, requestContext);
        context.setVariable(SpringContextVariableNames.THYMELEAF_REQUEST_CONTEXT, new SpringWebMvcThymeleafRequestContext(requestContext, request));
        var resolver = new ClassLoaderTemplateResolver(); resolver.setPrefix("templates/"); resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        var engine = new SpringTemplateEngine(); engine.setTemplateResolver(resolver); engine.addDialect(new SpringSecurityDialect());
        try { return engine.process(new TemplateSpec(template, Set.of(fragment), TemplateMode.HTML, null), context); }
        finally { application.close(); }
    }
}
