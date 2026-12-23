package sv.timdev.controller;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import sv.timdev.service.FuelDistanceBackfill;
import sv.timdev.service.FuelDistanceBackfill.Fleet;
import sv.timdev.service.FuelDistanceSync;

class FuelDistanceBackfillControllerTest {
    @Test void previewAndSubmitAreSeparateAndPreserveRange() throws Exception {
        var service = mock(FuelDistanceBackfill.class);
        var mvc = MockMvcBuilders.standaloneSetup(
                new FuelDistanceBackfillController(service, mock(FuelDistanceSync.class),
                    mock(sv.timdev.service.FuelTripSync.class),mock(sv.timdev.repository.FuelDistanceDeliveryRepository.class))).build();
        var from = LocalDate.of(2026,1,1);
        var to = from.plusDays(2);
        var path = "/settings/distance-sync?from=2026-01-01&to=2026-01-03&fleet=SMALL";
        mvc.perform(get(path)).andExpect(status().isOk()).andExpect(model().attribute("fleet","SMALL"));
        verify(service).preview(from,to,Fleet.SMALL);
        verifyNoMoreInteractions(service);
        when(service.syncNow(from,to,Fleet.SMALL)).thenReturn(new FuelDistanceBackfill.Report(2,0,0));
        mvc.perform(post(path)).andExpect(redirectedUrl(path)).andExpect(flash().attributeExists("success"));
        verify(service).syncNow(from,to,Fleet.SMALL);
        when(service.syncNow(from,to,Fleet.SMALL)).thenReturn(new FuelDistanceBackfill.Report(0,1,1));
        mvc.perform(post(path)).andExpect(redirectedUrl(path)).andExpect(flash().attributeExists("error"));
    }
}
