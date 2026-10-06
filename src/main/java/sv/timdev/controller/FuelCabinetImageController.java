package sv.timdev.controller;

import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import sv.timdev.dto.CustomUserDetails;
import sv.timdev.service.*;
import sv.timdev.util.DeliveryOrderImage;

@Controller
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','MANAGER') or hasAuthority('COMPANY_TRUCK_VIEW')")
public class FuelCabinetImageController {
    private final FuelCabinetService cabinets;
    private final FuelShiftService shifts;
    private final FuelShiftPhotoService photos;

    @GetMapping({ "/fuel-shifts/cabinets/{id}/image", "/admin/fuel-shifts/cabinets/{id}/image" })
    public ResponseEntity<byte[]> image(@PathVariable Integer id, @AuthenticationPrincipal CustomUserDetails principal)
            throws IOException {
        if (!shifts.supervisor(principal.getUser()) && !shifts.assignedCabinets(principal.getUser()).contains(id))
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        var cabinet = cabinets.find(id);
        if (cabinet.getImageKey() == null)
            return ResponseEntity.notFound().build();
        try {
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(DeliveryOrderImage.mediaType(cabinet.getImageName())))
                    .header("X-Content-Type-Options", "nosniff").cacheControl(CacheControl.noStore())
                    .body(photos.read(cabinet.getImageKey()));
        } catch (java.nio.file.NoSuchFileException missing) {
            return ResponseEntity.notFound().build();
        }
    }
}
