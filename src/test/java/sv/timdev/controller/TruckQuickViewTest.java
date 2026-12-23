package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;
import sv.timdev.config.MenuAuthenticationSuccessHandler;
import sv.timdev.entity.*;
import sv.timdev.listener.SessionTracker;
import sv.timdev.service.*;

class TruckQuickViewTest {
    private final TruckQuickLinks links = new TruckQuickLinks("ab".repeat(32));

    @Test void tokensAreRandomizedAndBoundToKeyAndFleet() {
        String path = links.path(false, 9);
        String token = path.split("/")[2];
        assertNotEquals(path, links.path(false, 9));
        assertEquals(9, new TruckQuickLinks("ab".repeat(32)).decode(false, token));
        assertThrows(ResponseStatusException.class, () -> links.decode(true, token));
        assertThrows(ResponseStatusException.class, () -> new TruckQuickLinks("cd".repeat(32)).decode(false, token));
        assertThrows(ResponseStatusException.class, () -> links.decode(false,
                (token.startsWith("A") ? "B" : "A") + token.substring(1)));
    }

    @Test void bothFleetsKeepModalAndOpenMatchingQuickView() throws Exception {
        var big = mock(CompanyTruckController.class, CALLS_REAL_METHODS);
        var small = mock(CompanySmallTruckController.class, CALLS_REAL_METHODS);
        var bigService = mock(CompanyTruckService.class);
        var smallService = mock(CompanySmallTruckService.class);
        ReflectionTestUtils.setField(big, "service", bigService);
        ReflectionTestUtils.setField(small, "service", smallService);
        for (Object controller : new Object[]{big, small}) {
            ReflectionTestUtils.setField(controller, "quickLinks", links);
            ReflectionTestUtils.setField(controller, "fuelLoanService", mock(FuelLoanService.class));
        }
        var b = new CompanyTruck();
        var s = new CompanySmallTruck();
        when(bigService.findById(9L)).thenReturn(Optional.of(b));
        when(smallService.findById(9L)).thenReturn(Optional.of(s));
        var mvc = MockMvcBuilders.standaloneSetup(big, small).build();
        for (boolean isSmall : new boolean[]{true, false}) {
            String folder = isSmall ? "company-small-trucks" : "company-trucks";
            String modal = "/" + folder + "/9/details";
            var result = mvc.perform(get(modal)).andExpect(view().name(folder + "/details :: details")).andReturn();
            String url = (String) result.getModelAndView().getModel().get("quickUrl");
            mvc.perform(get(url)).andExpect(view().name("partials/truck-quick-view"))
                    .andExpect(model().attribute("record", isSmall ? s : b))
                    .andExpect(model().attribute("smallTruck", isSmall));
            mvc.perform(get(modal + "?quickView=true")).andExpect(status().isNotFound());
            mvc.perform(get(links.path(!isSmall, 9).replaceFirst("/[^/]+/", "/" + folder + "/")))
                    .andExpect(status().isNotFound());
        }
    }

    @Test void loginReturnsOnlyToLocalQuickView() throws Exception {
        String path = links.path(true, 9).split("[?]")[0];
        var request = new MockHttpServletRequest("GET", path);
        request.setParameter("quickView","true");
        request.setServerName("different.example");
        var response = new MockHttpServletResponse();
        new HttpSessionRequestCache().saveRequest(request, response);
        var handler = new MenuAuthenticationSuccessHandler(mock(UserLandingPageService.class), mock(SessionTracker.class));
        handler.onAuthenticationSuccess(request, response, mock(Authentication.class));
        assertEquals(path + "?quickView=true", response.getRedirectedUrl());
    }
}
