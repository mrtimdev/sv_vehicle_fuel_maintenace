package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.*;
import org.springframework.mock.web.*;
import org.thymeleaf.*;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.thymeleaf.web.servlet.JakartaServletWebApplication;
import sv.timdev.service.UserAdministrationService.*;
import sv.timdev.enums.RoleType;

class UserAdministrationViewTest {
    private String render(String template, String fragment, Map<String,Object> model) {
        var servlet=new MockServletContext(); var request=new MockHttpServletRequest(servlet); request.setRequestURI("/admin/users");
        var context=new WebContext(JakartaServletWebApplication.buildApplication(servlet).buildExchange(request,new MockHttpServletResponse()),Locale.ENGLISH,model);
        var resolver=new ClassLoaderTemplateResolver(); resolver.setPrefix("templates/"); resolver.setSuffix(".html");
        var engine=new SpringTemplateEngine(); engine.setTemplateResolver(resolver);
        return engine.process(new TemplateSpec(template,Set.of(fragment),TemplateMode.HTML,null),context);
    }
    private UserRow row() { return new UserRow(7L,"Sok <script>Chan</script>","sok","sok@example.com","0123456",RoleType.USER,true,"LEVEL_1",2,List.of(new PermissionOption(1L,"COMPANY_TRUCK_CREATE","Create <trucks>",true),new PermissionOption(2L,"COMPANY_TRUCK_VIEW","View trucks",true))); }
    private Map<String,Object> model(int page, long total) {
        var model=new HashMap<String,Object>(); var users=total==0 ? List.<UserRow>of() : List.of(row());
        var result=new PageImpl<>(users,PageRequest.of(page,20),total);
        model.put("users",users); model.put("userPage",result); model.put("roleTypes",RoleType.values());
        model.put("query","Sok & Chan"); model.put("selectedRole",RoleType.USER); model.put("accountStatus","ACTIVE"); model.put("currentPage",page); model.put("pageSize",20);
        model.put("paginationStart",(page/10)*10); model.put("paginationEnd",Math.min(result.getTotalPages(),(page/10)*10+10));
        return model;
    }
    @Test void rendersAccountDetailsFiltersAndTenPagePaginationWithEscapedContent() {
        String html=render("admin/users/list","content",model(11,500));
        assertTrue(html.contains("Sok &lt;script&gt;Chan&lt;/script&gt;")); assertFalse(html.contains("Sok <script>"));
        assertTrue(html.contains("aria-current=\"page\"")); assertTrue(html.contains("page=10")); assertTrue(html.contains("page=12"));
        assertTrue(html.contains("status=ACTIVE")); assertTrue(html.contains("role=USER")); assertTrue(html.contains("query=Sok"));
        assertTrue(html.contains("/admin/users/7/permissions")); assertTrue(html.contains("/admin/fuel-shifts/setup?userId=7"));
        assertTrue(html.contains("users-permissions-dialog"));
        assertTrue(html.contains(">Username</th>")); assertFalse(html.contains(">Contact</th>"));
        assertFalse(html.contains("sok@example.com")); assertFalse(html.contains("0123456"));
        assertTrue(html.contains("Create &lt;trucks&gt;")); assertFalse(html.contains("Data-entry permissions"));
        assertFalse(html.contains("users-entry-list"));
        assertFalse(html.contains("users-avatar")); assertFalse(html.contains("ID 7"));
        assertFalse(html.contains("No approval level")); assertFalse(html.contains("explicit permissions"));
        assertFalse(html.contains(">Permissions</th>")); assertTrue(html.contains("Change permissions for sok")); assertTrue(html.contains("/js/admin-users.js"));
    }
    @Test void entryModulesExcludeReadAndStatusPermissionsAndDeduplicateWrites() {
        var options=List.of("COMPANY_TRUCK_CREATE","COMPANY_TRUCK_UPDATE","DESTINATION_VIEW",
                "COMPANY_TRUCK_STATUS_UPDATE","TEMPORARY_COMPANY_SMALL_TRUCK_ACCESS","TRUCK_MAINTENANCE_MANAGE")
                .stream().map(code -> new PermissionOption(1L,code,code,true)).toList();
        var user=new UserRow(7L,"Sok","sok",null,null,RoleType.USER,true,null,options.size(),options);
        assertEquals(List.of("Big / small trucks","Temporary small trucks","Truck maintenance"),user.getDataEntryModules());
    }
    @Test void permissionCatalogAndFormsRenderEscapedLabels() {
        var permission=new sv.timdev.entity.Permission(); permission.setId(1L);permission.setName("USER_VIEW");permission.setDisplayName("View <users>");
        var page=new PageImpl<>(List.of(permission),PageRequest.of(0,20),21);
        var html=render("admin/permissions/list","content",Map.of("permissions",page,"query","user","assignedPermissionIds",Set.of(1L)));
        assertTrue(html.contains("View &lt;users&gt;"));assertTrue(html.contains("/admin/permissions/remote/1/edit"));assertTrue(html.contains("page=1"));
        var form=new PermissionAdministrationController.PermissionForm();form.setName("USER_VIEW");form.setDisplayName("View users");
        var formModel=new HashMap<String,Object>();formModel.put("permissionForm",form);formModel.put("permissionId",1L);
        var webContext=new org.springframework.web.context.support.StaticWebApplicationContext();webContext.refresh();
        var servlet=new MockServletContext();servlet.setAttribute(org.springframework.web.context.WebApplicationContext.ROOT_WEB_APPLICATION_CONTEXT_ATTRIBUTE,webContext);
        var request=new MockHttpServletRequest(servlet);
        var springContext=new org.springframework.web.servlet.support.RequestContext(request,new MockHttpServletResponse(),servlet,formModel);
        formModel.put("thymeleafRequestContext",new org.thymeleaf.spring6.context.webmvc.SpringWebMvcThymeleafRequestContext(springContext,request));
        html=render("admin/permissions/form","editor",formModel);
        assertTrue(html.contains("readonly"));assertTrue(html.contains("/admin/permissions/remote/1/edit"));
    }
    @Test void emptyListHasNoInvalidPaginationOrRows() {
        String html=render("admin/users/list","content",model(0,0));
        assertTrue(html.contains("No matching accounts")); assertFalse(html.contains("aria-label=\"User pages\""));
    }
    @Test void remoteEditorPreservesSelectionsEscapesLabelsAndOffersSearchAndBulkActions() {
        var options=List.of(new PermissionOption(2L,"READ","Read <script>data</script>",true),new PermissionOption(3L,"WRITE","Write data",false));
        String html=render("admin/users/permissions","editor",Map.of("editor",new PermissionEditor(row(),options,Set.of(2L))));
        assertTrue(html.contains("Read &lt;script&gt;data&lt;/script&gt;")); assertTrue(html.contains("checked=\"checked\""));
        assertTrue(html.contains("expectedPermissionIds"));
        assertTrue(html.contains("id=\"users-permission-source\""));
        assertTrue(html.contains("Load permissions")); assertTrue(html.contains("Undo load")); assertTrue(html.contains("users-permission-select")); assertTrue(html.contains("users-permission-query"));
        assertTrue(html.contains("/admin/users/7/permissions")); assertFalse(html.contains("name=\"password\"")); assertFalse(html.contains("name=\"role\""));
    }
}
