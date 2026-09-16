package sv.timdev.controller;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import sv.timdev.dto.CustomUserDetails;
import sv.timdev.service.CompanyTruckDeliveryOrderService;
import sv.timdev.service.CompanyTruckDeliveryOrderService.ReportType;
import sv.timdev.util.DeliveryOrderImage;

@RestController
@RequestMapping({"/company-trucks/user-record/report", "/company-small-trucks/user-record/report",
        "/company-trucks/user-record", "/company-small-trucks/user-record",
        "/company-trucks", "/company-small-trucks"})
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER') or hasAuthority('COMPANY_TRUCK_VIEW')")
public class CompanyTruckDeliveryOrderController {
    private static final Logger log = LoggerFactory.getLogger(CompanyTruckDeliveryOrderController.class);
    private final CompanyTruckDeliveryOrderService service;

    public CompanyTruckDeliveryOrderController(CompanyTruckDeliveryOrderService service) { this.service = service; }

    public record Details(String number, String attachmentName, boolean imageAttachment) {}

    @PostMapping(value = "/{id}/delivery-order", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Details save(@PathVariable Long id, @RequestParam String doNumber,
            @RequestParam(required = false) List<MultipartFile> attachment,
            @AuthenticationPrincipal CustomUserDetails principal, HttpServletRequest request) throws IOException {
        if (attachment != null && attachment.size() > 1) throw new IllegalArgumentException("Please attach only one file");
        MultipartFile file = attachment == null || attachment.isEmpty() ? null : attachment.get(0);
        var details = service.save(type(request), id, doNumber, file, principal.getUser());
        return new Details(details.getNumber(), details.getAttachmentName(), details.isImageAttachment());
    }

    @GetMapping("/{id}/delivery-order/attachment")
    public ResponseEntity<byte[]> attachment(@PathVariable Long id, HttpServletRequest request) throws IOException {
        var file = service.attachment(type(request), id);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.name(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff").cacheControl(CacheControl.noStore()).body(file.content());
    }

    @GetMapping("/{id}/delivery-order/image")
    public ResponseEntity<byte[]> image(@PathVariable Long id, HttpServletRequest request) throws IOException {
        var file = service.attachment(type(request), id);
        String mediaType = DeliveryOrderImage.validate(file.name(), file.content());
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(mediaType))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                        .filename(file.name(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff").cacheControl(CacheControl.noStore()).body(file.content());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<?> invalid(IllegalArgumentException ex) {
        return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<?> unavailable(ResponseStatusException ex) {
        return ResponseEntity.status(ex.getStatusCode()).body(Map.of("message", ex.getReason()));
    }

    @ExceptionHandler(IOException.class)
    public ResponseEntity<?> fileError(IOException ex) {
        log.warn("Delivery order attachment operation failed", ex);
        return ResponseEntity.internalServerError().body(Map.of("message", "Unable to save or read the attachment. Please try again."));
    }

    private ReportType type(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return path.startsWith("/company-small-trucks/") ? ReportType.SMALL : ReportType.BIG;
    }
}
