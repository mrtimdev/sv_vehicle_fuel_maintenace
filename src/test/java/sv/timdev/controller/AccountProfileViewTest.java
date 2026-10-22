package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;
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
import sv.timdev.dto.AccountProfileForm;

class AccountProfileViewTest {
    @Test void profileShowsOptionalPasswordFieldsAndEscapesUserContentWithoutPrivilegeFields() throws Exception {
        var form=new AccountProfileForm();form.setUsername("sample");form.setFirstName("Name <script>");form.setEmail("sample@example.com");
        var model=new HashMap<String,Object>();model.put("profile",form);model.put("hasAvatar",false);model.put("avatarVersion",1);
        var servlet=new MockServletContext();var application=new StaticWebApplicationContext();application.setServletContext(servlet);application.refresh();servlet.setAttribute(WebApplicationContext.ROOT_WEB_APPLICATION_CONTEXT_ATTRIBUTE,application);
        try {
            var request=new MockHttpServletRequest(servlet);request.setRequestURI("/account");var response=new MockHttpServletResponse();
            var context=new WebContext(JakartaServletWebApplication.buildApplication(servlet).buildExchange(request,response),Locale.ENGLISH,model);
            var spring=new RequestContext(request,response,servlet,model);
            context.setVariable(SpringContextVariableNames.SPRING_REQUEST_CONTEXT,spring);
            context.setVariable(SpringContextVariableNames.THYMELEAF_REQUEST_CONTEXT,new SpringWebMvcThymeleafRequestContext(spring,request));
            context.setVariable(ThymeleafEvaluationContext.THYMELEAF_EVALUATION_CONTEXT_CONTEXT_VARIABLE_NAME,new ThymeleafEvaluationContext(application,null));
            var resolver=new ClassLoaderTemplateResolver();resolver.setPrefix("templates/");resolver.setSuffix(".html");var engine=new SpringTemplateEngine();engine.setTemplateResolver(resolver);
            String html=engine.process(new TemplateSpec("account/profile",Set.of("content"),TemplateMode.HTML,null),context);
            assertTrue(html.contains("Name &lt;script&gt;"));assertTrue(html.contains("multipart/form-data"));assertTrue(html.contains("name=\"currentPassword\""));assertTrue(html.contains("name=\"newPassword\""));assertTrue(html.contains("name=\"confirmPassword\""));assertFalse(html.contains("name=\"role\""));assertFalse(html.contains("name=\"active\""));assertFalse(html.contains("permissionIds"));
        } finally {application.close();}
    }
}
