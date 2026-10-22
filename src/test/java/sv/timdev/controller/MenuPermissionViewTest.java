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
                boolean admin = false;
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
        assertTrue(html.contains("<optgroup label=\"Module access permissions\">"));
        for (var permission : permissions) assertEquals(1, html.split(">" + permission.getDisplayName() + "</option>", -1).length - 1);
        assertTrue(html.contains("value=\"2\" selected=\"selected\">" + permissions.get(1).getDisplayName() + "</option>"));
        assertFalse(html.contains("value=\"1\" selected=\"selected\""));
        assertTrue(html.contains("name=\"permissionIds\""));
        assertTrue(html.contains("/js/user-permissions.js"));
        assertTrue(html.contains("id=\"permission-source\""));
        assertTrue(html.contains("Load permissions"));
        assertTrue(html.contains("Undo load"));
    }


    @org.junit.jupiter.api.Test
    void destinationSettingsLabelUsesExistingTranslation() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("settings",null,List.of(new SimpleGrantedAuthority("DESTINATION_SETTINGS"))));
        String html=render("partials/sidebar","sidebar",new HashMap<>(Map.of("requestURI","/destination-settings")));
        assertTrue(html.contains("Destination Settings"));assertFalse(html.contains("??destination"));
    }
    @org.junit.jupiter.api.Test
    void destinationReportRendersOnlyAnAjaxShellWithAllInvoiceColumns() {
        String html=render("destinations/user-report","content",new HashMap<>());
        assertTrue(html.contains("<tbody id=\"dr-body\"></tbody>"));
        assertTrue(html.contains("id=\"dr-skeleton\""));assertTrue(html.contains("id=\"dr-more\""));
        assertTrue(html.contains("id=\"dr-table-loading\""));
        assertTrue(html.contains("Loading destinations"));assertTrue(html.contains("/js/destination-user-report.js"));
        for(String field:List.of("KHB","General Cargo","BL/SO No.","EIR Out","EIR In","Delivery Note","Receipt","Other","Total")) assertTrue(html.contains(field));
        assertFalse(html.contains("password"));
    }

    @org.junit.jupiter.api.Test
    void destinationUserSeesAjaxReportWithoutAdministrativeReportLinks() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("destination",null,List.of(new SimpleGrantedAuthority("ROLE_USER"),new SimpleGrantedAuthority("DESTINATION_VIEW"))));
        String html=render("partials/sidebar","sidebar",new HashMap<>(Map.of("isDesktop",true,"requestURI","/destinations/user-report")));
        assertTrue(html.contains("href=\"/destinations/user-report\""));assertFalse(html.contains("href=\"/destinations/u/report\""));
        assertFalse(html.contains("href=\"/admin/users\""));
    }

    @org.junit.jupiter.api.Test
    void sayrenMenusIncludeReportsWithoutIndexOrAdministrativeMenus() {
        var authorities=List.of("ROLE_USER","COMPANY_TRUCK_VIEW","FUEL_REQUEST_VIEW","SUB_TRUCK_Fill").stream().map(SimpleGrantedAuthority::new).toList();
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("sayren",null,authorities));
        String html=render("partials/sidebar","sidebar",new HashMap<>(Map.of("isDesktop",true,"requestURI","/fuel-shifts/history","fuelShiftMenuAccess",true)));
        for(String path:List.of("/fuel-shifts/history","/company-trucks/user-record","/company-small-trucks/user-record","/sub-trucks/user-record","/fuel-requests/user-record"))
            assertTrue(html.contains("href=\""+path+"\""),path);
        assertFalse(html.contains("href=\"/admin/users\""));
        assertFalse(html.contains("href=\"/settings\""));
        assertTrue(html.contains("Fuel Shift Reports"));
        assertFalse(html.contains("href=\"/fuel-shifts\""));
        assertEquals(1, html.split("href=\"/fuel-shifts/history\"", -1).length - 1);
    }
    @org.junit.jupiter.api.Test
    void companyTruckPermissionAloneDoesNotExposeShiftMenusWithoutSavedSetup() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("saytin",null,List.of(new SimpleGrantedAuthority("ROLE_USER"),new SimpleGrantedAuthority("COMPANY_TRUCK_VIEW"))));
        String html=render("partials/sidebar","sidebar",new HashMap<>(Map.of("isDesktop",true,"requestURI","/fuel-shifts","fuelShiftMenuAccess",false)));
        assertFalse(html.contains("href=\"/fuel-shifts\""));assertFalse(html.contains("href=\"/fuel-shifts/history\""));
        assertTrue(html.contains("href=\"/company-trucks/user-record\""));
    }
    @org.junit.jupiter.api.Test
    void shiftMenusAreAbsentWithoutCompanyTruckPermission() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("tester",null,List.of(new SimpleGrantedAuthority("ROLE_USER"),new SimpleGrantedAuthority("SUB_TRUCK_Fill"))));
        String html=render("partials/sidebar","sidebar",new HashMap<>(Map.of("isDesktop",true,"requestURI","/sub-trucks/user-record")));
        assertFalse(html.contains("href=\"/fuel-shifts\""));assertFalse(html.contains("href=\"/fuel-shifts/history\""));
    }
    @org.junit.jupiter.api.Test
    void supervisorsHaveOneReportsLinkAndNoIndexLink() {
        for (String role : List.of("ROLE_ADMIN", "ROLE_MANAGER")) {
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("supervisor", null, List.of(new SimpleGrantedAuthority(role),new SimpleGrantedAuthority(role.equals("ROLE_ADMIN") ? "FUEL_SHIFT_MANAGE" : "COMPANY_TRUCK_VIEW"))));
            String path = role.equals("ROLE_ADMIN") ? "/admin/fuel-shifts/reports" : "/fuel-shifts/history";
            String html = render("partials/sidebar", "sidebar", new HashMap<>(Map.of("isDesktop", true, "requestURI", path, "fuelShiftMenuAccess", true)));
            assertFalse(html.contains("href=\"/fuel-shifts\""));
            assertEquals(1, html.split("href=\"" + path + "\"", -1).length - 1);
            String other = role.equals("ROLE_ADMIN") ? "/fuel-shifts/history" : "/admin/fuel-shifts/reports";
            assertFalse(html.contains("href=\"" + other + "\""));
        }
    }
    @org.junit.jupiter.api.Test
    void adminReportsStayActiveOnAdminAndLegacyShiftDetails() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("admin", null, List.of(new SimpleGrantedAuthority("FUEL_SHIFT_MANAGE"))));
        for (String uri : List.of("/admin/fuel-shifts/reports/7")) {
            String html = render("partials/sidebar", "sidebar", new HashMap<>(Map.of("isDesktop", true, "requestURI", uri, "fuelShiftMenuAccess", true)));
            int start = html.indexOf("<a href=\"/admin/fuel-shifts/reports\"");
            String link = html.substring(start, html.indexOf("</a>", start));
            assertTrue(link.contains("active-menu"), uri);
        }
    }
    private String render(String template, String fragment, Map<String, Object> model) {
        var servlet = new MockServletContext();
        var application = new StaticWebApplicationContext(); application.setServletContext(servlet);
        application.getBeanFactory().registerSingleton("webSecurityExpressionHandler", new DefaultWebSecurityExpressionHandler());
        application.getBeanFactory().registerSingleton("menuAccess",new sv.timdev.service.MenuAccessService());
        application.refresh(); servlet.setAttribute(WebApplicationContext.ROOT_WEB_APPLICATION_CONTEXT_ATTRIBUTE, application);
        var request = new MockHttpServletRequest(servlet); request.setRequestURI("/admin/users/create");
        request.setUserPrincipal(SecurityContextHolder.getContext().getAuthentication());
        var response = new MockHttpServletResponse();
        var exchange = JakartaServletWebApplication.buildApplication(servlet).buildExchange(request, response);
        var context = new WebContext(exchange, Locale.ENGLISH, model);
        context.setVariable(org.thymeleaf.spring6.expression.ThymeleafEvaluationContext.THYMELEAF_EVALUATION_CONTEXT_CONTEXT_VARIABLE_NAME,
                new org.thymeleaf.spring6.expression.ThymeleafEvaluationContext(application,null));
        var requestContext = new RequestContext(request, response, servlet, model);
        context.setVariable(SpringContextVariableNames.SPRING_REQUEST_CONTEXT, requestContext);
        context.setVariable(SpringContextVariableNames.THYMELEAF_REQUEST_CONTEXT, new SpringWebMvcThymeleafRequestContext(requestContext, request));
        var resolver = new ClassLoaderTemplateResolver(); resolver.setPrefix("templates/"); resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        var engine = new SpringTemplateEngine(); engine.setTemplateResolver(resolver); engine.addDialect(new SpringSecurityDialect());engine.setTemplateEngineMessageSource(new sv.timdev.config.WebConfig().messageSource());
        try { return engine.process(new TemplateSpec(template, Set.of(fragment), TemplateMode.HTML, null), context); }
        finally { application.close(); }
    }
}
