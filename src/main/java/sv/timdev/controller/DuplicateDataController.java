package sv.timdev.controller;

import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import sv.timdev.dto.CustomUserDetails;
import sv.timdev.dto.DuplicateDataPage;
import sv.timdev.enums.RoleType;
import sv.timdev.repository.DuplicateDataRepository;
import sv.timdev.repository.DuplicateDataRepository.Fleet;
import sv.timdev.service.DuplicateDataService;

@Controller
@RequestMapping("/duplicate-data")
@PreAuthorize("hasAuthority('DUPLICATE_DATA_ACCESS')")
public class DuplicateDataController {
    private final DuplicateDataService service;
    public DuplicateDataController(DuplicateDataService service) { this.service = service; }
    @GetMapping
    public String index(Model model, @AuthenticationPrincipal CustomUserDetails user) {
        model.addAttribute("canManage", user != null && user.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("DUPLICATE_DATA_REVIEW")));
        return "duplicate-data/index";
    }
    @GetMapping("/data") @ResponseBody
    public DuplicateDataPage data(@RequestParam(defaultValue = "1") int mode,
            @RequestParam(defaultValue = "BIG") Fleet fleet,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(defaultValue = "") String query, @RequestParam(defaultValue = "") String licensePlate, @RequestParam(defaultValue = "PENDING") String status,
            @RequestParam(defaultValue = "ALL") String checkStatus, @RequestParam(defaultValue = "PENDING") String clearStatus) {
        return service.list(new DuplicateDataRepository.Filter(mode, startDate, endDate, query, status, checkStatus, clearStatus, licensePlate, fleet), page, size);
    }
    @GetMapping("/export")
    public void export(@RequestParam(defaultValue = "1") int mode,
            @RequestParam(defaultValue = "BIG") Fleet fleet,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(defaultValue = "") String query, @RequestParam(defaultValue = "") String licensePlate,
            @RequestParam(defaultValue = "PENDING") String status, @RequestParam(defaultValue = "ALL") String checkStatus,
            @RequestParam(defaultValue = "PENDING") String clearStatus, @RequestParam(defaultValue = "page") String scope,
            jakarta.servlet.http.HttpServletResponse response) throws java.io.IOException {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename=duplicate-data-" + LocalDate.now() + ".xlsx");
        response.setHeader("Cache-Control", "no-store");
        service.exportExcel(new DuplicateDataRepository.Filter(mode, startDate, endDate, query, status, checkStatus, clearStatus, licensePlate, fleet),
                page, size, scope, response.getOutputStream());
    }

    @PostMapping("/small/{id}/check") @ResponseBody @PreAuthorize("hasAuthority('DUPLICATE_DATA_REVIEW')")
    public DuplicateDataPage.Row checkSmall(@PathVariable Long id, @RequestParam int mode,
            @AuthenticationPrincipal CustomUserDetails user) { return service.review(id, mode, false, user.getUser(), Fleet.SMALL); }
    @PostMapping("/small/{id}/clear") @ResponseBody @PreAuthorize("hasAuthority('DUPLICATE_DATA_REVIEW')")
    public DuplicateDataPage.Row clearSmall(@PathVariable Long id, @RequestParam int mode,
            @AuthenticationPrincipal CustomUserDetails user) { return service.review(id, mode, true, user.getUser(), Fleet.SMALL); }
    @PostMapping("/{id}/check") @ResponseBody @PreAuthorize("hasAuthority('DUPLICATE_DATA_REVIEW')")
    public DuplicateDataPage.Row check(@PathVariable Long id, @RequestParam(defaultValue = "1") int mode,
            @AuthenticationPrincipal CustomUserDetails user) { return service.review(id, mode, false, user.getUser()); }
    @PostMapping("/{id}/clear") @ResponseBody @PreAuthorize("hasAuthority('DUPLICATE_DATA_REVIEW')")
    public DuplicateDataPage.Row clear(@PathVariable Long id, @RequestParam(defaultValue = "1") int mode,
            @AuthenticationPrincipal CustomUserDetails user) { return service.review(id, mode, true, user.getUser()); }
}
