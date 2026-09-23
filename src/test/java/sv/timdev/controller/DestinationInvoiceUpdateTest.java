package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import sv.timdev.dto.Status;
import sv.timdev.entity.Destination;
import sv.timdev.entity.Truck;
import sv.timdev.service.DestinationInvoiceService;
import sv.timdev.service.DestinationService;

class DestinationInvoiceUpdateTest {

    private final DestinationService destinationService = mock(DestinationService.class);
    private final DestinationInvoiceService invoiceService = mock(DestinationInvoiceService.class);
    private final DestinationController controller = new DestinationController(
            destinationService, invoiceService, null, null, null, null);

    @Test
    void updatesInvoiceAndCalculatesTotalForPendingDestination() {
        Destination destination = destination(Status.PENDING);
        when(destinationService.findById(42L)).thenReturn(destination);
        RedirectAttributesModelMap redirectAttributes = new RedirectAttributesModelMap();

        String view = controller.updateInvoice(
                42L, 1, 2, 3, 4, 5, 6, 7, 8, redirectAttributes);

        assertEquals("redirect:/destinations", view);
        assertEquals("Invoice updated successfully for 3H-1234.",
                redirectAttributes.getFlashAttributes().get("success"));
        verify(invoiceService).createOrUpdateInvoice(
                destination, 1, 2, 3, 4, 5, 6, 7, 8, 36);
    }

    @Test
    void allowsClearingAllInvoiceQuantitiesToZero() {
        Destination destination = destination(Status.PENDING);
        destination.setKhb(5);
        destination.setTotal(5);
        when(destinationService.findById(42L)).thenReturn(destination);
        RedirectAttributesModelMap redirectAttributes = new RedirectAttributesModelMap();

        String view = controller.updateInvoice(
                42L, 0, 0, 0, 0, 0, 0, 0, 0, redirectAttributes);

        assertEquals("redirect:/destinations", view);
        assertEquals("Invoice updated successfully for 3H-1234.",
                redirectAttributes.getFlashAttributes().get("success"));
        verify(invoiceService).createOrUpdateInvoice(
                destination, 0, 0, 0, 0, 0, 0, 0, 0, 0);
    }

    @Test
    void rejectsInvoiceUpdateWhenDestinationIsNotPending() {
        Destination destination = destination(Status.COMPLETED);
        when(destinationService.findById(42L)).thenReturn(destination);
        RedirectAttributesModelMap redirectAttributes = new RedirectAttributesModelMap();

        String view = controller.updateInvoice(
                42L, 1, 2, 3, 4, 5, 6, 7, 8, redirectAttributes);

        assertEquals("redirect:/destinations", view);
        assertEquals("Invoice can only be updated while the destination is pending.",
                redirectAttributes.getFlashAttributes().get("error"));
        verify(invoiceService, never()).createOrUpdateInvoice(
                destination, 1, 2, 3, 4, 5, 6, 7, 8, 36);
    }

    @Test
    void rejectsNegativeInvoiceQuantities() {
        Destination destination = destination(Status.PENDING);
        when(destinationService.findById(42L)).thenReturn(destination);
        RedirectAttributesModelMap redirectAttributes = new RedirectAttributesModelMap();

        String view = controller.updateInvoice(
                42L, -1, 2, 3, 4, 5, 6, 7, 8, redirectAttributes);

        assertEquals("redirect:/destinations", view);
        assertEquals("Invoice quantities cannot be negative.",
                redirectAttributes.getFlashAttributes().get("error"));
        verify(invoiceService, never()).createOrUpdateInvoice(
                destination, -1, 2, 3, 4, 5, 6, 7, 8, 34);
    }

    private Destination destination(Status status) {
        Truck truck = new Truck();
        truck.setLicensePlate("3H-1234");

        Destination destination = new Destination();
        destination.setId(42L);
        destination.setStatus(status);
        destination.setTruck(truck);
        return destination;
    }
}
