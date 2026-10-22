package sv.timdev.controller;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.Principal;
import java.time.LocalDate;
import java.util.Locale;

import jakarta.validation.Valid;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import sv.timdev.dto.FuelLoanRequest;
import sv.timdev.service.FuelLoanService;

@Controller
@RequestMapping("/fuel-loans")
@PreAuthorize("hasAuthority('FUEL_LOAN_MANAGE')")
public class FuelLoanController {
    private final FuelLoanService service;
    public FuelLoanController(FuelLoanService service) { this.service = service; }

    @GetMapping
    public String index(@RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "0") int page, Model model) {
        if (!model.containsAttribute("fuelLoan")) {
            FuelLoanRequest form = new FuelLoanRequest();
            form.setDate(LocalDate.now());
            model.addAttribute("fuelLoan", form);
        }
        FuelLoanRequest form = (FuelLoanRequest) model.getAttribute("fuelLoan");
        model.addAttribute("selectedTruck", service.truckOption(form.getTruckId()));
        var items = service.list(q, page);
        model.addAttribute("items", items);
        model.addAttribute("deleteBlockedLoanIds", service.deletionBlockedLoanIds(
                items.getContent().stream().map(sv.timdev.entity.FuelLoan::getId).toList()));
        model.addAttribute("query", q);
        return "fuel-loans/index";
    }

    @ResponseBody
    @GetMapping("/trucks")
    public java.util.Map<String, Object> trucks(@RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "1") int page) {
        var result = service.searchTrucks(q, Math.max(0, page - 1));
        return java.util.Map.of("results", result.getContent(),
                "pagination", java.util.Map.of("more", result.hasNext()));
    }

    @PostMapping("/add")
    public String add(@Valid @ModelAttribute("fuelLoan") FuelLoanRequest request, BindingResult binding,
            Principal principal, Model model, RedirectAttributes redirect) {
        if (binding.hasErrors()) return index("", 0, model);
        try {
            service.create(request, principal.getName());
        } catch (IllegalArgumentException exception) {
            binding.rejectValue("truckId", "invalid", exception.getMessage());
            return index("", 0, model);
        }
        redirect.addFlashAttribute("success", "Fuel loan added successfully.");
        return "redirect:/fuel-loans";
    }

    @ResponseBody
    @GetMapping("/usage/{id}")
    public ResponseEntity<?> usage(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(service.usageDetails(id));
        } catch (IllegalArgumentException exception) {
            return ResponseEntity.status(404).body(java.util.Map.of("error", exception.getMessage()));
        }
    }

    @GetMapping("/edit/{id}")
    public String edit(@PathVariable Long id, Model model, RedirectAttributes redirect) {
        try {
            model.addAttribute("fuelLoan", service.editForm(id));
            model.addAttribute("editingId", id);
            return index("", 0, model);
        } catch (IllegalArgumentException exception) {
            redirect.addFlashAttribute("error", exception.getMessage());
            return "redirect:/fuel-loans";
        }
    }

    @PostMapping("/edit/{id}")
    public String update(@PathVariable Long id, @Valid @ModelAttribute("fuelLoan") FuelLoanRequest request,
            BindingResult binding, Principal principal, Model model, RedirectAttributes redirect) {
        model.addAttribute("editingId", id);
        if (binding.hasErrors()) return index("", 0, model);
        try {
            service.update(id, request, principal.getName());
        } catch (IllegalArgumentException exception) {
            model.addAttribute("error", exception.getMessage());
            return index("", 0, model);
        }
        redirect.addFlashAttribute("success", "Fuel loan updated successfully.");
        return "redirect:/fuel-loans";
    }

    @PostMapping("/delete/{id}")
    public String delete(@PathVariable Long id, Principal principal, RedirectAttributes redirect) {
        try {
            service.delete(id, principal.getName());
            redirect.addFlashAttribute("success", "Fuel loan deleted successfully.");
        } catch (IllegalArgumentException exception) {
            redirect.addFlashAttribute("error", exception.getMessage());
        }
        return "redirect:/fuel-loans";
    }

    @PostMapping("/calculate/{id}")
    public String calculate(@PathVariable Long id, Principal principal, RedirectAttributes redirect) {
        try {
            service.calculateBalance(id, principal.getName());
            redirect.addFlashAttribute("success", "Fuel loan balances updated for this truck.");
        } catch (IllegalArgumentException exception) {
            redirect.addFlashAttribute("error", exception.getMessage());
        }
        return "redirect:/fuel-loans";
    }

    @PostMapping("/import")
    public String importExcel(@RequestParam("file") MultipartFile file, Principal principal, RedirectAttributes redirect) {
        String filename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
        if (file.isEmpty() || (!filename.endsWith(".xlsx") && !filename.endsWith(".xls"))) {
            redirect.addFlashAttribute("error", "Select a non-empty .xlsx or .xls file.");
        } else if (file.getSize() > 5 * 1024 * 1024) {
            redirect.addFlashAttribute("error", "Excel file must be no larger than 5 MB.");
        } else {
            try (var input = file.getInputStream()) {
                int count = service.importExcel(input, principal.getName());
                redirect.addFlashAttribute("success", "Imported " + count + " fuel loan records.");
            } catch (IllegalArgumentException exception) {
                redirect.addFlashAttribute("error", exception.getMessage());
            } catch (IOException | org.apache.poi.EncryptedDocumentException exception) {
                redirect.addFlashAttribute("error", "Unable to read workbook. Use a valid, unencrypted Excel file.");
            }
        }
        return "redirect:/fuel-loans";
    }

    @GetMapping("/template")
    public ResponseEntity<byte[]> template() throws IOException {
        try (var workbook = new XSSFWorkbook(); var output = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("Fuel Loans");
            var header = sheet.createRow(0);
            header.createCell(0).setCellValue("Date");
            header.createCell(1).setCellValue("License Plate");
            header.createCell(2).setCellValue("Quantity");
            sheet.setColumnWidth(2, 18 * 256);
            var quantityStyle = workbook.createCellStyle();
            quantityStyle.setDataFormat(workbook.createDataFormat().getFormat("0.00"));
            sheet.setDefaultColumnStyle(2, quantityStyle);
            sheet.setColumnWidth(0, 20 * 256);
            sheet.setColumnWidth(1, 25 * 256);
            var dateStyle = workbook.createCellStyle();
            dateStyle.setDataFormat(workbook.createDataFormat().getFormat("yyyy-mm-dd"));
            sheet.setDefaultColumnStyle(0, dateStyle);
            var plateStyle = workbook.createCellStyle();
            plateStyle.setDataFormat(workbook.createDataFormat().getFormat("@"));
            sheet.setDefaultColumnStyle(1, plateStyle);
            workbook.write(output);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=fuel-loans-template.xlsx")
                    .header(HttpHeaders.CONTENT_TYPE, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                    .body(output.toByteArray());
        }
    }
}
