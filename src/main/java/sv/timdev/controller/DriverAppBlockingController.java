package sv.timdev.controller;

import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import sv.timdev.entity.DriverAppBlocking;
import sv.timdev.enums.DriverAppStatus;
import sv.timdev.repository.*;
import sv.timdev.service.DriverAppBlockingService;

@Controller @RequiredArgsConstructor
@RequestMapping("/driver-app-blocking")
@PreAuthorize("hasAuthority('DRIVER_APP_BLOCKING_MANAGE')")
public class DriverAppBlockingController {
    private final DriverAppBlockingRepository records;
    private final DriverAppStatusHistoryRepository history;
    private final TruckRepository trucks;
    private final DriverAppBlockingService service;

    @GetMapping
    public String index(@RequestParam(defaultValue = "") String q,
            @RequestParam(required = false) DriverAppStatus status,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "25") String size, Model model) {
        if (!List.of("25", "50", "100", "200", "all").contains(size)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid page size.");
        Specification<DriverAppBlocking> spec = (r, query, cb) -> cb.conjunction();
        if (!q.isBlank()) {
            String term = "%" + q.trim().toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            spec = spec.and((r, query, cb) -> cb.like(cb.lower(r.get("truck").get("licensePlate")), term, '\\'));
        }
        if (status != null) spec = spec.and((r, query, cb) -> cb.equal(r.get("driverAppStatus"), status));
        var sort = Sort.by("id").descending();
        Pageable pageable = "all".equals(size) ? Pageable.unpaged(sort)
                : PageRequest.of(Math.max(0, page), Integer.parseInt(size), sort);
        var result = records.findAll(spec, pageable);
        if (pageable.isPaged() && result.getTotalPages() > 0 && result.getNumber() >= result.getTotalPages())
            result = records.findAll(spec, PageRequest.of(result.getTotalPages() - 1, pageable.getPageSize(), sort));
        List<Integer> pages = new ArrayList<>();
        int last = Math.max(0, result.getTotalPages() - 1), start = Math.max(0, result.getNumber() - 2),
                end = Math.min(last, start + 4);
        start = Math.max(0, end - 4);
        if (start > 0) {
            pages.add(0);
            if (start > 1) pages.add(-1);
        }
        for (int i = start; i <= end; i++) pages.add(i);
        if (end < last) {
            if (end < last - 1) pages.add(-1);
            pages.add(last);
        }
        model.addAttribute("records", result);
        model.addAttribute("pageNumbers", pages);
        model.addAttribute("q", q); model.addAttribute("status", status); model.addAttribute("size", size);
        return "driver-app-blocking/index";
    }

    @GetMapping("/new")
    public String form(Model model) {
        if (!model.containsAttribute("date")) model.addAttribute("date", LocalDate.now(ZoneId.of("Asia/Phnom_Penh")));
        return "driver-app-blocking/form";
    }

    @GetMapping("/new-modal")
    public String newModal(Model model) {
        form(model);
        model.addAttribute("modal", true);
        return "driver-app-blocking/form :: form";
    }

    @PostMapping("/create/ajax") @ResponseBody
    public org.springframework.http.ResponseEntity<?> createAjax(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) Long truckId, @RequestParam(defaultValue = "") String reason,
            Authentication auth) {
        try {
            service.create(date, truckId, reason, auth.getName());
            return org.springframework.http.ResponseEntity.ok(Map.of("message", "DriverApp record created as BLOCKED."));
        } catch (IllegalArgumentException e) {
            return org.springframework.http.ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            return org.springframework.http.ResponseEntity.status(409)
                    .body(Map.of("message", "This truck already has a record. Refresh the records list."));
        }
    }

    @GetMapping("/trucks") @ResponseBody
    public Map<String, Object> trucks(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "1") int page) {
        var matches = trucks.findByLicensePlateContainingIgnoreCase(q.trim(), PageRequest.of(Math.max(0, page - 1), 25, Sort.by("licensePlate")));
        return Map.of("results", matches.map(t -> Map.of("id", t.getId(), "text", t.getLicensePlate())).getContent(),
                "pagination", Map.of("more", matches.hasNext()));
    }

    @PostMapping
    public String create(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) Long truckId, @RequestParam(defaultValue = "") String reason,
            Authentication auth, RedirectAttributes flash) {
        try {
            service.create(date, truckId, reason, auth.getName());
            flash.addFlashAttribute("success", "DriverApp record created as BLOCKED.");
        } catch (IllegalArgumentException | org.springframework.dao.DataIntegrityViolationException e) {
            flash.addFlashAttribute("error", e instanceof IllegalArgumentException ? e.getMessage() : "This truck already has a record. Refresh the records list.");
            flash.addFlashAttribute("date", date); flash.addFlashAttribute("reason", reason);
            if (truckId != null) trucks.findById(truckId).ifPresent(t -> flash.addFlashAttribute("selectedTruck", t));
            return "redirect:/driver-app-blocking/new";
        }
        return "redirect:/driver-app-blocking";
    }

    @GetMapping("/{id}/edit-modal")
    public String editModal(@PathVariable Long id, Model model) {
        var record = records.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        model.addAttribute("record", record);
        model.addAttribute("date", record.getDate());
        model.addAttribute("reason", record.getReason());
        model.addAttribute("modal", true);
        return "driver-app-blocking/form :: form";
    }

    @PostMapping("/{id}/edit") @ResponseBody
    public org.springframework.http.ResponseEntity<?> edit(@PathVariable Long id, @RequestParam Long version,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(defaultValue = "") String reason, Authentication auth) {
        try {
            service.edit(id, version, date, reason, auth.getName());
            return org.springframework.http.ResponseEntity.ok(Map.of("message", "Record updated."));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return org.springframework.http.ResponseEntity.status(e instanceof IllegalStateException ? 409 : 400)
                    .body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/{id}/delete") @ResponseBody
    public org.springframework.http.ResponseEntity<?> delete(@PathVariable Long id, @RequestParam Long version) {
        try {
            service.delete(id, version);
            return org.springframework.http.ResponseEntity.ok(Map.of("message", "Record deleted."));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return org.springframework.http.ResponseEntity.status(e instanceof IllegalStateException ? 409 : 400)
                    .body(Map.of("message", e.getMessage()));
        }
    }

    @ExceptionHandler(NoSuchElementException.class)
    public org.springframework.http.ResponseEntity<?> missingRecord(NoSuchElementException ex) {
        return org.springframework.http.ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", ex.getMessage()));
    }

    @GetMapping("/{id}/details")
    public String details(@PathVariable Long id, @RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("record", records.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
        model.addAttribute("history", history.findByBlockingIdOrderByIdDesc(id, PageRequest.of(Math.max(0, page), 25)));
        return "driver-app-blocking/details :: details";
    }

    @PostMapping("/{id}/status") @ResponseBody
    public org.springframework.http.ResponseEntity<?> status(@PathVariable Long id, @RequestParam Long version,
            @RequestParam DriverAppStatus status, @RequestParam(defaultValue = "") String reason, Authentication auth) {
        try {
            service.changeStatus(id, version, status, reason, auth.getName());
            return org.springframework.http.ResponseEntity.ok(Map.of("message", "Status updated."));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return org.springframework.http.ResponseEntity.status(e instanceof IllegalStateException ? 409 : 400).body(Map.of("message", e.getMessage()));
        }
    }
}
