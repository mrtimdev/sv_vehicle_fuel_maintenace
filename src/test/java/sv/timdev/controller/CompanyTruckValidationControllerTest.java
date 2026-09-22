package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import sv.timdev.dto.CompanyTruckRequestDTO;
import sv.timdev.dto.CustomUserDetails;
import sv.timdev.entity.CompanyTruck;
import sv.timdev.entity.Truck;
import sv.timdev.entity.User;
import sv.timdev.service.*;

@ExtendWith(MockitoExtension.class)
class CompanyTruckValidationControllerTest {
    @Mock CompanyTruckService service;
    @Mock TruckService truckService;
    @Mock NotificationService notifications;
    @Mock CustomUserDetails principal;
    @InjectMocks CompanyTruckController controller;
    private User user;

    @BeforeEach void setup() {
        user = new User(); user.setId(1L);
        when(principal.getUser()).thenReturn(user);
    }

    @Test void invalidCreateReturnsFormWithInputAndError() {
        var dto = request();
        when(service.createTruck(dto)).thenThrow(new IllegalArgumentException("No destination found"));
        var model = new ExtendedModelMap(); var redirect = new RedirectAttributesModelMap();
        assertEquals("company-trucks/form", controller.saveTruck(dto, redirect, principal, model));
        assertSame(dto, model.get("truckDto"));
        assertEquals("Keep this note", ((CompanyTruckRequestDTO) model.get("truckDto")).getNote());
        assertEquals("No destination found", model.get("error"));
        assertFalse(redirect.getFlashAttributes().containsKey("success"));
    }

    @Test void duplicateEditReturnsFormWithDestinationSelection() {
        var dto = request(); dto.setId(9L); dto.setDestinationId(7L);
        var existing = new CompanyTruck(); existing.setId(9L);
        when(service.getTruckById(9L)).thenReturn(existing);
        when(service.updateTruck(9L, dto)).thenThrow(new IllegalArgumentException("Duplicate company truck report"));
        var model = new ExtendedModelMap(); var redirect = new RedirectAttributesModelMap();
        assertEquals("company-trucks/form", controller.saveTruck(dto, redirect, principal, model));
        assertEquals(7L, ((CompanyTruckRequestDTO) model.get("truckDto")).getDestinationId());
        assertEquals("Duplicate company truck report", model.get("error"));
        assertFalse(redirect.getFlashAttributes().containsKey("success"));
    }

    @Test void importCallsAtomicServiceAndReportsNoPartialSuccessOnFailure() {
        var file = new MockMultipartFile("file", "trucks.xlsx", "application/octet-stream", new byte[] {1});
        when(service.importExcel(file, user)).thenThrow(new IllegalArgumentException("Row 8: Duplicate data"));
        var redirect = new RedirectAttributesModelMap();
        assertEquals("redirect:/company-trucks/import", controller.importExcel(file, redirect, principal));
        assertEquals("Import failed. No rows were imported: Row 8: Duplicate data", redirect.getFlashAttributes().get("error"));
        assertFalse(redirect.getFlashAttributes().containsKey("success"));
        verify(service, never()).saveTruckFromExcel(any(), any());
    }

    private CompanyTruckRequestDTO request() {
        var truck = new Truck(); truck.setId(2L); truck.setLicensePlate("ABC-123");
        when(truckService.findById(2L)).thenReturn(Optional.of(truck));
        when(truckService.getAll()).thenReturn(List.of(truck));
        var dto = new CompanyTruckRequestDTO(); dto.setTruckId(2L); dto.setDate(LocalDate.of(2026, 9, 10));
        dto.setTotalDestination("D-1"); dto.setNote("Keep this note"); return dto;
    }
}
