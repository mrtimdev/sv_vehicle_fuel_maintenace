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
    private UserRow row() { return new UserRow(7L,"Sok <script>Chan</script>","sok","sok@example.com","0123456",RoleType.USER,true,"LEVEL_1",2); }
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
        assertFalse(html.contains("users-avatar")); assertFalse(html.contains("ID 7"));
        assertFalse(html.contains("No approval level")); assertFalse(html.contains("explicit permissions"));
        assertFalse(html.contains(">Permissions</th>")); assertTrue(html.contains("Change permissions for sok")); assertTrue(html.contains("/js/admin-users.js"));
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
