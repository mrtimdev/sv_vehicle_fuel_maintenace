package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import sv.timdev.dto.CustomUserDetails;
import sv.timdev.entity.Destination;
import sv.timdev.entity.DestinationSetting;
import sv.timdev.entity.Truck;
import sv.timdev.service.DestinationInvoiceService;
import sv.timdev.service.DestinationService;
import sv.timdev.service.NotificationService;
import sv.timdev.service.PermissionChecker;

class DestinationStoreTest {

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void savesZeroInvoiceTotalWhenCreatingOrEditing(boolean editing) {
        DestinationService destinationService = mock(DestinationService.class);
        DestinationInvoiceService invoiceService = mock(DestinationInvoiceService.class);
        PermissionChecker permissionChecker = mock(PermissionChecker.class);
        when(permissionChecker.hasAny("DESTINATION_CREATE", "DESTINATION_UPDATE", "DESTINATION_DELETE")).thenReturn(true);
        DestinationController controller = new DestinationController(
                destinationService, invoiceService, null, null,
                mock(NotificationService.class), permissionChecker);
        CustomUserDetails user = mock(CustomUserDetails.class);
        when(user.getUsername()).thenReturn("tester");

        Truck truck = new Truck();
        truck.setLicensePlate("3H-1234");
        DestinationSetting setting = new DestinationSetting();
        setting.setCode("D-0001");
        setting.setName("Warehouse");
        setting.setDistance(40.0);
        Destination submitted = new Destination();
        submitted.setDate(LocalDate.of(2026, 9, 23));
        submitted.setTruck(truck);
        submitted.setSetting(setting);
        submitted.setKhb(0);
        submitted.setGeneralCargo(0);
        submitted.setBlSoNo(0);
        submitted.setEirOut(0);
        submitted.setEirIn(0);
        submitted.setDeliveryNote(0);
        submitted.setReceipt(0);
        submitted.setOther(0);
        submitted.setTotal(0);
        if (editing) {
            submitted.setId(42L);
            Destination existing = new Destination();
            existing.setId(42L);
            existing.setKhb(5);
            existing.setTotal(5);
            when(destinationService.findById(42L)).thenReturn(existing);
        }
        RedirectAttributesModelMap redirectAttributes = new RedirectAttributesModelMap();

        String view = controller.store(submitted, null, redirectAttributes, new ExtendedModelMap(), user);

        assertEquals("redirect:/destinations", view);
        assertTrue(redirectAttributes.getFlashAttributes().containsKey("success"));
        ArgumentCaptor<Destination> saved = ArgumentCaptor.forClass(Destination.class);
        verify(destinationService).save(saved.capture());
        verify(invoiceService).createOrUpdateInvoice(
                eq(saved.getValue()), eq(0), eq(0), eq(0), eq(0), eq(0), eq(0), eq(0), eq(0), eq(0));
    }
}
