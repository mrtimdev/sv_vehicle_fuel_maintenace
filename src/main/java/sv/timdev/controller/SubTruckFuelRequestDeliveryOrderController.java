package sv.timdev.controller;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import sv.timdev.dto.CustomUserDetails;
import sv.timdev.service.SubTruckFuelRequestDeliveryOrderService;
import sv.timdev.service.SubTruckFuelRequestDeliveryOrderService.ReportType;
import sv.timdev.util.DeliveryOrderImage;

@RestController
public class SubTruckFuelRequestDeliveryOrderController {
    private final SubTruckFuelRequestDeliveryOrderService service;

    public SubTruckFuelRequestDeliveryOrderController(SubTruckFuelRequestDeliveryOrderService service) {
        this.service = service;
    }

    public record Details(String number, String attachmentName, boolean imageAttachment) {}

    @PostMapping(value = "/sub-trucks/{id}/delivery-order", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER') or hasAnyAuthority('SUB_TRUCK_CREATE', 'SUB_TRUCK_Fill')")
    public Details saveSubTruck(@PathVariable Long id, @RequestParam String doNumber,
            @RequestParam(required = false) List<MultipartFile> attachment,
            @AuthenticationPrincipal CustomUserDetails principal) throws IOException {
        return save(ReportType.SUB_TRUCK, id, doNumber, attachment, principal);
    }

    @PostMapping(value = "/fuel-requests/{id}/delivery-order", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER') or hasAnyAuthority('FUEL_REQUEST_VIEW', 'FUEL_REQUEST_USER_RECORD')")
    public Details saveFuelRequest(@PathVariable Long id, @RequestParam String doNumber,
            @RequestParam(required = false) List<MultipartFile> attachment,
            @AuthenticationPrincipal CustomUserDetails principal) throws IOException {
        return save(ReportType.FUEL_REQUEST, id, doNumber, attachment, principal);
    }

    @GetMapping("/sub-trucks/{id}/delivery-order/attachment")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER') or hasAnyAuthority('SUB_TRUCK_CREATE', 'SUB_TRUCK_Fill')")
    public ResponseEntity<byte[]> subTruckAttachment(@PathVariable Long id) throws IOException {
        return attachment(ReportType.SUB_TRUCK, id);
    }

    @GetMapping("/fuel-requests/{id}/delivery-order/attachment")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER') or hasAnyAuthority('FUEL_REQUEST_VIEW', 'FUEL_REQUEST_USER_RECORD')")
    public ResponseEntity<byte[]> fuelRequestAttachment(@PathVariable Long id) throws IOException {
        return attachment(ReportType.FUEL_REQUEST, id);
    }

    @GetMapping("/sub-trucks/{id}/delivery-order/image")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER') or hasAnyAuthority('SUB_TRUCK_CREATE', 'SUB_TRUCK_Fill')")
    public ResponseEntity<byte[]> subTruckImage(@PathVariable Long id) throws IOException {
        return image(ReportType.SUB_TRUCK, id);
    }

    @GetMapping("/fuel-requests/{id}/delivery-order/image")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER') or hasAnyAuthority('FUEL_REQUEST_VIEW', 'FUEL_REQUEST_USER_RECORD')")
    public ResponseEntity<byte[]> fuelRequestImage(@PathVariable Long id) throws IOException {
        return image(ReportType.FUEL_REQUEST, id);
    }

    private Details save(ReportType type, Long id, String doNumber, List<MultipartFile> attachment,
            CustomUserDetails principal) throws IOException {
        if (attachment != null && attachment.size() > 1) {
            throw new IllegalArgumentException("Please attach only one file");
        }
        MultipartFile file = attachment == null || attachment.isEmpty() ? null : attachment.get(0);
        var details = service.save(type, id, doNumber, file, principal.getUser());
        return new Details(details.getNumber(), details.getAttachmentName(), details.isImageAttachment());
    }

    private ResponseEntity<byte[]> attachment(ReportType type, Long id) throws IOException {
        var file = service.attachment(type, id);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.name(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.noStore()).body(file.content());
    }

    private ResponseEntity<byte[]> image(ReportType type, Long id) throws IOException {
        var file = service.attachment(type, id);
        String mediaType = DeliveryOrderImage.validate(file.name(), file.content());
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(mediaType))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                        .filename(file.name(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.noStore()).body(file.content());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<?> invalid(IllegalArgumentException ex) {
        return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<?> unavailable(ResponseStatusException ex) {
        return ResponseEntity.status(ex.getStatusCode()).body(Map.of("message", ex.getReason()));
    }
}
