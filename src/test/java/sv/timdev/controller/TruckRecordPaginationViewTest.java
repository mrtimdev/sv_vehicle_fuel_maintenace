package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import java.time.LocalDate;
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

class TruckRecordPaginationViewTest {
    @ParameterizedTest @ValueSource(strings = {"company-trucks", "company-small-trucks"})
    void paginationPreservesFiltersAndSupportsShowAll(String base) {
        var request = new MockHttpServletRequest(new MockServletContext());
        request.setRequestURI("/" + base + "/user-record");
        var exchange = JakartaServletWebApplication.buildApplication(request.getServletContext())
                .buildExchange(request, new MockHttpServletResponse());
        var model = new HashMap<String, Object>();
        model.put("basePath", "/" + base + "/user-record"); model.put("currentPage", 2);
        model.put("totalPages", 8); model.put("pageSize", "20"); model.put("showAll", false);
        model.put("query", "Depot"); model.put("startDate", LocalDate.of(2026, 10, 15));
        var context = new WebContext(exchange, Locale.ENGLISH, model);
        var resolver = new ClassLoaderTemplateResolver(); resolver.setPrefix("templates/"); resolver.setSuffix(".html");
        var engine = new SpringTemplateEngine(); engine.setTemplateResolver(resolver);
        var spec = new TemplateSpec("partials/truck-record-pagination", Set.of("controls"), TemplateMode.HTML, null);
        var html = engine.process(spec, context);
        assertTrue(html.contains("query=Depot")); assertTrue(html.contains("startDate=Oct%2015,%202026"));
        assertTrue(html.contains("aria-current=\"page\"")); assertTrue(html.contains("Back to top"));
        assertTrue(html.contains("page=1")); assertTrue(html.contains("page=3"));
        context.setVariable("showAll", true);
        html = engine.process(spec, context);
        assertTrue(html.contains("Show pages")); assertTrue(html.contains("all=false"));
        assertFalse(html.contains("Next page"));
    }
}
