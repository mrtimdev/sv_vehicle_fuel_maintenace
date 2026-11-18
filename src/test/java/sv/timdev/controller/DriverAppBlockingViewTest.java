package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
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

class DriverAppBlockingViewTest {
 @org.junit.jupiter.api.Test void rendersListFormAndHistoryWithEscapedReasons() {
  var record=new sv.timdev.entity.DriverAppBlocking();record.setId(1L);record.setVersion(0L);
  var truck=new sv.timdev.entity.Truck();truck.setId(4L);truck.setLicensePlate("TEST-4");record.setTruck(truck);
  record.setDate(java.time.LocalDate.of(2026,11,18));record.setReason("<script>alert(1)</script>");
  record.setCreatedAt(java.time.LocalDateTime.of(2026,11,18,9,30));record.setUpdatedAt(record.getCreatedAt());
  var model=new HashMap<String,Object>();model.put("records",new org.springframework.data.domain.PageImpl<>(List.of(record)));model.put("q","");model.put("size","25");model.put("pageNumbers",List.of(0));
  String list=render("driver-app-blocking/index","content",model);
  assertTrue(list.contains("TEST-4"));assertTrue(list.contains("BLOCKED"));assertTrue(list.contains("&lt;script&gt;"));assertTrue(list.contains("data-driver-details"));
  assertTrue(list.contains("pagination numbered-pagination"));assertTrue(list.contains("aria-current=\"page\""));assertTrue(list.contains("value=\"all\""));
  assertTrue(list.contains("Change Status"));assertTrue(list.contains("data-driver-edit"));assertTrue(list.contains("data-driver-delete"));assertTrue(list.contains("Blocked"));
  assertTrue(list.contains("data-driver-new"));assertTrue(list.contains("/driver-app-blocking/new-modal"));
  model.put("date",record.getDate());model.put("selectedTruck",truck);
  String form=render("driver-app-blocking/form","content",model);
  assertTrue(form.contains("maintenance-date flatpickr-input"));assertFalse(form.contains("type=\"date\""));
  assertTrue(form.contains("id=\"driver-truck\""));assertTrue(form.contains("name=\"reason\""));assertTrue(form.contains("/driver-app-blocking/trucks"));
  model.put("modal",true);
  String modal=render("driver-app-blocking/form","form",model);
  assertTrue(modal.contains("action=\"/driver-app-blocking/create/ajax\""));
  assertTrue(modal.contains("data-driver-close"));assertTrue(modal.contains("data-driver-error"));
  assertFalse(modal.contains("Back to records"));assertFalse(modal.contains("<html"));
  var event=new sv.timdev.entity.DriverAppStatusHistory();event.setToStatus(sv.timdev.enums.DriverAppStatus.BLOCKED);event.setReason(record.getReason());event.setChangedBy("operator");event.setChangedAt(record.getCreatedAt());
  model.put("record",record);model.put("history",new org.springframework.data.domain.PageImpl<>(List.of(event)));
  String edit=render("driver-app-blocking/form","form",model);
  assertTrue(edit.contains("/driver-app-blocking/1/edit"));assertTrue(edit.contains("name=\"version\" value=\"0\""));
  assertFalse(edit.contains("id=\"driver-truck\""));assertTrue(edit.contains("TEST-4"));
  String details=render("driver-app-blocking/details","details",model);
  assertTrue(details.contains("Created"));assertTrue(details.contains("operator"));assertTrue(details.contains("value=\"OPENED\""));assertTrue(details.contains("name=\"version\" value=\"0\""));assertTrue(details.contains("&lt;script&gt;"));
 }
 @org.junit.jupiter.api.Test void dedicatedMenuPermissionControlsDirectAccessAndSidebar() {
  var menu=new sv.timdev.service.MenuAccessService();
  var allowed=new UsernamePasswordAuthenticationToken("operator",null,List.of(new SimpleGrantedAuthority("DRIVER_APP_BLOCKING_MANAGE")));
  var denied=new UsernamePasswordAuthenticationToken("operator",null,List.of(new SimpleGrantedAuthority("TRUCK_MAINTENANCE_MANAGE")));
  for(String path:List.of("/driver-app-blocking","/driver-app-blocking/new","/driver-app-blocking/trucks","/driver-app-blocking/1/status","/driver-app-blocking/1/details")) {
   assertTrue(menu.allowed(allowed,path));assertFalse(menu.allowed(denied,path));
  }
  assertTrue(menu.groups(allowed).get("Maintenance").stream().anyMatch(i->i.url().equals("/driver-app-blocking")));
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
        var context = new WebContext(exchange, (Locale)model.getOrDefault("testLocale",Locale.ENGLISH), model);
        var requestContext = new RequestContext(request, response, servlet, model);
        context.setVariable(SpringContextVariableNames.SPRING_REQUEST_CONTEXT, requestContext);
        context.setVariable(SpringContextVariableNames.THYMELEAF_REQUEST_CONTEXT, new SpringWebMvcThymeleafRequestContext(requestContext, request));
        var resolver = new ClassLoaderTemplateResolver(); resolver.setPrefix("templates/"); resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        var engine = new SpringTemplateEngine(); engine.setTemplateResolver(resolver); engine.addDialect(new SpringSecurityDialect());engine.setTemplateEngineMessageSource(new sv.timdev.config.WebConfig().messageSource());
        try {
            String html=engine.process(new TemplateSpec(template, Set.of(fragment), TemplateMode.HTML, null), context);
            return html;
        }
        finally { application.close(); }
    }
}
