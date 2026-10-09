package sv.timdev.controller;

import java.time.LocalDate;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import sv.timdev.entity.TruckMaintenance;
import sv.timdev.enums.TruckMaintenanceStatus;
import sv.timdev.repository.TruckMaintenanceRepository;
import sv.timdev.service.TruckMaintenanceService;

@Controller
@RequestMapping("/truck-maintenance")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN') or hasAuthority('TRUCK_MAINTENANCE_MANAGE')")
public class TruckMaintenanceController {
  private final TruckMaintenanceRepository repository;
  private final TruckMaintenanceService service;
  private final sv.timdev.repository.TruckRepository trucks;
  private final sv.timdev.service.TruckMaintenanceExcelService excel;

  @GetMapping("/template")
  @PreAuthorize("hasRole('ADMIN') or hasAuthority('TRUCK_MAINTENANCE_MANAGE')")
  public org.springframework.http.ResponseEntity<byte[]> template() throws java.io.IOException {
    return download(excel.template(trucks.findAll(Sort.by("licensePlate"))), "truck-maintenance-template.xlsx");
  }

  @GetMapping("/export")
  public org.springframework.http.ResponseEntity<byte[]> export() throws java.io.IOException {
    return download(excel.export(repository.findAll(Sort.by("id").descending())), "truck-maintenance-records.xlsx");
  }

  private org.springframework.http.ResponseEntity<byte[]> download(byte[] bytes, String filename) {
    return org.springframework.http.ResponseEntity.ok()
        .header("Content-Disposition", "attachment; filename=\"" + filename + "\"")
        .contentType(org.springframework.http.MediaType
            .parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
        .body(bytes);
  }

  private static final String OPEN_PERMISSION = "hasRole('ADMIN') or hasAuthority('TRUCK_MAINTENANCE_MANAGE') or hasAuthority('TRUCK_MAINTENANCE_CHANGE_STATUS')";

  @GetMapping
  @PreAuthorize("hasRole('ADMIN') or hasAuthority('TRUCK_MAINTENANCE_MANAGE') or hasAuthority('TRUCK_MAINTENANCE_ACCESS')")
  public String index(@ModelAttribute("filters") sv.timdev.dto.TruckMaintenanceFilter filters, Model model,
      Authentication auth) {
    return shell(filters, model, auth, false);
  }

  @GetMapping("/change-status")
  @PreAuthorize(OPEN_PERMISSION)
  public String changeRequests(@ModelAttribute("filters") sv.timdev.dto.TruckMaintenanceFilter filters, Model model,
      Authentication auth) {
    return shell(filters, model, auth, true);
  }

  private static final String OPENED_PERMISSION = "hasRole('ADMIN') or hasAuthority('TRUCK_MAINTENANCE_MANAGE') or hasAuthority('TRUCK_MAINTENANCE_OPENED_ACCESS')";

  @GetMapping("/open-requests")
  @PreAuthorize(OPENED_PERMISSION)
  public String openRequests(@ModelAttribute("filters") sv.timdev.dto.TruckMaintenanceFilter filters, Model model,
      Authentication auth) {
    commonModel(filters, model, auth, false);
    openedModel(filters, model);
    return "truck-maintenance/index";
  }

  private void openedModel(sv.timdev.dto.TruckMaintenanceFilter filters, Model model) {
    filters.setStatus(TruckMaintenanceStatus.OPENED);
    model.addAttribute("status", TruckMaintenanceStatus.OPENED);
    model.addAttribute("openedPage", true);
  }

  private String shell(sv.timdev.dto.TruckMaintenanceFilter filters, Model model, Authentication auth,
      boolean openingPage) {
    commonModel(filters, model, auth, openingPage);
    return "truck-maintenance/index";
  }

  private void commonModel(sv.timdev.dto.TruckMaintenanceFilter filters, Model model, Authentication auth,
      boolean openingPage) {
    if (openingPage)
      filters.setStatus(TruckMaintenanceStatus.CLOSED);
    model.addAttribute("filters", filters);
    model.addAttribute("q", filters.getQ());
    model.addAttribute("status", filters.getStatus());
    model.addAttribute("admin", canManage(auth));
    model.addAttribute("canViewRecords", canViewRecords(auth));
    model.addAttribute("openedPage", false);
    model.addAttribute("canViewOpened", canViewOpened(auth) || canViewRecords(auth));
    model.addAttribute("openingPage", openingPage);
    model.addAttribute("canChangeStatus", canChangeStatus(auth));
  }

  private static final String RECORD_PERMISSION = "hasRole('ADMIN') or hasAuthority('TRUCK_MAINTENANCE_MANAGE') or hasAuthority('TRUCK_MAINTENANCE_ACCESS') or hasAuthority('TRUCK_MAINTENANCE_CHANGE_STATUS') or hasAuthority('TRUCK_MAINTENANCE_OPENED_ACCESS')";

  @GetMapping("/ajax")
  @PreAuthorize(RECORD_PERMISSION)
  public String ajax(@ModelAttribute("filters") sv.timdev.dto.TruckMaintenanceFilter filters,
      @RequestParam(defaultValue = "false") boolean openingPage,
      @RequestParam(defaultValue = "false") boolean openedPage, Model model, Authentication auth) {
    if (openingPage && openedPage)
      throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,
          "Choose one records page.");
    if (openedPage ? !canViewOpened(auth) : openingPage ? !canChangeStatus(auth) : !canViewRecords(auth))
      throw new org.springframework.security.access.AccessDeniedException("This records page is not permitted.");
    commonModel(filters, model, auth, openingPage);
    if (openedPage)
      openedModel(filters, model);
    var spec = filterSpecification(filters);
    Sort sort = Sort.by("id").descending();
    Pageable pageable;
    if ("all".equalsIgnoreCase(filters.getSize()))
      pageable = Pageable.unpaged(sort);
    else {
      int size;
      try {
        size = Integer.parseInt(filters.getSize());
      } catch (NumberFormatException e) {
        throw new org.springframework.web.server.ResponseStatusException(
            org.springframework.http.HttpStatus.BAD_REQUEST, "Invalid page size.");
      }
      if (!java.util.List.of(25, 50, 100, 200).contains(size))
        throw new org.springframework.web.server.ResponseStatusException(
            org.springframework.http.HttpStatus.BAD_REQUEST, "Choose 25, 50, 100, 200 or all.");
      pageable = PageRequest.of(Math.max(0, filters.getPage()), size, sort);
    }
    var records = repository.findAll(spec, pageable);
    if (records.getTotalPages() > 0 && records.getNumber() >= records.getTotalPages() && pageable.isPaged())
      records = repository.findAll(spec, PageRequest.of(records.getTotalPages() - 1, pageable.getPageSize(), sort));
    model.addAttribute("records", records);
    java.util.List<Integer> pages = new java.util.ArrayList<>();
    int last = Math.max(0, records.getTotalPages() - 1), start = Math.max(0, records.getNumber() - 2),
        end = Math.min(last, start + 4);
    start = Math.max(0, end - 4);
    if (start > 0) {
      pages.add(0);
      if (start > 1)
        pages.add(-1);
    }
    for (int i = start; i <= end; i++)
      pages.add(i);
    if (end < last) {
      if (end < last - 1)
        pages.add(-1);
      pages.add(last);
    }
    model.addAttribute("pageNumbers", pages);
    return "truck-maintenance/records :: records";
  }

  private Specification<TruckMaintenance> filterSpecification(sv.timdev.dto.TruckMaintenanceFilter f) {
    if (f.getStartDate() != null && f.getEndDate() != null && f.getStartDate().isAfter(f.getEndDate()))
      throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,
          "Start date must not be after end date.");
    Specification<TruckMaintenance> spec = (r, q, c) -> c.conjunction();
    if (f.getQ() != null && !f.getQ().isBlank()) {
      String term = searchPattern(f.getQ());
      spec = spec.and((r, q, c) -> c.or(c.like(c.lower(r.get("truck").get("licensePlate")), term, '\\'),
          c.like(c.lower(r.get("department")), term, '\\')));
    }
    if (f.getStatus() != null)
      spec = spec.and((r, q, c) -> c.equal(r.get("status"), f.getStatus()));
    if (f.getType() != null)
      spec = spec.and((r, q, c) -> c.equal(r.get("maintenanceType"), f.getType()));
    if (f.getDepartment() != null && !f.getDepartment().isBlank())
      spec = spec.and((r, q, c) -> c.equal(r.get("department"), f.getDepartment().trim()));
    if (f.getModel() != null && !f.getModel().isBlank()) {
      String term = searchPattern(f.getModel());
      spec = spec.and((r, q, c) -> c.like(c.lower(r.get("model")), term, '\\'));
    }
    if (f.getStartDate() != null)
      spec = spec.and((r, q, c) -> c.greaterThanOrEqualTo(r.get("requestDate"), f.getStartDate()));
    if (f.getEndDate() != null)
      spec = spec.and((r, q, c) -> c.lessThanOrEqualTo(r.get("requestDate"), f.getEndDate()));
    return spec;
  }

  private String searchPattern(String value) {
    return "%" + value.toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
  }

  public record SelectionRequest(java.util.List<Long> ids) {
  }

  @PostMapping("/export/selected")
  @PreAuthorize(RECORD_PERMISSION)
  public org.springframework.http.ResponseEntity<byte[]> exportSelected(@RequestBody SelectionRequest request,
      @RequestParam(defaultValue = "false") boolean openingPage,
      @RequestParam(defaultValue = "false") boolean openedPage, Authentication auth) throws java.io.IOException {
    if (openedPage ? !canViewOpened(auth) : openingPage ? !canChangeStatus(auth) : !canViewRecords(auth))
      throw new org.springframework.security.access.AccessDeniedException("This records page is not permitted.");
    var ids = selectedIds(request);
    var records = new java.util.ArrayList<>(repository.findAllById(ids));
    if (records.size() != ids.size())
      throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,
          "A selected record no longer exists. Refresh and select again.");
    if (openingPage && openedPage)
      throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,
          "Choose one records page.");
    if (openedPage && !canViewOpened(auth))
      throw new org.springframework.security.access.AccessDeniedException("Opened records are not permitted.");
    boolean mustBeOpened = openedPage || (!canViewRecords(auth) && !canChangeStatus(auth) && canViewOpened(auth));
    if (mustBeOpened ? records.stream().anyMatch(r -> r.getStatus() != TruckMaintenanceStatus.OPENED)
        : (openingPage || (!canViewRecords(auth) && !canViewOpened(auth)))
            && records.stream().anyMatch(r -> r.getStatus() != TruckMaintenanceStatus.CLOSED))
      throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,
          "A selected record no longer matches this page. Refresh and select again.");
    records.sort(java.util.Comparator.comparing(TruckMaintenance::getId).reversed());
    return download(excel.export(records), "truck-maintenance-selected.xlsx");
  }

  @PostMapping(value = "/delete-selected", produces = "application/json")
  @PreAuthorize("hasRole('ADMIN') or hasAuthority('TRUCK_MAINTENANCE_MANAGE')")
  @ResponseBody
  public org.springframework.http.ResponseEntity<?> deleteSelected(@RequestBody SelectionRequest request) {
    try {
      int deleted = service.deleteSelected(selectedIds(request));
      return org.springframework.http.ResponseEntity
          .ok(java.util.Map.of("message", deleted + " records deleted.", "deleted", deleted));
    } catch (IllegalArgumentException e) {
      return org.springframework.http.ResponseEntity.badRequest().body(java.util.Map.of("message", e.getMessage()));
    }
  }

  private java.util.List<Long> selectedIds(SelectionRequest request) {
    if (request == null || request.ids() == null || request.ids().isEmpty()
        || request.ids().stream().anyMatch(id -> id == null || id <= 0))
      throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,
          "Select at least one valid record.");
    return request.ids().stream().distinct().sorted().toList();
  }

  @GetMapping("/new")
  @PreAuthorize("hasRole('ADMIN') or hasAuthority('TRUCK_MAINTENANCE_MANAGE')")
  public String create(Model model) {
    model.addAttribute("trucks", trucks.findAll(Sort.by("licensePlate")));
    if (!model.containsAttribute("record"))
      model.addAttribute("record", new TruckMaintenance());
    return "truck-maintenance/form";
  }

  @GetMapping("/{id}/edit")
  @PreAuthorize("hasRole('ADMIN') or hasAuthority('TRUCK_MAINTENANCE_MANAGE')")
  public String edit(@PathVariable Long id, Model model) {
    model.addAttribute("trucks", trucks.findAll(Sort.by("licensePlate")));
    if (!model.containsAttribute("record"))
      model.addAttribute("record", repository.findById(id).orElseThrow());
    return "truck-maintenance/form";
  }

  @PostMapping("/save")
  @PreAuthorize("hasRole('ADMIN') or hasAuthority('TRUCK_MAINTENANCE_MANAGE')")
  public String save(@RequestParam(required = false) Long recordId, @ModelAttribute TruckMaintenance record,
      @RequestParam(required = false) Long truckId, Authentication auth, RedirectAttributes flash) {
    try {
      var selected = new sv.timdev.entity.Truck();
      selected.setId(truckId);
      record.setTruck(selected);
      service.save(recordId, record, auth.getName());
      flash.addFlashAttribute("success", "Record saved.");
    } catch (IllegalArgumentException | org.springframework.dao.DataIntegrityViolationException e) {
      flash.addFlashAttribute("error",
          e instanceof org.springframework.dao.DataIntegrityViolationException
              ? "This record conflicts with existing data. Refresh and try again."
              : e.getMessage());
      record.setId(recordId);
      flash.addFlashAttribute("record", record);
      return recordId == null ? "redirect:/truck-maintenance/new" : "redirect:/truck-maintenance/" + recordId + "/edit";
    }
    return "redirect:/truck-maintenance";
  }

  @GetMapping("/import-modal")
  @PreAuthorize("hasRole('ADMIN') or hasAuthority('TRUCK_MAINTENANCE_MANAGE')")
  public String importModal() {
    return "truck-maintenance/import-modal :: form";
  }

  @PostMapping("/import")
  @PreAuthorize("hasRole('ADMIN') or hasAuthority('TRUCK_MAINTENANCE_MANAGE')")
  public String upload(@RequestParam MultipartFile file, RedirectAttributes flash, Authentication auth) {
    try {
      if (file.isEmpty() || file.getSize() > 10 * 1024 * 1024)
        throw new IllegalArgumentException("Choose an Excel file up to 10 MB.");
      try (var stream = file.getInputStream()) {
        var result = service.importWorkbookWithResult(stream, auth.getName());
        flash.addFlashAttribute("success", result.inserted() + " records imported as Closed.");
      }
    } catch (Exception e) {
      flash.addFlashAttribute("error",
          e instanceof org.springframework.dao.DataIntegrityViolationException
              ? "Another request saved the same data during import. Nothing was imported. Please retry."
              : "Import failed: " + e.getMessage());
    }
    return "redirect:/truck-maintenance";
  }

  @PostMapping(value = "/import/ajax", produces = "application/json")
  @PreAuthorize("hasRole('ADMIN') or hasAuthority('TRUCK_MAINTENANCE_MANAGE')")
  @ResponseBody
  public org.springframework.http.ResponseEntity<?> importAjax(@RequestParam MultipartFile file, Authentication auth) {
    try {
      if (file.isEmpty() || file.getSize() > 10 * 1024 * 1024)
        throw new IllegalArgumentException("Choose an Excel file up to 10 MB.");
      try (var stream = file.getInputStream()) {
        var result = service.importWorkbookWithResult(stream, auth.getName());
        return org.springframework.http.ResponseEntity.ok(java.util.Map.of("message",
            result.inserted() + " records imported as Closed.", "inserted", result.inserted()));
      }
    } catch (Exception e) {
      String message = e instanceof org.springframework.dao.DataIntegrityViolationException
          ? "Another request saved the same data. Nothing was imported. Please retry."
          : e.getMessage();
      return org.springframework.http.ResponseEntity.badRequest()
          .body(java.util.Map.of("message", message == null ? "Import rejected. No records imported." : message));
    }
  }

  @PostMapping("/{id}/status")
  @PreAuthorize(OPEN_PERMISSION)
  public String status(@PathVariable Long id, @RequestParam TruckMaintenanceStatus status,
      @RequestParam(defaultValue = "") String reason,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
      @RequestParam(defaultValue = "records") String returnTo, Authentication auth, RedirectAttributes flash) {
    try {
      service.changeStatus(id, status, reason, date, auth.getName(), canManage(auth));
      flash.addFlashAttribute("success", "Status updated.");
    } catch (IllegalArgumentException | IllegalStateException e) {
      flash.addFlashAttribute("error", e.getMessage());
    }
    return canManage(auth) ? "redirect:/truck-maintenance" : "redirect:/truck-maintenance/change-status";
  }

  @PostMapping("/{id}/delete")
  @PreAuthorize("hasRole('ADMIN') or hasAuthority('TRUCK_MAINTENANCE_MANAGE')")
  public String delete(@PathVariable Long id, RedirectAttributes flash) {
    service.deleteSelected(java.util.List.of(id));
    flash.addFlashAttribute("success", "Record deleted.");
    return "redirect:/truck-maintenance";
  }

  @GetMapping("/{id}/status-modal")
  @PreAuthorize(OPEN_PERMISSION)
  public String statusModal(@PathVariable Long id, Model model, Authentication auth) {
    var record = repository.findById(id).orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
        org.springframework.http.HttpStatus.NOT_FOUND, "Maintenance record not found."));
    if (!canManage(auth) && record.getStatus() != TruckMaintenanceStatus.CLOSED)
      throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,
          "This request is already opened. Refresh the records.");
    model.addAttribute("record", record);
    model.addAttribute("admin", canManage(auth));
    return "truck-maintenance/status-modal :: form";
  }

  @PostMapping(value = "/{id}/status/ajax", produces = "application/json")
  @ResponseBody
  @PreAuthorize(OPEN_PERMISSION)
  public org.springframework.http.ResponseEntity<?> statusAjax(@PathVariable Long id,
      @RequestParam TruckMaintenanceStatus status, @RequestParam(defaultValue = "") String reason,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
      Authentication auth) {
    try {
      service.changeStatus(id, status, reason, date, auth.getName(), canManage(auth));
      return org.springframework.http.ResponseEntity.ok(java.util.Map.of("message",
          "Maintenance status updated successfully.", "recordId", id, "status", status.name()));
    } catch (IllegalArgumentException e) {
      return org.springframework.http.ResponseEntity.badRequest().body(java.util.Map.of("message", e.getMessage()));
    } catch (IllegalStateException e) {
      return org.springframework.http.ResponseEntity.status(409).body(java.util.Map.of("message", e.getMessage()));
    } catch (java.util.NoSuchElementException e) {
      return org.springframework.http.ResponseEntity.status(404)
          .body(java.util.Map.of("message", "Maintenance record not found."));
    }
  }

  @GetMapping("/{id}/opening-details")
  @PreAuthorize("hasRole('ADMIN') or hasAuthority('TRUCK_MAINTENANCE_MANAGE') or hasAuthority('TRUCK_MAINTENANCE_ACCESS') or hasAuthority('TRUCK_MAINTENANCE_OPENED_ACCESS')")
  public String openingDetails(@PathVariable Long id, Model model, Authentication auth) {
    var record = repository.findById(id).orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
        org.springframework.http.HttpStatus.NOT_FOUND, "Maintenance record not found."));
    if (!canViewRecords(auth) && record.getStatus() != TruckMaintenanceStatus.OPENED)
      throw new org.springframework.security.access.AccessDeniedException("This record is not opened.");
    model.addAttribute("record", record);
    return "truck-maintenance/opening-details :: details";
  }

  private boolean canViewOpened(Authentication auth) {
    return canManage(auth)
        || auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("TRUCK_MAINTENANCE_OPENED_ACCESS"));
  }

  private boolean canViewRecords(Authentication auth) {
    return canManage(auth) || auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("TRUCK_MAINTENANCE_ACCESS"));
  }

  private boolean canChangeStatus(Authentication auth) {
    return canManage(auth)
        || auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("TRUCK_MAINTENANCE_CHANGE_STATUS"));
  }

  private boolean canManage(Authentication auth) {
    return auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN") || a.getAuthority().equals("TRUCK_MAINTENANCE_MANAGE"));
  }
}
