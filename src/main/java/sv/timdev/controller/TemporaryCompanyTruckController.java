package sv.timdev.controller;

import java.io.IOException;
import java.time.LocalDate;
import sv.timdev.dto.TemporaryTruckSyncMatch;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import sv.timdev.dto.CustomUserDetails;
import sv.timdev.dto.Status;
import sv.timdev.dto.TemporaryCompanyTruckRequestDTO;
import sv.timdev.entity.TemporaryCompanyTruck;
import sv.timdev.repository.DestinationSettingRepository;
import sv.timdev.service.TemporaryCompanyTruckService;
import sv.timdev.service.TruckService;
import sv.timdev.util.CompanyTruckImportTemplate;
import sv.timdev.util.TemporaryCompanyTruckExcelReader;

@Controller
@RequestMapping("/temporary/company-trucks")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('TEMPORARY_COMPANY_TRUCK_ACCESS')")
public class TemporaryCompanyTruckController {
    private static final String BASE = "/temporary/company-trucks";
    private final TemporaryCompanyTruckService service;
    private final TruckService truckService;
    private final DestinationSettingRepository settingRepository;

    public TemporaryCompanyTruckController(TemporaryCompanyTruckService service, TruckService truckService,
            DestinationSettingRepository settingRepository) {
        this.service = service;
        this.truckService = truckService;
        this.settingRepository = settingRepository;
    }

    @GetMapping
    public String index(Model model,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") String size,
            @RequestParam(required = false) String query,
            @RequestParam(required = false) @DateTimeFormat(pattern = "MMM dd, yyyy") LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(pattern = "MMM dd, yyyy") LocalDate endDate,
            RedirectAttributes redirectAttributes) {
        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            redirectAttributes.addFlashAttribute("error", "Start date cannot be after end date");
            return "redirect:" + BASE;
        }
        Sort sort = Sort.by(Sort.Direction.DESC, "id");
        int pageSize = 20;
        boolean all = "all".equalsIgnoreCase(size);
        if (!all) {
            try {
                pageSize = Math.max(1, Math.min(200, Integer.parseInt(size)));
            } catch (NumberFormatException ignored) {
                pageSize = 20;
            }
        }
        page = all ? 0 : Math.max(0, page);
        Pageable pageable = all ? Pageable.unpaged(sort) : PageRequest.of(page, pageSize, sort);
        Page<TemporaryCompanyTruck> result = service.search(startDate, endDate, query, pageable);
        if (!all && page > 0 && page >= result.getTotalPages()) {
            page = Math.max(0, result.getTotalPages() - 1);
            result = service.search(startDate, endDate, query, PageRequest.of(page, pageSize, sort));
        }
        model.addAttribute("trucks", result.getContent());
        model.addAttribute("currentPage", page);
        model.addAttribute("totalPages", result.getTotalPages());
        model.addAttribute("pageSize", all ? "all" : String.valueOf(pageSize));
        model.addAttribute("totalElements", result.getTotalElements());
        model.addAttribute("startIndex", result.isEmpty() ? 0 : (long) page * pageSize + 1);
        model.addAttribute("endIndex", all ? result.getTotalElements()
                : Math.min((long) (page + 1) * pageSize, result.getTotalElements()));
        model.addAttribute("query", query);
        model.addAttribute("startDate", startDate);
        model.addAttribute("endDate", endDate);
        return "temporary/company-trucks/index";
    }

    @GetMapping("/sync/matches")
    @ResponseBody
    public TemporaryTruckSyncMatch.Preview previewSync() {
        return service.previewPendingSync();
    }

    @PostMapping("/sync/{temporaryId}/deduct")
    @ResponseBody
    public TemporaryTruckSyncMatch deductSync(@PathVariable Long temporaryId,
            @RequestParam Long companyId, @AuthenticationPrincipal CustomUserDetails userDetails) {
        return service.deductPendingMatch(temporaryId, companyId, userDetails.getUser());
    }

    @GetMapping("/create")
    public String create(@RequestParam(name = "truck_id", required = false) Long truckId, Model model) {
        TemporaryCompanyTruckRequestDTO dto = new TemporaryCompanyTruckRequestDTO();
        dto.setDate(LocalDate.now());
        dto.setTruckId(truckId);
        model.addAttribute("truckDto", dto);
        return form(model);
    }

    @GetMapping("/edit/{id}")
    @PreAuthorize("hasRole('ADMIN') or (hasAuthority('TEMPORARY_COMPANY_TRUCK_ACCESS') and hasAuthority('TEMPORARY_COMPANY_TRUCK_UPDATE'))")
    public String edit(@PathVariable Long id, Model model) {
        model.addAttribute("truckDto", service.getForm(id));
        return form(model);
    }

    @PostMapping("/save")
    @PreAuthorize("hasRole('ADMIN') or (hasAuthority('TEMPORARY_COMPANY_TRUCK_ACCESS') and (#dto.id == null or hasAuthority('TEMPORARY_COMPANY_TRUCK_UPDATE')))")
    public String save(@Valid @ModelAttribute("truckDto") TemporaryCompanyTruckRequestDTO dto,
            BindingResult errors, @AuthenticationPrincipal CustomUserDetails userDetails,
            Model model, RedirectAttributes redirectAttributes) {
        if (errors.hasErrors()) {
            return form(model);
        }
        try {
            service.saveForm(dto, userDetails.getUser());
        } catch (IllegalArgumentException ex) {
            errors.reject("invalidEntry", ex.getMessage());
            return form(model);
        }
        redirectAttributes.addFlashAttribute("success", "Temporary company truck entry saved successfully");
        return "redirect:" + BASE;
    }

    private String form(Model model) {
        model.addAttribute("trucks", truckService.getAll());
        model.addAttribute("destinationSettings", settingRepository.findAll(Sort.by("name")));
        model.addAttribute("statuses", Status.values());
        return "temporary/company-trucks/form";
    }

    @PostMapping("/delete/{id}")
    @PreAuthorize("hasRole('ADMIN') or (hasAuthority('TEMPORARY_COMPANY_TRUCK_ACCESS') and hasAuthority('TEMPORARY_COMPANY_TRUCK_DELETE'))")
    public String delete(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        service.delete(id);
        redirectAttributes.addFlashAttribute("success", "Temporary company truck entry deleted successfully");
        return "redirect:" + BASE;
    }

    @GetMapping("/import")
    public String importForm() {
        return "temporary/company-trucks/import";
    }

    @GetMapping("/import/template")
    public void template(HttpServletResponse response) throws IOException {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename=temporary_company_trucks_import_template.xlsx");
        CompanyTruckImportTemplate.writeTemporaryBigTrucks(response.getOutputStream());
    }

    @PostMapping("/import")
    public String importExcel(@RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal CustomUserDetails userDetails, RedirectAttributes redirectAttributes) {
        int successCount = 0;
        List<String> errors = new ArrayList<>();
        try {
            var rows = TemporaryCompanyTruckExcelReader.read(file);
            for (var row : rows) {
                if (row.error() != null) {
                    errors.add("Row " + row.number() + ": " + row.error());
                    continue;
                }
                try {
                    service.saveImport(row.dto(), userDetails.getUser());
                    successCount++;
                } catch (Exception ex) {
                    errors.add("Row " + row.number() + " (" + row.dto().getLicensePlate() + "): " + ex.getMessage());
                }
            }
            if (rows.isEmpty()) {
                redirectAttributes.addFlashAttribute("error", "No data rows found. Enter records starting at row 6.");
            }
        } catch (Exception ex) {
            redirectAttributes.addFlashAttribute("error", "Import failed: " + ex.getMessage());
        }
        if (successCount > 0) {
            redirectAttributes.addFlashAttribute("success", "Imported successfully: " + successCount + " rows");
        }
        if (!errors.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorCount", errors.size());
            redirectAttributes.addFlashAttribute("errorDetails", errors);
        }
        return "redirect:" + BASE + "/import";
    }
}
