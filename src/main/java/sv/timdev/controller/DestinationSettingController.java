package sv.timdev.controller;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.apache.commons.io.output.ByteArrayOutputStream;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.AllArgsConstructor;
import sv.timdev.dto.CustomUserDetails;
import sv.timdev.dto.DestinationSettingImportResult;
import sv.timdev.entity.DestinationSetting;
import sv.timdev.entity.User;
import sv.timdev.service.DestinationSettingService;
import sv.timdev.service.PermissionChecker;


@RequestMapping("/destination-settings")
@AllArgsConstructor
@Controller
public class DestinationSettingController {

    private DestinationSettingService service;

    private PermissionChecker permissionChecker;





    private long calculateEndIndex(int currentPage, int pageSizeNumber, long totalElements) {
        long endIndex = (long) currentPage * pageSizeNumber + pageSizeNumber;
        return Math.min(endIndex, totalElements);
    }


    @PreAuthorize("hasRole('ADMIN') or hasAuthority('DESTINATION_SETTINGS')")
    @GetMapping
    public Object index(
        @RequestParam(value = "search", defaultValue = "") String search,
        @RequestParam(value = "page", defaultValue = "0") int page,
        @RequestParam(value = "size", defaultValue = "200") String sizeParam,
        @RequestParam(value = "all", defaultValue = "false") boolean showAll,
        @RequestParam(value = "sortBy", defaultValue = "code") String sortBy,
        @RequestParam(value = "order", defaultValue = "desc") String order,
        @RequestParam(value = "export", required = false) String export,
        HttpServletResponse response,
        HttpServletRequest request,
        Model model) throws IOException
    {
        if (!"XMLHttpRequest".equals(request.getHeader("X-Requested-With")) && export == null) {
            return "destination-settings/index";
        }
        // Handle export request first
        if ("selected".equals(export)) {
            return handleExportSelected(request, response);
        } else if ("all".equals(export)) {
            return handleExportAll(response);
        }

        List<DestinationSetting> destinationPage;
        int totalPages = 1;
        long totalElements = 0;
        int size;

        boolean loadAll = showAll || "all".equalsIgnoreCase(sizeParam);
        if (loadAll) {
            size = Integer.MAX_VALUE;
        } else {
            try { size = Math.max(1, Math.min(1000, Integer.parseInt(sizeParam))); }
            catch (NumberFormatException ex) { size = 200; }
        }

        Sort.Direction direction = "asc".equalsIgnoreCase(order) ? Sort.Direction.ASC : Sort.Direction.DESC;

        String sortField;
        sortField = switch (sortBy) {
            case "code" -> "code";
            case "id" -> "id";
            case "name" -> "name";
            case "distance" -> "distance";
            default -> "id";
        };


        Sort sort = Sort.by(direction, sortField);
        if (!"id".equals(sortField)) sort = sort.and(Sort.by(direction, "id"));

        if (loadAll) {
            page = 0;
            destinationPage = service.getAllFiltered(search, sort);
            totalElements = destinationPage.size();
        } else {
            page = Math.max(0, page);
            Pageable pageable = PageRequest.of(page, size, sort);
            Page<DestinationSetting> withPage = service.getAllWithPageable(search, pageable, sort);
            if (page >= withPage.getTotalPages() && page > 0) {
                page = Math.max(0, withPage.getTotalPages() - 1);
                withPage = service.getAllWithPageable(search, PageRequest.of(page, size, sort), sort);
            }
            destinationPage = withPage.getContent();
            totalPages = withPage.getTotalPages();
            totalElements = withPage.getTotalElements();
        }

        // put everything into model
        model.addAttribute("data", destinationPage);
        model.addAttribute("totalElements", totalElements);
        model.addAttribute("currentPage", page);
        model.addAttribute("totalPages", totalPages);
        model.addAttribute("pageSize", loadAll ? "all" : String.valueOf(size));
        model.addAttribute("pageSizeNumber", size);
        model.addAttribute("search", search);
        model.addAttribute("showAll", showAll);
        model.addAttribute("sortBy", sortBy);
        model.addAttribute("order", order);

        model.addAttribute("endIndex", calculateEndIndex(page, size, totalElements));
        model.addAttribute("startIndex", (long) page * size + 1);

        return "destination-settings/index :: results";
    }

    @PreAuthorize("hasRole('ADMIN') or hasAuthority('DESTINATION_SETTINGS')")
    @GetMapping("/ajax/codes")
    @ResponseBody
    public DestinationSettingService.CodeOptions codes(@RequestParam(defaultValue = "0") int offset) {
        return service.codeOptions(offset);
    }

    @PreAuthorize("hasAuthority('DESTINATION_SETTINGS_VIEW_DETAILS')")
    @GetMapping("/ajax/details/{id}")
    public String details(@PathVariable Long id, Model model) {
        DestinationSetting setting = service.findById(id);
        if (setting == null) throw new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND);
        model.addAttribute("item", setting);
        return "destination-settings/details :: details";
    }

    @PreAuthorize("(#id == null and hasAuthority('DESTINATION_SETTINGS_CREATE')) or (#id != null and hasAuthority('DESTINATION_SETTINGS_UPDATE'))")
    @GetMapping("/ajax/editor")
    public String editor(@RequestParam(required = false) Long id, Model model) {
        DestinationSetting setting = id == null ? new DestinationSetting() : service.findById(id);
        if (setting == null) throw new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND);
        model.addAttribute("destination", setting);
        return "destination-settings/editor :: editor";
    }

    @PreAuthorize("(#id == null and hasAuthority('DESTINATION_SETTINGS_CREATE')) or (#id != null and hasAuthority('DESTINATION_SETTINGS_UPDATE'))")
    @PostMapping("/ajax/save")
    @ResponseBody
    public ResponseEntity<?> saveEditor(@RequestParam(required = false) Long id,
            @RequestParam(defaultValue = "") String code, @RequestParam(defaultValue = "true") boolean automatic,
            @RequestParam(defaultValue = "") String name, @RequestParam double distance,
            @AuthenticationPrincipal CustomUserDetails user) {
        try {
            DestinationSetting saved = service.saveFromEditor(id, code, automatic, name, distance, user.getUser());
            return ResponseEntity.ok(java.util.Map.of("message", "Destination " + saved.getCode() + " saved successfully."));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(java.util.Map.of("message", ex.getMessage()));
        } catch (org.springframework.dao.DataIntegrityViolationException ex) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(java.util.Map.of("message", "The code or name is already in use. Refresh available codes and try again."));
        }
    }

    @PreAuthorize("hasAuthority('DESTINATION_SETTINGS_DELETE')")
    @PostMapping("/ajax/delete/{id}")
    @ResponseBody
    public ResponseEntity<?> deleteEditor(@PathVariable Long id) {
        DestinationSetting setting = service.findById(id);
        if (setting == null) return ResponseEntity.status(HttpStatus.NOT_FOUND).body(java.util.Map.of("message", "Destination setting not found."));
        if (!setting.getDestinations().isEmpty()) return ResponseEntity.status(HttpStatus.CONFLICT).body(java.util.Map.of("message", "This setting is used by destination records and cannot be deleted."));
        try { service.deleteById(id); }
        catch (org.springframework.dao.DataIntegrityViolationException ex) { return ResponseEntity.status(HttpStatus.CONFLICT).body(java.util.Map.of("message", "This setting is in use and cannot be deleted.")); }
        return ResponseEntity.ok(java.util.Map.of("message", "Destination setting deleted."));
    }

    @PreAuthorize("hasAuthority('DESTINATION_SETTINGS_CREATE')")
    @GetMapping("/ajax/import")
    public String importEditor() { return "destination-settings/ajax-import :: editor"; }

    @PreAuthorize("hasAuthority('DESTINATION_SETTINGS_CREATE')")
    @PostMapping("/ajax/import")
    @ResponseBody
    public ResponseEntity<?> importAjax(@RequestParam MultipartFile file, @AuthenticationPrincipal CustomUserDetails user) {
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(java.util.Locale.ROOT);
        if (file.isEmpty() || !(name.endsWith(".xlsx") || name.endsWith(".xls"))) return ResponseEntity.badRequest().body(java.util.Map.of("message", "Choose an Excel .xlsx or .xls file."));
        try {
            var result = service.importExcel(file, user.getUser());
            return ResponseEntity.ok(java.util.Map.of("message", result.getImportedCount() + " destination settings imported.", "errors", result.getErrors()));
        } catch (Exception ex) { return ResponseEntity.badRequest().body(java.util.Map.of("message", "Import failed. Check the workbook and try again.")); }
    }

    // Export selected items
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('DESTINATION_SETTINGS')")
    @PostMapping("/export-selected")
    @ResponseBody
    public ResponseEntity<?> exportSelected(@RequestParam("selectedIds") String selectedIds, HttpServletResponse response) {
        try {
            List<Long> ids = Arrays.stream(selectedIds.split(","))
                    .map(Long::parseLong)
                    .collect(Collectors.toList());

            List<DestinationSetting> destinations = service.findAllById(ids);

            // Create Excel workbook
            Workbook workbook = new XSSFWorkbook();
            Sheet sheet = workbook.createSheet("Selected Destinations");

            // Create header row
            Row headerRow = sheet.createRow(0);
            String[] headers = {"ID", "Code", "Destination", "Distance", "Created At"};
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
            }

            // Fill data
            int rowNum = 1;
            for (DestinationSetting destination : destinations) {
                Row row = sheet.createRow(rowNum++);
                row.createCell(0).setCellValue(destination.getId());
                row.createCell(1).setCellValue(destination.getCode());
                row.createCell(2).setCellValue(destination.getName());
                row.createCell(3).setCellValue(destination.getDistance());

                row.createCell(4).setCellValue(destination.getCreatedAt() != null ?
                    destination.getCreatedAt().toString() : "");
            }

            // Auto-size columns
            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
            }

            // Write to response
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            workbook.write(outputStream);
            workbook.close();

            byte[] bytes = outputStream.toByteArray();

            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=selected_destinations.xlsx")
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .body(bytes);

        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Error exporting data: " + e.getMessage());
        }
    }

    // Export all items
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('DESTINATION_SETTINGS')")
    @GetMapping("/export-all")
    public void exportAll(HttpServletResponse response) throws IOException {
        List<DestinationSetting> destinations = service.getAllFiltered("", Sort.by("id").ascending());

        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename=all_destinations.xlsx");

        Workbook workbook = new XSSFWorkbook();
        Sheet sheet = workbook.createSheet("All Destinations");

        // Create header row
        Row headerRow = sheet.createRow(0);
        String[] headers = {"ID", "Code", "Destination", "Distance", "Created At"};
        for (int i = 0; i < headers.length; i++) {
            Cell cell = headerRow.createCell(i);
            cell.setCellValue(headers[i]);
        }

        // Fill data
        int rowNum = 1;
        for (DestinationSetting destination : destinations) {
            Row row = sheet.createRow(rowNum++);
            row.createCell(0).setCellValue(destination.getId());
            row.createCell(1).setCellValue(destination.getCode());
            row.createCell(2).setCellValue(destination.getName());
            row.createCell(3).setCellValue(destination.getDistance());
            row.createCell(4).setCellValue(destination.getCreatedAt() != null ?
                destination.getCreatedAt().toString() : "");
        }

        // Auto-size columns
        for (int i = 0; i < headers.length; i++) {
            sheet.autoSizeColumn(i);
        }

        workbook.write(response.getOutputStream());
        workbook.close();
    }


    // Private helper methods for export
    private ResponseEntity<?> handleExportSelected(HttpServletRequest request, HttpServletResponse response) {
        String selectedIds = request.getParameter("selectedIds");
        if (selectedIds == null || selectedIds.isEmpty()) {
            return ResponseEntity.badRequest().body("No items selected for export");
        }

        // You can reuse the exportSelected method logic here
        // For simplicity, I'll redirect to the POST method
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .body("Use POST method for export");
    }

    private ResponseEntity<?> handleExportAll(HttpServletResponse response) throws IOException {
        exportAll(response);
        return null; // Response already handled
    }



    @GetMapping("/form")
    public String create(Model model, RedirectAttributes redirectAttributes) {
        if (!permissionChecker.has("DESTINATION_SETTINGS_CREATE")) {
            redirectAttributes.addFlashAttribute("error", "Oop!, You do not have permission to create a new destinations setting.");
            return "redirect:/destination-settings";
        }

        return "redirect:/destination-settings?create=true";
    }

    @GetMapping("/import")
    public String showImport(Model model, RedirectAttributes redirectAttributes) {
        if (!permissionChecker.has("DESTINATION_SETTINGS_CREATE")) {
            redirectAttributes.addFlashAttribute("error", "You do not have permission to import destination settings.");
            return "redirect:/destination-settings";
        }
        return "redirect:/destination-settings?import=true";
    }

    @PostMapping("/import")
    public String importExcel(
            @RequestParam("file") MultipartFile file,
            RedirectAttributes redirectAttributes,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        if (!permissionChecker.has("DESTINATION_SETTINGS_CREATE")) {
            redirectAttributes.addFlashAttribute("error", "You do not have permission to import destination settings.");
            return "redirect:/destination-settings";
        }

        String fileName = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
        if (file.isEmpty()) {
            redirectAttributes.addFlashAttribute("error", "Please choose an Excel file to import.");
            return "redirect:/destination-settings/import";
        }
        if (!fileName.endsWith(".xlsx") && !fileName.endsWith(".xls")) {
            redirectAttributes.addFlashAttribute("error", "Please upload an Excel file (.xlsx or .xls).");
            return "redirect:/destination-settings/import";
        }

        try {
            User user = userDetails == null ? null : userDetails.getUser();
            DestinationSettingImportResult importResult = service.importExcel(file, user);

            if (importResult.getImportedCount() > 0) {
                redirectAttributes.addFlashAttribute(
                    "success",
                    importResult.getImportedCount() + " destination" +
                        (importResult.getImportedCount() == 1 ? "" : "s") + " imported successfully."
                );
            }
            if (!importResult.getErrors().isEmpty()) {
                redirectAttributes.addFlashAttribute("errorCount", importResult.getErrors().size());
                redirectAttributes.addFlashAttribute("errorDetails", importResult.getErrors());
            }
            if (importResult.getImportedCount() == 0 && importResult.getErrors().isEmpty()) {
                redirectAttributes.addFlashAttribute("error", "No destination rows were found in the file.");
            }
        } catch (IllegalArgumentException exception) {
            redirectAttributes.addFlashAttribute("error", exception.getMessage());
        } catch (Exception exception) {
            redirectAttributes.addFlashAttribute("error", "Import failed. Please check the file and try again.");
        }

        return "redirect:/destination-settings/import";
    }

    @GetMapping("/import/template")
    public void downloadImportTemplate(HttpServletResponse response) throws IOException {
        if (!permissionChecker.has("DESTINATION_SETTINGS_CREATE")) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }

        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename=destination_import_template.xlsx");

        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Destinations");
            sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 2));

            CellStyle titleStyle = workbook.createCellStyle();
            titleStyle.setAlignment(HorizontalAlignment.CENTER);
            Font titleFont = workbook.createFont();
            titleFont.setBold(true);
            titleFont.setFontHeightInPoints((short) 14);
            titleStyle.setFont(titleFont);

            CellStyle headerStyle = workbook.createCellStyle();
            headerStyle.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());
            headerStyle.setFont(headerFont);
            headerStyle.setAlignment(HorizontalAlignment.CENTER);

            Row title = sheet.createRow(0);
            title.createCell(0).setCellValue("Import New Destination");
            title.getCell(0).setCellStyle(titleStyle);

            Row header = sheet.createRow(1);
            String[] columns = {"Code", "Destination", "Distance"};
            for (int column = 0; column < columns.length; column++) {
                Cell cell = header.createCell(column);
                cell.setCellValue(columns[column]);
                cell.setCellStyle(headerStyle);
            }

            Row example = sheet.createRow(2);
            example.createCell(0).setCellValue("D-3844");
            example.createCell(1).setCellValue("Phnom Penh - Siem Reap");
            example.createCell(2).setCellValue(320);

            sheet.setColumnWidth(0, 18 * 256);
            sheet.setColumnWidth(1, 60 * 256);
            sheet.setColumnWidth(2, 18 * 256);
            sheet.createFreezePane(0, 2);

            workbook.write(response.getOutputStream());
        }
    }

    @GetMapping("/edit/{id}")
    public String edit(@PathVariable Long id, Model model, RedirectAttributes redirectAttributes) {
        if (!permissionChecker.has("DESTINATION_SETTINGS_UPDATE")) {
            redirectAttributes.addFlashAttribute("error", "Oop!, You do not have permission to create a new destinations setting.");
            return "redirect:/destination-settings";
        }
        DestinationSetting setting = service.findById(id);
        // if(setting != null && !setting.getDestinations().isEmpty()) {
        //     redirectAttributes.addFlashAttribute("error", "Destination Setting " + setting.getCode() +" and " + setting.getName() +" can not editable .!");
        //     return "redirect:/destination-settings";
        // }
        return "redirect:/destination-settings?edit=" + id;
    }


    @PreAuthorize("(#destination.id == null and hasAuthority('DESTINATION_SETTINGS_CREATE')) or (#destination.id != null and hasAuthority('DESTINATION_SETTINGS_UPDATE'))")
    @PostMapping("/store")
    public String store(
            @ModelAttribute DestinationSetting destination,
            BindingResult result,
            RedirectAttributes redirectAttributes,
            @AuthenticationPrincipal CustomUserDetails userDetails
    ) {

        try {
            service.saveFromEditor(destination.getId(), destination.getCode(),
                    destination.getId() == null && (destination.getCode() == null || destination.getCode().isBlank()),
                    destination.getName(), destination.getDistance(), userDetails.getUser());
            redirectAttributes.addFlashAttribute("success", "Destination saved successfully!");
        } catch (IllegalArgumentException | org.springframework.dao.DataIntegrityViolationException ex) {
            redirectAttributes.addFlashAttribute("error", "The code, destination name, or distance is invalid or already in use.");
        }
        return "redirect:/destination-settings";
    }




    @GetMapping("/delete/{id}")
    public String delete(@PathVariable("id") Long id, RedirectAttributes redirectAttributes) {
        if (!permissionChecker.has("DESTINATION_SETTINGS_DELETE")) {
            redirectAttributes.addFlashAttribute("error", "Oop!, You do not have permission to create a new destinations setting.");
            return "redirect:/destination-settings";
        }
        DestinationSetting setting = service.findById(id);
        if(setting != null && !setting.getDestinations().isEmpty()) {
            redirectAttributes.addFlashAttribute("error", "Destination Setting " + setting.getCode() +" and " + setting.getName() +" can not deletable .!");
            return "redirect:/destination-settings";
        } else {
            service.deleteById(id);
            redirectAttributes.addFlashAttribute("success", "Destination Setting " + setting.getCode() +" and " + setting.getName() +" successfully deleted.!");
        }

        return "redirect:/destination-settings";
    }



}
