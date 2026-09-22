package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import sv.timdev.entity.Destination;
import sv.timdev.entity.DestinationSetting;
import sv.timdev.entity.Truck;
import sv.timdev.service.DestinationService;

class DestinationPaginationTest {
    @Test void secondPageIncludesMetadataAndMoreFlag() {
        DestinationService service = mock(DestinationService.class);
        var controller = new DestinationController(service, null, null, null, null, null);
        Truck truck = new Truck(); truck.setId(7L); truck.setLicensePlate("ABC");
        DestinationSetting setting = new DestinationSetting(); setting.setCode("D1"); setting.setName("City"); setting.setDistance(50);
        Destination destination = new Destination(); destination.setId(11L); destination.setDate(LocalDate.of(2026, 9, 9)); destination.setTruck(truck); destination.setSetting(setting);
        when(service.searchPending(eq("ABC"), eq(11L), eq(PageRequest.of(1, 10))))
                .thenReturn(new PageImpl<>(List.of(destination), PageRequest.of(1, 10), 25));
        var response = controller.pendingDestinations("ABC", 2, 10, 11L);
        assertEquals(Map.of("more", true), response.get("pagination"));
        var row = (Map<?, ?>) ((List<?>) response.get("results")).get(0);
        assertEquals(11L, row.get("id"));
        assertEquals(7L, row.get("truckId"));
        assertEquals(50.0, row.get("settingDistance"));
        assertTrue(row.get("text").toString().contains("City"));
    }

    @Test void boundsPageAndLimitAndEndsPagination() {
        DestinationService service = mock(DestinationService.class);
        var controller = new DestinationController(service, null, null, null, null, null);
        when(service.searchPending("", null, PageRequest.of(0, 100)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 100), 0));
        var response = controller.pendingDestinations("", 0, 500, null);
        assertEquals(List.of(), response.get("results"));
        assertEquals(Map.of("more", false), response.get("pagination"));
    }
}
