package sv.timdev.controller;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.security.Principal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import sv.timdev.dto.FuelLoanRequest;
import sv.timdev.entity.FuelLoan;
import sv.timdev.enums.FuelLoanStatus;
import sv.timdev.service.FuelLoanService;
import sv.timdev.service.TruckIndexOperations;

@Controller
@RequestMapping("/fuel-loans")
@PreAuthorize("hasAuthority('FUEL_LOAN_MANAGE')")
public class FuelLoanController {
    private final FuelLoanService service;

    public FuelLoanController(FuelLoanService service) {
        this.service = service;
    }

    public record Selection(List<Long> ids) {}

    @GetMapping({"", "/data"})
    public String index(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") String size,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) @DateTimeFormat(pattern = "MMM dd, yyyy") LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(pattern = "MMM dd, yyyy") LocalDate endDate,
            @RequestParam(required = false) FuelLoanStatus status,
            @RequestParam(required = false) String export,
            HttpServletRequest request,
            HttpServletResponse response,
            Model model) throws IOException {

        boolean dataRequest = request != null && request.getServletPath() != null && request.getServletPath().endsWith("/data");
        boolean shell = !dataRequest && export == null;

        if (!model.containsAttribute("fuelLoan")) {
            FuelLoanRequest form = new FuelLoanRequest();
            form.setDate(LocalDate.now());
            model.addAttribute("fuelLoan", form);
        }
        FuelLoanRequest form = (FuelLoanRequest) model.getAttribute("fuelLoan");
        if (form != null && form.getTruckId() != null) {
            model.addAttribute("selectedTruck", service.truckOption(form.getTruckId()));
        }

        model.addAttribute("statuses", FuelLoanStatus.values());
        model.addAttribute("status", status);
        model.addAttribute("query", q);
        model.addAttribute("startDate", startDate);
        model.addAttribute("endDate", endDate);
        model.addAttribute("pageSize", size);

        if (shell) {
            model.addAttribute("ajaxShell", true);
            model.addAttribute("currentPage", Math.max(0, page));
            return "fuel-loans/index";
        }

        model.addAttribute("ajaxShell", false);
        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Start date cannot be after end date.");
        }

        boolean fetchAll = "all".equalsIgnoreCase(size);
        int pageSizeNum = TruckIndexOperations.pageSize(size);
        page = Math.max(0, page);
        Sort sort = Sort.by(Sort.Direction.DESC, "date", "id");
        Pageable pageable = fetchAll ? Pageable.unpaged(sort) : PageRequest.of(page, pageSizeNum, sort);

        Page<FuelLoan> items = service.list(startDate, endDate, q, status, pageable);
        if (!fetchAll && page > 0 && page >= items.getTotalPages()) {
            page = Math.max(0, items.getTotalPages() - 1);
            items = service.list(startDate, endDate, q, status, PageRequest.of(page, pageSizeNum, sort));
        }

        if ("excel".equalsIgnoreCase(export)) {
            exportFuelLoansToExcel(items.getContent(), response);
            return null;
        }

        long totalElements = fetchAll ? items.getNumberOfElements() : items.getTotalElements();
        int totalPages = fetchAll ? 1 : items.getTotalPages();
        long startIndex = totalElements == 0 ? 0 : fetchAll ? 1 : (long) page * pageSizeNum + 1;
        long endIndex = fetchAll ? totalElements : Math.min((long) page * pageSizeNum + pageSizeNum, totalElements);

        model.addAttribute("items", items);
        model.addAttribute("loans", items.getContent());
        model.addAttribute("currentPage", page);
        model.addAttribute("totalPages", totalPages);
        model.addAttribute("pageSizeNumber", pageSizeNum);
        model.addAttribute("startIndex", startIndex);
        model.addAttribute("endIndex", endIndex);
        model.addAttribute("totalElements", totalElements);

        int paginationStart = Math.max(0, Math.min(page - 2, Math.max(0, totalPages - 5)));
        model.addAttribute("paginationStart", paginationStart);
        model.addAttribute("paginationEnd", Math.min(totalPages - 1, paginationStart + 4));

        model.addAttribute("deleteBlockedLoanIds", service.deletionBlockedLoanIds(
                items.getContent().stream().map(FuelLoan::getId).toList()));

        return dataRequest ? "fuel-loans/index :: results" : "fuel-loans/index";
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
        if (binding.hasErrors()) {
            model.addAttribute("selectedTruck", service.truckOption(request.getTruckId()));
            model.addAttribute("statuses", FuelLoanStatus.values());
            model.addAttribute("pageSize", "20");
            model.addAttribute("ajaxShell", true);
            model.addAttribute("currentPage", 0);
            return "fuel-loans/index";
        }
        try {
            service.create(request, principal.getName());
        } catch (IllegalArgumentException exception) {
            binding.rejectValue("truckId", "invalid", exception.getMessage());
            model.addAttribute("selectedTruck", service.truckOption(request.getTruckId()));
            model.addAttribute("statuses", FuelLoanStatus.values());
            model.addAttribute("pageSize", "20");
            model.addAttribute("ajaxShell", true);
            model.addAttribute("currentPage", 0);
            return "fuel-loans/index";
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
            var form = service.editForm(id);
            model.addAttribute("fuelLoan", form);
            model.addAttribute("editingId", id);
            model.addAttribute("selectedTruck", service.truckOption(form.getTruckId()));
            model.addAttribute("statuses", FuelLoanStatus.values());
            model.addAttribute("pageSize", "20");
            model.addAttribute("ajaxShell", true);
            model.addAttribute("currentPage", 0);
            return "fuel-loans/index";
        } catch (IllegalArgumentException exception) {
            redirect.addFlashAttribute("error", exception.getMessage());
            return "redirect:/fuel-loans";
        }
    }

    @PostMapping("/edit/{id}")
    public String update(@PathVariable Long id, @Valid @ModelAttribute("fuelLoan") FuelLoanRequest request,
            BindingResult binding, Principal principal, Model model, RedirectAttributes redirect) {
        model.addAttribute("editingId", id);
        if (binding.hasErrors()) {
            model.addAttribute("selectedTruck", service.truckOption(request.getTruckId()));
            model.addAttribute("statuses", FuelLoanStatus.values());
            model.addAttribute("pageSize", "20");
            model.addAttribute("ajaxShell", true);
            model.addAttribute("currentPage", 0);
            return "fuel-loans/index";
        }
        try {
            service.update(id, request, principal.getName());
        } catch (IllegalArgumentException exception) {
            model.addAttribute("error", exception.getMessage());
            model.addAttribute("selectedTruck", service.truckOption(request.getTruckId()));
            model.addAttribute("statuses", FuelLoanStatus.values());
            model.addAttribute("pageSize", "20");
            model.addAttribute("ajaxShell", true);
            model.addAttribute("currentPage", 0);
            return "fuel-loans/index";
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

    @PostMapping("/ajax/export")
    public void ajaxExport(
            @RequestParam(defaultValue = "page") String scope,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") String size,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) @DateTimeFormat(pattern = "MMM dd, yyyy") LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(pattern = "MMM dd, yyyy") LocalDate endDate,
            @RequestParam(required = false) FuelLoanStatus status,
            @RequestBody(required = false) Selection selection,
            HttpServletResponse response) throws IOException {

        var ids = selection == null ? List.<Long>of() : selection.ids();
        List<FuelLoan> loans = service.exportLoans(startDate, endDate, q, status, scope, page, size, ids);
        exportFuelLoansToExcel(loans, response);
    }

    @ResponseBody
    @PostMapping("/ajax/delete")
    public ResponseEntity<?> ajaxDelete(@RequestBody Selection selection, Principal principal) {
        if (selection == null || selection.ids() == null || selection.ids().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("message", "No records selected for deletion."));
        }
        int count = service.deleteMultiple(selection.ids(), principal.getName());
        return ResponseEntity.ok(Map.of("message", count + " fuel loan records deleted.", "count", count));
    }

    void exportFuelLoansToExcel(List<FuelLoan> loans, HttpServletResponse response) throws IOException {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename=\"fuel_loans_report.xlsx\"");

        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Fuel Loans");

            CellStyle titleStyle = workbook.createCellStyle();
            Font titleFont = workbook.createFont();
            titleFont.setBold(true);
            titleFont.setFontHeightInPoints((short) 16);
            titleFont.setColor(IndexedColors.DARK_BLUE.getIndex());
            titleStyle.setFont(titleFont);
            titleStyle.setAlignment(HorizontalAlignment.CENTER);
            titleStyle.setVerticalAlignment(VerticalAlignment.CENTER);

            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setFontHeightInPoints((short) 11);
            headerFont.setColor(IndexedColors.WHITE.getIndex());
            headerStyle.setFont(headerFont);
            headerStyle.setAlignment(HorizontalAlignment.CENTER);
            headerStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            headerStyle.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerStyle.setBorderTop(BorderStyle.THIN);
            headerStyle.setBorderBottom(BorderStyle.THIN);
            headerStyle.setBorderLeft(BorderStyle.THIN);
            headerStyle.setBorderRight(BorderStyle.THIN);

            CellStyle dateStyle = workbook.createCellStyle();
            dateStyle.setAlignment(HorizontalAlignment.CENTER);
            dateStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            dateStyle.setBorderTop(BorderStyle.THIN);
            dateStyle.setBorderBottom(BorderStyle.THIN);
            dateStyle.setBorderLeft(BorderStyle.THIN);
            dateStyle.setBorderRight(BorderStyle.THIN);
            dateStyle.setDataFormat(workbook.createDataFormat().getFormat("yyyy-mm-dd"));

            CellStyle dateTimeStyle = workbook.createCellStyle();
            dateTimeStyle.setAlignment(HorizontalAlignment.CENTER);
            dateTimeStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            dateTimeStyle.setBorderTop(BorderStyle.THIN);
            dateTimeStyle.setBorderBottom(BorderStyle.THIN);
            dateTimeStyle.setBorderLeft(BorderStyle.THIN);
            dateTimeStyle.setBorderRight(BorderStyle.THIN);
            dateTimeStyle.setDataFormat(workbook.createDataFormat().getFormat("yyyy-mm-dd hh:mm"));

            CellStyle centerStyle = workbook.createCellStyle();
            centerStyle.setAlignment(HorizontalAlignment.CENTER);
            centerStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            centerStyle.setBorderTop(BorderStyle.THIN);
            centerStyle.setBorderBottom(BorderStyle.THIN);
            centerStyle.setBorderLeft(BorderStyle.THIN);
            centerStyle.setBorderRight(BorderStyle.THIN);

            CellStyle numberStyle = workbook.createCellStyle();
            numberStyle.setAlignment(HorizontalAlignment.RIGHT);
            numberStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            numberStyle.setBorderTop(BorderStyle.THIN);
            numberStyle.setBorderBottom(BorderStyle.THIN);
            numberStyle.setBorderLeft(BorderStyle.THIN);
            numberStyle.setBorderRight(BorderStyle.THIN);
            numberStyle.setDataFormat(workbook.createDataFormat().getFormat("#,##0.00"));

            CellStyle totalStyle = workbook.createCellStyle();
            Font totalFont = workbook.createFont();
            totalFont.setBold(true);
            totalStyle.setFont(totalFont);
            totalStyle.setAlignment(HorizontalAlignment.RIGHT);
            totalStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            totalStyle.setBorderTop(BorderStyle.THIN);
            totalStyle.setBorderBottom(BorderStyle.DOUBLE);
            totalStyle.setBorderLeft(BorderStyle.THIN);
            totalStyle.setBorderRight(BorderStyle.THIN);
            totalStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            totalStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            totalStyle.setDataFormat(workbook.createDataFormat().getFormat("#,##0.00"));

            CellStyle totalLabelStyle = workbook.createCellStyle();
            totalLabelStyle.setFont(totalFont);
            totalLabelStyle.setAlignment(HorizontalAlignment.CENTER);
            totalLabelStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            totalLabelStyle.setBorderTop(BorderStyle.THIN);
            totalLabelStyle.setBorderBottom(BorderStyle.DOUBLE);
            totalLabelStyle.setBorderLeft(BorderStyle.THIN);
            totalLabelStyle.setBorderRight(BorderStyle.THIN);
            totalLabelStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            totalLabelStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            String[] headers = {
                "No", "Date", "License Plate", "Quantity (L)", "Balance (L)", "Status", "Source", "Created By", "Created At"
            };

            Row titleRow = sheet.createRow(0);
            titleRow.setHeightInPoints(35);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue("Fuel Loans Report (របាយការណ៍ខ្ចីប្រេង)");
            titleCell.setCellStyle(titleStyle);
            sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, headers.length - 1));

            Row headerRow = sheet.createRow(2);
            headerRow.setHeightInPoints(26);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            BigDecimal totalQuantity = BigDecimal.ZERO;
            BigDecimal totalBalance = BigDecimal.ZERO;
            int rowIdx = 3;

            DateTimeFormatter dateFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd");
            DateTimeFormatter dtFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

            for (int i = 0; i < loans.size(); i++) {
                FuelLoan loan = loans.get(i);
                Row row = sheet.createRow(rowIdx++);
                row.setHeightInPoints(20);

                Cell c0 = row.createCell(0);
                c0.setCellValue(i + 1);
                c0.setCellStyle(centerStyle);

                Cell c1 = row.createCell(1);
                c1.setCellValue(loan.getDate() != null ? loan.getDate().format(dateFmt) : "");
                c1.setCellStyle(dateStyle);

                Cell c2 = row.createCell(2);
                c2.setCellValue(loan.getTruck() != null ? loan.getTruck().getLicensePlate() : "");
                c2.setCellStyle(centerStyle);

                Cell c3 = row.createCell(3);
                if (loan.getQuantity() != null) {
                    c3.setCellValue(loan.getQuantity().doubleValue());
                    totalQuantity = totalQuantity.add(loan.getQuantity());
                } else {
                    c3.setCellValue(0.0);
                }
                c3.setCellStyle(numberStyle);

                Cell c4 = row.createCell(4);
                if (loan.getBalance() != null) {
                    c4.setCellValue(loan.getBalance().doubleValue());
                    totalBalance = totalBalance.add(loan.getBalance());
                } else {
                    c4.setCellValue(0.0);
                }
                c4.setCellStyle(numberStyle);

                Cell c5 = row.createCell(5);
                c5.setCellValue(loan.getStatus() != null ? loan.getStatus().name() : "");
                c5.setCellStyle(centerStyle);

                Cell c6 = row.createCell(6);
                c6.setCellValue(loan.getSource() != null ? loan.getSource() : "");
                c6.setCellStyle(centerStyle);

                Cell c7 = row.createCell(7);
                c7.setCellValue(loan.getCreatedBy() != null ? loan.getCreatedBy() : "");
                c7.setCellStyle(centerStyle);

                Cell c8 = row.createCell(8);
                c8.setCellValue(loan.getCreatedAt() != null ? loan.getCreatedAt().format(dtFmt) : "");
                c8.setCellStyle(dateTimeStyle);
            }

            Row totalRow = sheet.createRow(rowIdx);
            totalRow.setHeightInPoints(24);
            for (int c = 0; c < headers.length; c++) {
                Cell cell = totalRow.createCell(c);
                cell.setCellStyle(totalLabelStyle);
            }
            totalRow.getCell(0).setCellValue("Total");
            sheet.addMergedRegion(new CellRangeAddress(rowIdx, rowIdx, 0, 2));

            Cell sumQty = totalRow.getCell(3);
            sumQty.setCellValue(totalQuantity.doubleValue());
            sumQty.setCellStyle(totalStyle);

            Cell sumBal = totalRow.getCell(4);
            sumBal.setCellValue(totalBalance.doubleValue());
            sumBal.setCellStyle(totalStyle);

            int[] widths = {8, 16, 18, 16, 16, 16, 14, 18, 22};
            for (int i = 0; i < widths.length; i++) {
                sheet.setColumnWidth(i, widths[i] * 256);
            }

            workbook.write(response.getOutputStream());
            response.flushBuffer();
        }
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<?> handleResponseStatus(ResponseStatusException ex) {
        return ResponseEntity.status(ex.getStatusCode()).body(Map.of("message", Objects.toString(ex.getReason(), "Request failed.")));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<?> handleIllegalArgument(IllegalArgumentException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("message", ex.getMessage()));
    }
}
