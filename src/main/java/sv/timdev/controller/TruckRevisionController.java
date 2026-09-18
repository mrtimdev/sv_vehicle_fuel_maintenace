package sv.timdev.controller;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import jakarta.validation.Valid;
import sv.timdev.dto.CustomUserDetails;
import sv.timdev.dto.TruckRevisionItemDTO;
import sv.timdev.dto.TruckRevisionRequestDTO;
import sv.timdev.service.TruckRevisionService;

@Controller
@RequestMapping("/truck-revisions")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('TRUCK_REVISION_ACCESS')")
public class TruckRevisionController {

    private final TruckRevisionService service;

    public TruckRevisionController(TruckRevisionService service) {
        this.service = service;
    }

    @GetMapping
    public String index() {
        return "truck-revisions/index";
    }

    @ResponseBody
    @GetMapping(value = "/ajax", produces = "application/json")
    public Map<String, Object> pendingRevisions(
            @RequestParam(name = "type", defaultValue = "ALL") String truckType,
            @RequestParam(name = "q", defaultValue = "") String query,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "10") int size,
            @RequestParam(name = "startDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(name = "endDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return service.findPendingRevisionsPage(truckType, query, startDate, endDate, page, Math.max(1, Math.min(size, 100)));
    }

    @ResponseBody
    @GetMapping(value = "/ajax/revised", produces = "application/json")
    public Map<String, Object> revisedRecords(
            @RequestParam(name = "type", defaultValue = "ALL") String truckType,
            @RequestParam(name = "q", defaultValue = "") String query,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "10") int size,
            @RequestParam(name = "startDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(name = "endDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return service.findRevisedRecordsPage(truckType, query, startDate, endDate, page, Math.max(1, Math.min(size, 100)));
    }

    @ResponseBody
    @GetMapping(value = "/ajax/{type}/{id}", produces = "application/json")
    public TruckRevisionItemDTO findOne(
            @PathVariable String type,
            @PathVariable Long id) {
        return service.findByTypeAndId(type, id);
    }

    @ResponseBody
    @PostMapping(value = "/ajax/{type}/{id}/complete", consumes = "application/json", produces = "application/json")
    public ResponseEntity<?> complete(
            @PathVariable String type,
            @PathVariable Long id,
            @Valid @RequestBody TruckRevisionRequestDTO request,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        try {
            if (userDetails == null) {
                return ResponseEntity.status(401).body(Map.of("message", "Authentication is required"));
            }
            TruckRevisionItemDTO revised = service.completeRevision(type, id, request, userDetails.getUser());
            return ResponseEntity.ok(Map.of(
                    "message", "Truck record revised successfully",
                    "record", revised));
        } catch (IllegalArgumentException | IllegalStateException exception) {
            return ResponseEntity.badRequest().body(Map.of("message", exception.getMessage()));
        }
    }
}
