package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.*;
import org.thymeleaf.TemplateSpec;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.thymeleaf.web.servlet.JakartaServletWebApplication;

class DuplicateDataViewTest {
    @ParameterizedTest @ValueSource(booleans = {true, false})
    void rendersAjaxShellWithFourTabsAndRemoteDetails(boolean admin) {
        var servlet = new MockServletContext();
        var request = new MockHttpServletRequest(servlet);
        var context = new WebContext(JakartaServletWebApplication.buildApplication(servlet)
                .buildExchange(request, new MockHttpServletResponse()), Locale.ENGLISH, Map.of("canManage", admin));
        var resolver = new ClassLoaderTemplateResolver(); resolver.setPrefix("templates/"); resolver.setSuffix(".html");
        var engine = new SpringTemplateEngine(); engine.setTemplateResolver(resolver);
        String html = engine.process(new TemplateSpec("duplicate-data/index", Set.of("content"), TemplateMode.HTML, null), context);
        assertEquals(4, html.split("role=\"tab\"", -1).length - 1);
        assertTrue(html.contains("4. Same date · same license plate"));
        assertTrue(html.contains("data-admin=\"" + admin + "\""));
        assertTrue(html.contains("<tbody id=\"dup-body\"></tbody>"));
        assertTrue(html.contains("id=\"dup-pagination\""));
        assertTrue(html.contains("id=\"dup-export\""));
        assertTrue(html.contains("All filtered results"));
        assertTrue(html.contains("name=\"licensePlate\""));
        assertEquals(2, html.split("class=\"dup-date flatpickr-input\"", -1).length - 1);
        assertTrue(html.contains("id=\"truck-record-details-dialog\""));
        assertTrue(html.contains("id=\"dup-clear-dialog\""));
    }
}
