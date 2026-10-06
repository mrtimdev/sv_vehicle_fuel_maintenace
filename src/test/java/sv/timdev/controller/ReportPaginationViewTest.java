package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.*;
import org.thymeleaf.TemplateSpec;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.thymeleaf.web.servlet.JakartaServletWebApplication;

class ReportPaginationViewTest {
    @ParameterizedTest
    @CsvSource({"0,20,false", "9,20,false", "19,20,false", "0,1,false", "0,0,false", "0,20,true"})
    void rendersBoundedPageWindowAndPreservesFilters(int page, int pages, boolean all) {
        for (String route : new String[]{"company-trucks", "company-small-trucks"}) {
            var servlet = new MockServletContext();
            var request = new MockHttpServletRequest(servlet);
            var exchange = JakartaServletWebApplication.buildApplication(servlet)
                    .buildExchange(request, new MockHttpServletResponse());
            var context = new WebContext(exchange, Locale.ENGLISH);
            context.setVariable("basePath", "/" + route + "/user-record/report");
            context.setVariable("currentPage", page); context.setVariable("totalPages", pages);
            context.setVariable("showAll", all); context.setVariable("pageSize", "20");
            context.setVariable("query", "TEST-1"); context.setVariable("licensePlate", "TEST-1");
            context.setVariable("startDate", LocalDate.of(2026, 10, 1));
            context.setVariable("endDate", LocalDate.of(2026, 10, 5));
            var resolver = new ClassLoaderTemplateResolver();
            resolver.setPrefix("templates/"); resolver.setSuffix(".html");
            var engine = new SpringTemplateEngine(); engine.setTemplateResolver(resolver);
            String html = engine.process(new TemplateSpec("partials/report-pagination", Set.of("pagination"), TemplateMode.HTML, null), context);
            assertTrue(html.contains("query=TEST-1"));
            String decoded = java.net.URLDecoder.decode(html, java.nio.charset.StandardCharsets.UTF_8);
            assertTrue(decoded.contains("startDate=Oct 01, 2026"));
            assertTrue(decoded.contains("endDate=Oct 05, 2026"));
            if (all) {
                assertFalse(html.contains("<nav")); assertTrue(html.contains("Show pages"));
            } else {
                assertTrue(html.contains("aria-current=\"page\""));
                assertEquals(page > 0, html.contains("rel=\"prev\""));
                assertEquals(page < pages - 1, html.contains("rel=\"next\""));
                assertTrue(html.contains("Page " + (page + 1) + " of " + Math.max(1, pages)));
                long numberedLinks = java.util.regex.Pattern.compile("aria-label=\"Page ").matcher(html).results().count();
                assertTrue(numberedLinks <= 7);
                if (pages > 7) assertTrue(html.contains("…"));
            }
        }
    }
}
