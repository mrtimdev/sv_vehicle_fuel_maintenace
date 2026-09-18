package sv.timdev.controller;

import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import sv.timdev.service.DeliveryOrderAttachmentStorage;

@ControllerAdvice(assignableTypes = {CompanyTruckController.class, CompanySmallTruckController.class,
        SubTruckController.class, FuelRequestController.class})
public class DeliveryOrderViewAdvice {
    private final DeliveryOrderAttachmentStorage storage;
    public DeliveryOrderViewAdvice(DeliveryOrderAttachmentStorage storage) { this.storage = storage; }

    @ModelAttribute("deliveryOrderMaxFileSize")
    public long maxFileSize() { return storage.maxFileSize(); }
}
