package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.server.ResponseStatusException;
import sv.timdev.entity.DriverAppBlocking;
import sv.timdev.repository.*;
import sv.timdev.service.DriverAppBlockingService;

class DriverAppBlockingPaginationTest {
    private final DriverAppBlockingRepository records = mock(DriverAppBlockingRepository.class);
    private final DriverAppBlockingController controller = new DriverAppBlockingController(records,
            mock(DriverAppStatusHistoryRepository.class), mock(TruckRepository.class), mock(DriverAppBlockingService.class));

    @Test void usesMaintenancePageWindowWithFirstLastAndEllipses() {
        when(records.findAll(org.mockito.ArgumentMatchers.<Specification<DriverAppBlocking>>any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(new DriverAppBlocking()), PageRequest.of(10,25), 500));
        var model = new ExtendedModelMap();
        controller.index("truck", null, 10, "25", model);
        assertEquals(List.of(0,-1,8,9,10,11,12,-1,19), model.get("pageNumbers"));
        assertEquals("truck",model.get("q"));
    }

    @Test void allReturnsUnpagedResultsAndEmptyResultsKeepPageOne() {
        when(records.findAll(org.mockito.ArgumentMatchers.<Specification<DriverAppBlocking>>any(), any(Pageable.class)))
                .thenReturn(Page.empty());
        var model = new ExtendedModelMap();
        controller.index("", null, 0, "all", model);
        var page = ArgumentCaptor.forClass(Pageable.class);
        verify(records).findAll(org.mockito.ArgumentMatchers.<Specification<DriverAppBlocking>>any(),page.capture());
        assertTrue(page.getValue().isUnpaged());
        assertEquals(List.of(0),model.get("pageNumbers"));
        assertThrows(ResponseStatusException.class, () -> controller.index("",null,0,"invalid",model));
    }

    @Test void stalePageAfterDeletionReturnsLastAvailablePage() {
        var lastPage = new PageImpl<>(List.of(new DriverAppBlocking()), PageRequest.of(1,25),26);
        when(records.findAll(org.mockito.ArgumentMatchers.<Specification<DriverAppBlocking>>any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(),PageRequest.of(5,25),26),lastPage);
        var model = new ExtendedModelMap();
        controller.index("",null,5,"25",model);
        assertSame(lastPage,model.get("records"));
        assertEquals(List.of(0,1),model.get("pageNumbers"));
    }
}
