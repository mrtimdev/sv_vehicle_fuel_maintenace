package sv.timdev.controller;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.time.LocalDateTime;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.view.ThymeleafViewResolver;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import sv.timdev.entity.*;
import sv.timdev.enums.DriverAppStatus;
import sv.timdev.repository.*;
import sv.timdev.service.DriverAppBlockingService;

class DriverAppBlockingDetailsTest {
    @Test void detailsEndpointRendersActualMvcFragmentWithHistoryPagination() throws Exception {
        var records = mock(DriverAppBlockingRepository.class);
        var history = mock(DriverAppStatusHistoryRepository.class);
        var record = new DriverAppBlocking();record.setId(1L);record.setVersion(0L);
        var truck = new Truck();truck.setLicensePlate("TEST-1");record.setTruck(truck);
        when(records.findById(1L)).thenReturn(Optional.of(record));
        var event = new DriverAppStatusHistory();event.setFromStatus(DriverAppStatus.BLOCKED);
        event.setToStatus(DriverAppStatus.OPENED);event.setReason("Approved");event.setChangedBy("operator");event.setChangedAt(LocalDateTime.now());
        when(history.findByBlockingIdOrderByIdDesc(eq(1L), any())).thenReturn(new PageImpl<>(List.of(event), PageRequest.of(1,25), 60));
        var resolver = new ClassLoaderTemplateResolver();resolver.setPrefix("templates/");resolver.setSuffix(".html");
        var engine = new SpringTemplateEngine();engine.setTemplateResolver(resolver);
        var views = new ThymeleafViewResolver();views.setTemplateEngine(engine);
        var mvc = MockMvcBuilders.standaloneSetup(new DriverAppBlockingController(records,history,mock(TruckRepository.class),mock(DriverAppBlockingService.class)))
                .setViewResolvers(views).build();
        mvc.perform(get("/driver-app-blocking/1/details").param("page","1"))
                .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("Approved")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Newer")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Older")));
    }
}
