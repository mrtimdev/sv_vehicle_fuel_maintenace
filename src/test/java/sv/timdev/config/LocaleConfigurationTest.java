package sv.timdev.config;

import static org.junit.jupiter.api.Assertions.*;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.LocaleResolver;

class LocaleConfigurationTest {
    @Test void newSessionDefaultsToKhmerAndExplicitLanguagePersists() throws Exception {
        WebConfig config = new WebConfig();
        LocaleResolver resolver = config.localeResolver();
        var request = new MockHttpServletRequest();
        request.addPreferredLocale(Locale.ENGLISH);
        assertEquals("km", resolver.resolveLocale(request).getLanguage());
        request.setAttribute(DispatcherServlet.LOCALE_RESOLVER_ATTRIBUTE,resolver);
        request.addParameter("lang","en");
        config.localeChangeInterceptor().preHandle(request,new MockHttpServletResponse(),new Object());
        assertEquals("en", resolver.resolveLocale(request).getLanguage());
        var next = new MockHttpServletRequest(); next.setSession(request.getSession());
        assertEquals("en", resolver.resolveLocale(next).getLanguage());
        next.setAttribute(DispatcherServlet.LOCALE_RESOLVER_ATTRIBUTE,resolver);
        next.addParameter("lang","km");
        config.localeChangeInterceptor().preHandle(next,new MockHttpServletResponse(),new Object());
        assertEquals("km",resolver.resolveLocale(next).getLanguage());
    }
}
