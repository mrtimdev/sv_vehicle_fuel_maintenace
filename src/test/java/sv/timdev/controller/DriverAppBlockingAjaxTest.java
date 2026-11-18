package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.ui.ExtendedModelMap;
import sv.timdev.repository.*;
import sv.timdev.service.DriverAppBlockingService;

class DriverAppBlockingAjaxTest {
    private final DriverAppBlockingService service = mock(DriverAppBlockingService.class);
    private final DriverAppBlockingController controller = new DriverAppBlockingController(
            mock(DriverAppBlockingRepository.class), mock(DriverAppStatusHistoryRepository.class),
            mock(TruckRepository.class), service);
    private final UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken("operator", "");

    @Test void remoteFormProvidesFragmentAndDefaultDate() {
        var model = new ExtendedModelMap();
        assertEquals("driver-app-blocking/form :: form", controller.newModal(model));
        assertEquals(true, model.get("modal"));
        assertInstanceOf(LocalDate.class, model.get("date"));
    }

    @Test void ajaxCreationReturnsSuccessAndValidationOrConflictMessages() {
        var date = LocalDate.of(2026, 11, 18);
        assertEquals(200, controller.createAjax(date, 4L, "Reason", auth).getStatusCode().value());
        verify(service).create(date, 4L, "Reason", "operator");
        when(service.create(date, 4L, "", "operator")).thenThrow(new IllegalArgumentException("Reason required."));
        var invalid = controller.createAjax(date, 4L, "", auth);
        assertEquals(400, invalid.getStatusCode().value());
        assertEquals("Reason required.", ((Map<?, ?>) invalid.getBody()).get("message"));
        when(service.create(date, 4L, "Duplicate", "operator")).thenThrow(new org.springframework.dao.DataIntegrityViolationException("SQL details"));
        var conflict = controller.createAjax(date, 4L, "Duplicate", auth);
        assertEquals(409, conflict.getStatusCode().value());
        assertFalse(conflict.getBody().toString().contains("SQL details"));
    }
}
