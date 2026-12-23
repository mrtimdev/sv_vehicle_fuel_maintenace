package sv.timdev.controller;

import sv.timdev.enums.ReviseStatus;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.servlet.http.HttpServletResponse;
import lombok.AllArgsConstructor;
import sv.timdev.dto.CompanySmallTruckRequestDTO;
import sv.timdev.dto.CustomUserDetails;
import sv.timdev.dto.Measurement;
import sv.timdev.dto.RequestStatus;
import sv.timdev.dto.Status;
import sv.timdev.service.TruckIndexOperations;
import sv.timdev.service.FuelDistanceSync;
import sv.timdev.entity.CompanySmallTruck;
import sv.timdev.entity.Truck;
import sv.timdev.entity.User;
import sv.timdev.service.CompanySmallTruckService;
import sv.timdev.service.DestinationService;
import sv.timdev.service.DestinationSettingService;
import sv.timdev.service.NotificationService;
import sv.timdev.service.TruckService;
import sv.timdev.service.TruckMaintenanceStatusService;
import sv.timdev.util.CompanyTruckImportTemplate;

@Controller
@RequestMapping("/company-small-trucks")
public class CompanySmallTruckController {
    private sv.timdev.service.FuelShiftService fuelShiftService;
    private sv.timdev.service.FuelLoanService fuelLoanService;

    private CompanySmallTruckService service;
    private TruckService truckService;

    private NotificationService notificationService;

    private DestinationService destinationService;
    private DestinationSettingService destinationSettingService;
    private TruckMaintenanceStatusService truckMaintenanceStatusService;
    private sv.timdev.service.TruckMaintenanceOperationGate maintenanceOperationGate;
    private sv.timdev.service.DriverAppBlockingOperationGate driverAppOperationGate;

    public CompanySmallTruckController(sv.timdev.service.FuelShiftService fuelShiftService,
            sv.timdev.service.FuelLoanService fuelLoanService, CompanySmallTruckService service,
            TruckService truckService, NotificationService notificationService,
            DestinationService destinationService, DestinationSettingService destinationSettingService,
            TruckMaintenanceStatusService truckMaintenanceStatusService,
            sv.timdev.service.TruckMaintenanceOperationGate maintenanceOperationGate) {
        this(fuelShiftService, fuelLoanService, service, truckService, notificationService,
                destinationService, destinationSettingService, truckMaintenanceStatusService,
                maintenanceOperationGate, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public CompanySmallTruckController(sv.timdev.service.FuelShiftService fuelShiftService,
            sv.timdev.service.FuelLoanService fuelLoanService, CompanySmallTruckService service,
            TruckService truckService, NotificationService notificationService,
            DestinationService destinationService, DestinationSettingService destinationSettingService,
            TruckMaintenanceStatusService truckMaintenanceStatusService,
            sv.timdev.service.TruckMaintenanceOperationGate maintenanceOperationGate,
            sv.timdev.service.DriverAppBlockingOperationGate driverAppOperationGate) {
        this.fuelShiftService = fuelShiftService;
        this.fuelLoanService = fuelLoanService;
        this.service = service;
        this.truckService = truckService;
        this.notificationService = notificationService;
        this.destinationService = destinationService;
        this.destinationSettingService = destinationSettingService;
        this.truckMaintenanceStatusService = truckMaintenanceStatusService;
        this.maintenanceOperationGate = maintenanceOperationGate;
        this.driverAppOperationGate = driverAppOperationGate;
    }

    @GetMapping({ "", "/data" })
    public Object index(Model model,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") String sizeParam,
            @RequestParam(value = "query", required = false) String query,
            @RequestParam(value = "startDate", required = false) @DateTimeFormat(pattern = "MMM dd, yyyy") LocalDate startDate,
            @RequestParam(value = "endDate", required = false) @DateTimeFormat(pattern = "MMM dd, yyyy") LocalDate endDate,
            @RequestParam(value = "status", required = false) Status status,
            @RequestParam(value = "syncStatus", required = false) FuelDistanceSync.State syncStatus,
            @RequestParam(value = "reviseStatus", required = false) sv.timdev.enums.ReviseStatus reviseStatus,
            @RequestParam(value = "clearStatus", required = false) sv.timdev.enums.ClearStatus clearStatus,
            @RequestParam(value = "export", required = false) String export,
            jakarta.servlet.http.HttpServletRequest request,
            HttpServletResponse response,
            RedirectAttributes redirectAttributes) throws IOException {

        if (syncStatus != null && !request.isUserInRole("ADMIN"))
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN);
        model.addAttribute("syncStatus", syncStatus);
        if (syncStatus != null) status = syncStatus.fuelStatus();
        model.addAttribute("reviseStatus", reviseStatus);
        model.addAttribute("clearStatus", clearStatus);
        boolean dataRequest = request.getServletPath().endsWith("/data");
        boolean shell = !dataRequest && export == null;
        if (shell) {
            model.addAttribute("ajaxShell", true);
            model.addAttribute("statuses", Status.values());
            model.addAttribute("status", status);
            model.addAttribute("query", query);
            model.addAttribute("startDate", startDate);
            model.addAttribute("endDate", endDate);
            model.addAttribute("currentPage", Math.max(0, page));
            model.addAttribute("pageSize", sizeParam);
            return "company-small-trucks/index";
        }
        model.addAttribute("ajaxShell", false);
        model.addAttribute("requestPathWithParams",
                "/company-small-trucks" + (request.getQueryString() == null ? "" : "?" + request.getQueryString()));
        var filter = new TruckIndexOperations.Filter(startDate, endDate, query, null, status,
                reviseStatus, clearStatus, syncStatus);

        // ===== SIZE / ALL =====
        boolean fetchAll = "all".equalsIgnoreCase(sizeParam);
        int size = sv.timdev.service.TruckIndexOperations.pageSize(sizeParam);
        page = Math.max(0, page);

        // ===== SORT =====
        Sort sort = Sort.by(Sort.Direction.DESC, "id");

        Pageable pageable = fetchAll
                ? Pageable.unpaged(sort)
                : PageRequest.of(page, size, sort);

        Page<CompanySmallTruck> resultPage = filter.smallPage(service, pageable);
        if (!fetchAll && page > 0 && page >= resultPage.getTotalPages()) {
            page = Math.max(0, resultPage.getTotalPages() - 1);
            resultPage = filter.smallPage(service, PageRequest.of(page, size, sort));
        }
        List<CompanySmallTruck> trucks = resultPage.getContent();

        int totalPages = fetchAll ? 1 : resultPage.getTotalPages();

        long totalElements = fetchAll
                ? trucks.size()
                : resultPage.getTotalElements();

        // ===== EXPORT =====
        if ("excel".equalsIgnoreCase(export)) {
            exportCompanySmallTrucksReportToExcel(trucks, response);
            return null;
        }

        // ===== INDEX =====
        long startIndex = totalElements == 0 ? 0 : fetchAll ? 1 : (long) page * size + 1;

        long endIndex = fetchAll
                ? totalElements
                : calculateEndIndex(page, size, totalElements);

        // ===== MODEL =====
        model.addAttribute("trucks", trucks);
        model.addAttribute("distanceSync", service.distanceStatus(trucks));
        model.addAttribute("currentPage", page);
        model.addAttribute("totalPages", totalPages);
        model.addAttribute("pageSize", sizeParam);
        model.addAttribute("pageSizeNumber", size);
        model.addAttribute("query", query);
        model.addAttribute("startDate", startDate);
        model.addAttribute("endDate", endDate);
        model.addAttribute("statuses", Status.values());
        model.addAttribute("status", status);
        model.addAttribute("startIndex", startIndex);
        model.addAttribute("endIndex", endIndex);
        model.addAttribute("totalElements", totalElements);
        int paginationStart = Math.max(0, Math.min(page - 2, Math.max(0, totalPages - 5)));
        model.addAttribute("paginationStart", paginationStart);
        model.addAttribute("paginationEnd", Math.min(totalPages - 1, paginationStart + 4));
        model.addAttribute("truckStatuses", truckMaintenanceStatusService.getStatuses(
                trucks.stream().map(data -> data.getTruck().getLicensePlate()).toList()));

        model.addAttribute("fuelLoanBalances", fuelLoanService.companySmallTruckBalances(trucks));
        return dataRequest ? "company-small-trucks/index :: results" : "company-small-trucks/index";
    }

    private long calculateEndIndex(int currentPage, int pageSizeNumber, long totalElements) {
        long endIndex = (long) currentPage * pageSizeNumber + pageSizeNumber;
        return Math.min(endIndex, totalElements);
    }

    @org.springframework.beans.factory.annotation.Autowired
    private sv.timdev.service.TruckQuickLinks quickLinks;

    @GetMapping(value = "/{token}/details", params = "quickView=true")
    public String quickView(@PathVariable String token, Model model) {
        details(quickLinks.decode(true, token), model);
        model.addAttribute("smallTruck", true);
        return "partials/truck-quick-view";
    }

    @GetMapping(value = "/{id}/details", params = "!quickView")
    public String modalDetails(@PathVariable Long id, Model model) {
        String fragment = details(id, model);
        if (quickLinks.configured()) model.addAttribute("quickUrl", quickLinks.path(true, id));
        return fragment;
    }

    public String details(@PathVariable Long id, Model model) {
        CompanySmallTruck record = service.findById(id)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND, "Record not found"));
        model.addAttribute("record", record);
        model.addAttribute("balance", fuelLoanService.companySmallTruckBalances(List.of(record)).get(id));
        return "company-small-trucks/details :: details";
    }

    @GetMapping("/create")
    @org.springframework.security.access.prepost.PreAuthorize("hasAuthority('COMPANY_TRUCK_CREATE')")
    public String createForm(@RequestParam(name = "truck_id", required = false) Long truckId, Model model) {
        CompanySmallTruckRequestDTO dto = new CompanySmallTruckRequestDTO();
        if (truckId != null) {
            dto.setTruckId(truckId);
        }

        model.addAttribute("truckDto", dto);
        model.addAttribute("selectedTruckId", truckId);
        model.addAttribute("trucks", truckService.getAll());
        model.addAttribute("currentDate", LocalDate.now());
        model.addAttribute("measurements", Measurement.values());
        return "company-small-trucks/form";
    }

    // --- Edit Form ---
    @GetMapping("/edit/{id}")
    @org.springframework.security.access.prepost.PreAuthorize("hasAuthority('COMPANY_TRUCK_UPDATE')")
    public String editForm(@PathVariable Long id, Model model, RedirectAttributes redirectAttributes) {
        CompanySmallTruck companySmallTruck = service.getTruckById(id);
        if (companySmallTruck.getReviseStatus() == ReviseStatus.REVISED) {
            redirectAttributes.addFlashAttribute("error", "Revised records cannot be edited or deleted");
            return "redirect:/company-small-trucks";
        }
        CompanySmallTruckRequestDTO dto = service.convertToDto(companySmallTruck);

        model.addAttribute("truckDto", dto);
        model.addAttribute("trucks", truckService.getAll());
        model.addAttribute("currentDate", dto.getDate());
        model.addAttribute("measurements", Measurement.values());

        return "company-small-trucks/form";
    }

    // --- Save or Update ---
    @PostMapping("/save")
    @org.springframework.security.access.prepost.PreAuthorize("(#dto.id == null and hasAuthority('COMPANY_TRUCK_CREATE')) or (#dto.id != null and hasAuthority('COMPANY_TRUCK_UPDATE'))")
    public String saveTruck(
            @ModelAttribute("truckDto") CompanySmallTruckRequestDTO dto,
            RedirectAttributes redirectAttributes,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        if (dto.getId() != null && service.getTruckById(dto.getId()).getReviseStatus() == ReviseStatus.REVISED) {
            redirectAttributes.addFlashAttribute("error", "Revised records cannot be edited or deleted");
            return "redirect:/company-small-trucks";
        }
        User user = userDetails.getUser();

        Truck truck = truckService.findById(dto.getTruckId()).orElse(null);
        if (truck == null) {
            redirectAttributes.addFlashAttribute("error", "Truck not found!");
            return "redirect:/company-small-trucks";
        }

        boolean duplicate = service.isDuplicate(
                dto.getDate(),
                dto.getTruckId(),
                dto.getTotalDestination(),
                dto.getId() // null for create, id for update
        );

        if (duplicate) {
            redirectAttributes.addFlashAttribute(
                    "error",
                    "❌ Duplicate report for truck " + truck.getLicensePlate()
                            + " on " + dto.getDate());
            return "redirect:/company-small-trucks";
        }

        if (dto.getId() == null) {
            dto.setCreatedBy(user.getId());
            service.createTruck(dto);
        } else {
            dto.setUpdatedBy(user.getId());
            service.updateTruck(dto.getId(), dto);
        }

        redirectAttributes.addFlashAttribute(
                "success",
                "✅ Report for truck " + truck.getLicensePlate()
                        + " on " + dto.getDate() + " saved successfully!");

        return "redirect:/company-small-trucks?licensePlate=" + truck.getLicensePlate();
    }

    @GetMapping("/delete/{id}")
    @org.springframework.security.access.prepost.PreAuthorize("hasAuthority('COMPANY_TRUCK_DELETE')")
    public String delete(@PathVariable Long id, Model model, RedirectAttributes redirectAttributes) {
        try {
            Optional<CompanySmallTruck> truckOpt = service.findById(id);
            if (truckOpt.isEmpty()) {
                CompanySmallTruck companySmallTruck = truckOpt.get();
                redirectAttributes.addFlashAttribute("error", "Truck not found");
                return "redirect:/company-small-trucks?licensePlate=" + companySmallTruck.getTruck().getLicensePlate();
            } else {
                CompanySmallTruck companySmallTruck = truckOpt.get();
                if (companySmallTruck.getReviseStatus() == ReviseStatus.REVISED) {
                    redirectAttributes.addFlashAttribute("error", "Revised records cannot be edited or deleted");
                    return "redirect:/company-small-trucks";
                }

                DateTimeFormatter formatter = DateTimeFormatter.ofPattern("MMM dd, yyyy");
                String dateString = companySmallTruck.getDate().format(formatter);

                if (Status.DEDUCTED.equals(companySmallTruck.getStatus())) {
                    redirectAttributes.addFlashAttribute(
                            "error",
                            "Oops, This truck transaction " + companySmallTruck.getTruck().getLicensePlate() + " on "
                                    + dateString + " fuel has been filled, can not deletable!");

                    return "redirect:/company-trucks?licensePlate=" + companySmallTruck.getTruck().getLicensePlate();
                }

                service.deleteById(id);
                redirectAttributes.addFlashAttribute("success", "Record on " + dateString + ", "
                        + companySmallTruck.getTruck().getLicensePlate() + " deleted successfully!");

                return "redirect:/company-small-trucks?licensePlate=" + companySmallTruck.getTruck().getLicensePlate();
            }
        } catch (RuntimeException e) {
            redirectAttributes.addFlashAttribute("error", "Something went wrong: " + e.getMessage());
        }
        return "redirect:/company-small-trucks";
    }

    @GetMapping("/import")
    @org.springframework.security.access.prepost.PreAuthorize("hasAuthority('COMPANY_TRUCK_CREATE')")
    public String showImportForm() {
        return "company-small-trucks/import";
    }

    @GetMapping("/import/template")
    public void downloadImportTemplate(HttpServletResponse response) throws IOException {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename=company_small_trucks_import_template.xlsx");
        CompanyTruckImportTemplate.writeSmallTrucks(response.getOutputStream());
    }

    @PostMapping("/import")
    @org.springframework.security.access.prepost.PreAuthorize("hasAuthority('COMPANY_TRUCK_CREATE')")
    public String importExcel(@RequestParam("file") MultipartFile file,
            RedirectAttributes redirectAttributes,
            @AuthenticationPrincipal CustomUserDetails userDetails) {

        int successCount = 0;
        int errorCount = 0;
        List<String> errorMessages = new ArrayList<>();
        String fileName = file.getOriginalFilename();
        String username = userDetails != null ? userDetails.getUsername() : "System";

        try {
            List<CompanySmallTruckRequestDTO> list = service.readExcel(file);

            for (int i = 0; i < list.size(); i++) {
                CompanySmallTruckRequestDTO dto = list.get(i);
                try {
                    service.saveTruckFromExcel(dto, userDetails.getUser());
                    successCount++;
                } catch (Exception e) {
                    errorCount++;
                    errorMessages.add("Row " + (i + 1) + " (" +
                            (dto.getLicensePlate() != null ? dto.getLicensePlate() : "N/A") +
                            "): " + e.getMessage());
                }
            }

            // Send success message
            if (successCount > 0) {
                String successMsg = "Imported successfully: " + successCount + " rows";
                redirectAttributes.addFlashAttribute("success", successMsg);
            }

            // Send error messages if any
            if (!errorMessages.isEmpty()) {
                redirectAttributes.addFlashAttribute("errorCount", errorMessages.size());
                redirectAttributes.addFlashAttribute("errorDetails", errorMessages);
            }

            // Send Telegram notification
            sendImportNotification(successCount, errorCount, fileName, username, "Import Notification",
                    "Company Small Trucks Import Completed");

        } catch (Exception e) {
            String errorMsg = "Import failed: " + e.getMessage();
            redirectAttributes.addFlashAttribute("error", errorMsg);

            // Send error notification
            sendErrorNotification(fileName, username, errorMsg);
        }

        return "redirect:/company-small-trucks/import";
    }

    public String importExcelOld(@RequestParam("file") MultipartFile file,
            RedirectAttributes redirectAttributes,
            @AuthenticationPrincipal CustomUserDetails userDetails) {

        try {
            List<CompanySmallTruckRequestDTO> list = service.readExcel(file);

            int successCount = 0;
            int errorCount = 0;
            List<String> errorMessages = new ArrayList<>();
            String fileName = file.getOriginalFilename();
            String username = userDetails != null ? userDetails.getUsername() : "System";

            for (int i = 0; i < list.size(); i++) {
                CompanySmallTruckRequestDTO dto = list.get(i);
                try {
                    service.saveTruckFromExcel(dto, userDetails.getUser());
                    successCount++;
                } catch (Exception e) {
                    errorMessages.add("Row " + (i + 1) + " (" + dto.getLicensePlate() + "): " + e.getMessage());
                }
            }
            if (successCount > 0) {
                redirectAttributes.addFlashAttribute("success",
                        "Imported successfully: " + successCount + " rows");
            }

            if (!errorMessages.isEmpty()) {
                redirectAttributes.addFlashAttribute("errorCount", errorMessages.size());
                redirectAttributes.addFlashAttribute("errorDetails", errorMessages);
            }

        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error", "Import failed: " + e.getMessage());
        }

        return "redirect:/company-small-trucks/import";
    }

    void exportCompanySmallTrucksReportToExcel(List<CompanySmallTruck> trucks, HttpServletResponse response)
            throws IOException {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename=\"company_small_trucks.xlsx\"");

        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("ឡានខ្នាតតូច");

            // Create styles
            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setFontHeightInPoints((short) 12);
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

            CellStyle titleStyle = workbook.createCellStyle();
            Font titleFont = workbook.createFont();
            titleFont.setBold(true);
            titleFont.setFontHeightInPoints((short) 16);
            titleFont.setColor(IndexedColors.DARK_BLUE.getIndex());
            titleStyle.setFont(titleFont);
            titleStyle.setAlignment(HorizontalAlignment.CENTER);
            titleStyle.setVerticalAlignment(VerticalAlignment.CENTER);

            CellStyle dataStyle = workbook.createCellStyle();
            dataStyle.setAlignment(HorizontalAlignment.CENTER);
            dataStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            dataStyle.setBorderTop(BorderStyle.THIN);
            dataStyle.setBorderBottom(BorderStyle.THIN);
            dataStyle.setBorderLeft(BorderStyle.THIN);
            dataStyle.setBorderRight(BorderStyle.THIN);
            dataStyle.setWrapText(true);

            CellStyle numberStyle = workbook.createCellStyle();
            numberStyle.setAlignment(HorizontalAlignment.CENTER);
            numberStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            numberStyle.setBorderTop(BorderStyle.THIN);
            numberStyle.setBorderBottom(BorderStyle.THIN);
            numberStyle.setBorderLeft(BorderStyle.THIN);
            numberStyle.setBorderRight(BorderStyle.THIN);
            numberStyle.setDataFormat(workbook.createDataFormat().getFormat("#,##0.00"));

            CellStyle dateStyle = workbook.createCellStyle();
            dateStyle.setAlignment(HorizontalAlignment.CENTER);
            dateStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            dateStyle.setBorderTop(BorderStyle.THIN);
            dateStyle.setBorderBottom(BorderStyle.THIN);
            dateStyle.setBorderLeft(BorderStyle.THIN);
            dateStyle.setBorderRight(BorderStyle.THIN);
            dateStyle.setDataFormat(workbook.createDataFormat().getFormat("MMM dd, yyyy"));

            CellStyle datetimeStyle = workbook.createCellStyle();
            datetimeStyle.setAlignment(HorizontalAlignment.CENTER);
            datetimeStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            datetimeStyle.setBorderTop(BorderStyle.THIN);
            datetimeStyle.setBorderBottom(BorderStyle.THIN);
            datetimeStyle.setBorderLeft(BorderStyle.THIN);
            datetimeStyle.setBorderRight(BorderStyle.THIN);
            datetimeStyle.setDataFormat(workbook.createDataFormat().getFormat("MMM dd, yyyy HH:mm AM/PM"));

            // Create title row
            Row titleRow = sheet.createRow(0);
            titleRow.setHeightInPoints(35);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue("របាយការណ៏តួរលេខចាក់ប្រេងឡាន");
            titleCell.setCellStyle(titleStyle);
            sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 12));

            // Create info row (date generated)
            Row infoRow = sheet.createRow(1);
            infoRow.setHeightInPoints(20);
            Cell infoCell = infoRow.createCell(0);
            infoCell.setCellValue(
                    "Generated on: " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("MMM dd, yyyy HH:mm a")));
            CellStyle infoStyle = workbook.createCellStyle();
            Font infoFont = workbook.createFont();
            infoFont.setItalic(true);
            infoFont.setColor(IndexedColors.GREY_50_PERCENT.getIndex());
            infoStyle.setFont(infoFont);
            infoCell.setCellStyle(infoStyle);
            sheet.addMergedRegion(new CellRangeAddress(1, 1, 0, 12));

            // Create header row
            Row headerRow = sheet.createRow(2);
            headerRow.setHeightInPoints(25);

            String[] headers = {
                    "កាលបរិច្ឆេទ",
                    "លេខឡាន",
                    "ទំហំឡាន",
                    "គោលដៅសរុប",
                    "ចម្ងាយសរុប (គីឡូម៉ែត្រ)",
                    "ប្រភេទវាស់វែង",
                    "ចំនួនប្រេង",
                    "សរុបប្រេងចាក់អោយឡាន",
                    "កំណត់សម្គាល់",
                    "បង្កើតនៅ",
                    "កែប្រែចុងក្រោយ",
                    "អ្នកបង្កើត",
                    "លេខ DO"
            };

            for (int i = 0; i < headers.length; i++) {
                createCell(headerRow, i, headers[i], headerStyle);
            }

            // Create data rows
            int rowNum = 3;
            for (CompanySmallTruck truck : trucks) {
                Row row = sheet.createRow(rowNum++);
                row.setHeightInPoints(20);

                // Date
                createCell(row, 0, truck.getDate() != null ? truck.getDate() : LocalDate.now(), dateStyle);

                // License Plate
                createCell(row, 1,
                        truck.getTruck() != null && truck.getTruck().getLicensePlate() != null
                                ? truck.getTruck().getLicensePlate()
                                : "",
                        dataStyle);

                // Size of Truck
                createCell(row, 2,
                        truck.getTruck() != null && truck.getTruck().getSizeOfTruck() != null
                                ? truck.getTruck().getSizeOfTruck()
                                : "",
                        dataStyle);
                // Total Destination
                createCell(row, 3, truck.getTotalDestination() != null ? truck.getTotalDestination() : "0", dataStyle);

                // Total KM
                createCell(row, 4, truck.getTotalKm() != null ? truck.getTotalKmFormat() : 0.0, numberStyle);

                // Measurement
                createCell(row, 5, truck.getMeasurement() != null ? truck.getMeasurement() : "", dataStyle);

                // Litre Quantity
                createCell(row, 6, truck.getLitreQuantity() != null ? truck.getLitreQuantityFormat() : 0.0,
                        numberStyle);

                // Total Oils Change
                createCell(row, 7, truck.getTotalOilsChange() != null ? truck.getTotalOilsChangeFormat() : 0.0,
                        numberStyle);

                createCell(row, 8, truck.getNote() != null ? truck.getNote() : "", dataStyle);
                // Created At
                createCell(row, 9, truck.getCreatedAt() != null ? truck.getCreatedAt() : LocalDateTime.now(),
                        datetimeStyle);

                // Updated At
                createCell(row, 10, truck.getUpdatedAt() != null ? truck.getUpdatedAt() : "", datetimeStyle);

                // Created By
                createCell(row, 11,
                        truck.getCreatedBy() != null && truck.getCreatedBy().fullName() != null
                                ? truck.getCreatedBy().fullName()
                                : "",
                        dataStyle);

                // DO Number
                createCell(row, 12,
                        truck.getDeliveryOrder() != null && truck.getDeliveryOrder().getNumber() != null
                                ? truck.getDeliveryOrder().getNumber()
                                : "",
                        dataStyle);
            }

            // Auto-size columns with padding
            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
                int currentWidth = sheet.getColumnWidth(i);
                sheet.setColumnWidth(i, Math.min(currentWidth + 1024, 255 * 256)); // Add padding but limit max width
            }

            // Freeze header rows (title, info, and header)
            sheet.createFreezePane(0, 3);

            // Add auto-filter to header row
            sheet.setAutoFilter(new CellRangeAddress(2, 2, 0, headers.length - 1));

            workbook.write(response.getOutputStream());
        }
    }

    private void createCell(Row row, int column, Object value, CellStyle style) {
        Cell cell = row.createCell(column);

        if (value instanceof String) {
            cell.setCellValue((String) value);
        } else if (value instanceof Number) {
            cell.setCellValue(((Number) value).doubleValue());
        } else if (value instanceof LocalDate) {
            cell.setCellValue((LocalDate) value);
        } else if (value instanceof LocalDateTime) {
            cell.setCellValue((LocalDateTime) value);
        } else if (value instanceof Boolean) {
            cell.setCellValue((Boolean) value);
        }

        if (style != null) {
            cell.setCellStyle(style);
        }
    }

    // Safe getter methods to handle null values
    private Double safeGetDouble(Double value) {
        return value != null ? value : 0.0;
    }

    private String formatDate(LocalDate date) {
        if (date == null)
            return "";
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("MMM dd, yyyy");
        return date.format(formatter);
    }

    private String formatDateTime(LocalDateTime dateTime) {
        if (dateTime == null)
            return "";
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("MMM dd, yyyy HH:mm a");
        return dateTime.format(formatter);
    }

    @org.springframework.transaction.annotation.Transactional
    @GetMapping("/status/update")
    public String changeOilStatus(
            @RequestParam("id") Long id,
            @RequestParam("action") String action,
            @RequestParam("backUrl") String backUrl,
            @RequestParam(required = false) Long requestId,
            @RequestParam(required = false) String requestNote,
            @RequestParam(required = false) Boolean isByAdmin,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate deductionAt,
            RedirectAttributes redirectAttributes,
            @AuthenticationPrincipal CustomUserDetails userDetails) {

        Optional<CompanySmallTruck> optional = service.findById(id);
        if (optional.isEmpty()) {
            redirectAttributes.addFlashAttribute("error", "CompanySmallTruck not found");
            return "redirect:" + backUrl;
        }

        CompanySmallTruck truck = optional.get();
        User user = userDetails.getUser();

        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("MMM dd, yyyy");
        String dateString = truck.getDate().format(formatter);

        java.math.BigDecimal totalFuel = null;
        switch (action.toUpperCase()) {
            case "DEDUCTED" -> {
                if (truck.getClearStatus() == sv.timdev.enums.ClearStatus.CLEARED) {
                    redirectAttributes.addFlashAttribute("error",
                            "This record has been cleared from the deduction report.");
                    return "redirect:" + backUrl;
                }

                if (maintenanceOperationGate.blockedForOperation(truck.getTruck().getId())) {
                    redirectAttributes.addFlashAttribute("error", maintenanceOperationGate.blockedMessage());
                    return "redirect:" + backUrl;
                }
                if (driverAppOperationGate != null && driverAppOperationGate.blockedForOperation(truck.getTruck().getId())) {
                    redirectAttributes.addFlashAttribute("error", driverAppOperationGate.blockedMessage());
                    return "redirect:" + backUrl;
                }
                if (truck.getStatus() == Status.DEDUCTED)
                    return "redirect:" + backUrl;
                var invoice = truck.getSmallTruckInvoice();
                if (invoice != null && (invoice.getVerify() == null || !invoice.getVerify().isAllActioned())) {
                    redirectAttributes.addFlashAttribute("error",
                            "Complete invoice verification before marking deduction.");
                    return "redirect:" + backUrl;
                }
                sv.timdev.entity.FuelShift operationShift;
                try {
                    operationShift = fuelShiftService.operationShift(user);
                } catch (IllegalArgumentException shiftRequired) {
                    redirectAttributes.addFlashAttribute("error", shiftRequired.getMessage());
                    return "redirect:/fuel-shifts?required=true&returnTo=/company-small-trucks/user-record";
                }
                var fuelBalance = fuelLoanService.companySmallTruckBalances(List.of(truck)).get(truck.getId());
                totalFuel = fuelBalance == null ? null : fuelBalance.remainingQuantity();
                // allow for fuel teams to mark deducted even if fuel balance is 0, as they may
                // have already filled the fuel and just forgot to mark it deducted
                // if (fuelBalance == null || fuelBalance.isDepleted()) {
                // redirectAttributes.addFlashAttribute("error", "Cannot mark deducted: Total
                // Fuel is 0 L.");
                // return "redirect:" + backUrl;
                // }
                truck.setFuelShift(operationShift);
                truck.setStatus(Status.DEDUCTED);

                if (isByAdmin == null) {
                    truck.setDeductedBy(user);
                    truck.setDeductedAt(LocalDateTime.now());
                } else if (deductionAt != null) {
                    truck.setDeductedBy(user);
                    truck.setDeductedAt(deductionAt.atStartOfDay());
                } else {
                    truck.setDeductedBy(user);
                    truck.setDeductedAt(LocalDateTime.now());
                }

                String message = String.format(
                        """
                                📌 *Transaction Information*
                                • License Plate: `%s`
                                • Record Date: `%s`
                                • Destination: `%s`

                                ⚙️ *Action Performed*
                                • Status Changed To: *DEDUCTED*
                                • Performed By: `%s`""",
                        truck.getTruck().getLicensePlate(),
                        dateString,
                        truck.getTotalDestination(),
                        user.fullName());

                redirectAttributes.addFlashAttribute("success", "Record on " + dateString + ", "
                        + truck.getTruck().getLicensePlate() + " update status to " + action.toUpperCase());

                Integer existingMsgId = truck.getTelegramMessageId();
                Integer sentMsgId;
                if (existingMsgId != null) {
                    sentMsgId = notificationService.replyMarkdownNotification(
                            "🔔 Small Truck Re-Deduction Notify",
                            message, existingMsgId);
                } else {
                    sentMsgId = notificationService.sendMarkdownNotification(
                            "🔔 Small Truck Deduction Notify",
                            message);
                }
                if (sentMsgId != null) {
                    truck.setTelegramMessageId(sentMsgId);
                }
            }
            case "PENDING" -> {
                truck.setStatus(Status.PENDING);

                if (isByAdmin != null) {
                    truck.setPendingBy(user);
                    truck.setPendingAt(LocalDateTime.now());
                }

                truck.setRequestStatus(RequestStatus.REQUESTED);
                redirectAttributes.addFlashAttribute("success", "Record on " + dateString + ", "
                        + truck.getTruck().getLicensePlate() + " update status to " + action.toUpperCase());

                String pendingMessage = String.format(
                        """
                                📌 *Transaction Information*
                                • License Plate: `%s`
                                • Record Date: `%s`
                                • Destination: `%s`

                                ⚙️ *Action Performed*
                                • Status Changed To: *PENDING*
                                • Changed By: `%s`""",
                        truck.getTruck().getLicensePlate(),
                        dateString,
                        truck.getTotalDestination(),
                        user.fullName());

                Integer existingMsgId = truck.getTelegramMessageId();
                if (existingMsgId != null) {
                    notificationService.replyMarkdownNotification(
                            "🔄 Small Truck Status Changed",
                            pendingMessage, existingMsgId);
                } else {
                    notificationService.sendMarkdownNotification(
                            "🔄 Small Truck Status Changed",
                            pendingMessage);
                }
            }
            case "REQUESTED" -> {
                truck.setRequestNote(requestNote.trim());
                truck.setRequestStatus(RequestStatus.REQUESTED);
                truck.setRequested(true);
                truck.setRequestedAt(LocalDateTime.now());
                truck.setRequestedBy(user);
                redirectAttributes.addFlashAttribute("success", "Record on " + dateString + ", "
                        + truck.getTruck().getLicensePlate() + " is now on requesting!");
            }
            default -> {
                redirectAttributes.addFlashAttribute("error", "Invalid action");
                return "redirect:" + backUrl;
            }
        }

        if ("DEDUCTED".equalsIgnoreCase(action)) {
            var result = service.saveDeduction(truck, totalFuel);
            if (result != null && !result.message.isBlank()) {
                redirectAttributes.addFlashAttribute("success",
                        redirectAttributes.getFlashAttributes().get("success") + ". " + result.message);
            }
        } else {
            service.saveTruck(truck);
        }
        if ("DEDUCTED".equalsIgnoreCase(action) && requestId != null) {
            truckMaintenanceStatusService.markApprovedRequestDeducted(requestId, id);
        }

        return "redirect:" + backUrl;
    }

    // user requested deduction only and approved

    @PostMapping("/approve/{id}")
    public String approve(@PathVariable Long id, @RequestParam("status") RequestStatus status,
            RedirectAttributes redirectAttributes,
            @AuthenticationPrincipal CustomUserDetails userDetails) {
        CompanySmallTruck companySmallTruck = service.findById(id).orElse(null);
        if (companySmallTruck == null) {
            redirectAttributes.addFlashAttribute("error", "CompanySmallTruck not found!");
            return "redirect:/company-small-trucks/deduction/status";
        }

        User currentUser = userDetails.getUser();
        if (status.equals(RequestStatus.APPROVED)) {
            companySmallTruck.setRequestStatus(status);
            companySmallTruck.setApprovedAt(LocalDateTime.now());
            companySmallTruck.setApprovedBy(currentUser);
        }

        else if (status.equals(RequestStatus.REJECTED)) {
            companySmallTruck.setRequestStatus(status);
            companySmallTruck.setRejectedAt(LocalDateTime.now());
            companySmallTruck.setRejectedBy(currentUser);
        } else if (status.equals(status)) {
            companySmallTruck.setRequestStatus(RequestStatus.REQUESTED);
            companySmallTruck.setRejectedAt(LocalDateTime.now());
            companySmallTruck.setRejectedBy(currentUser);
        }

        service.saveTruck(companySmallTruck);
        redirectAttributes.addFlashAttribute("success", "Request has been " + status);
        return "redirect:/company-small-trucks/deduction/status";
    }

    @GetMapping("/deduction/status")
    public Object userRequestTruckForChangeToDeduction(Model model,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") String sizeParam,
            @RequestParam(value = "all", defaultValue = "false") boolean showAll,
            @RequestParam(value = "licensePlate", required = false) String licensePlate,
            @RequestParam(value = "export", required = false) String export,
            HttpServletResponse response) throws IOException {

        List<CompanySmallTruck> trucks;
        int totalPages = 1;
        int size;

        if ("all".equalsIgnoreCase(sizeParam)) {
            size = Integer.MAX_VALUE;
        } else {
            size = Integer.parseInt(sizeParam);
        }

        List<CompanySmallTruck> allTrucks;

        // ✅ Always sorted by ID DESC
        // Sort sortByIdDesc = Sort.by(Sort.Direction.DESC, "id");
        Sort sort = Sort.by(
                Sort.Order.desc("deductedAt"),
                Sort.Order.desc("id") // fallback if deductedAt is null
        );

        if (licensePlate != null && !licensePlate.isEmpty()) {
            allTrucks = service.findByLicensePlateContaining(licensePlate, sort);
        } else {
            allTrucks = service.getAllWIthSort(sort);
        }

        if (showAll) {
            trucks = allTrucks;
        } else {
            Pageable pageable = PageRequest.of(page, size, sort);
            Page<CompanySmallTruck> truckPage;

            if (licensePlate != null && !licensePlate.isEmpty()) {
                truckPage = service.findByLicensePlateContainingWithPageable(licensePlate, pageable);
            } else {
                truckPage = service.getAllWithPageable(pageable);
            }

            trucks = truckPage.getContent();
            totalPages = truckPage.getTotalPages();
        }

        model.addAttribute("trucks", trucks);
        model.addAttribute("currentPage", page);
        model.addAttribute("totalPages", totalPages);
        model.addAttribute("pageSize", sizeParam);
        model.addAttribute("pageSizeNumber", size);
        model.addAttribute("showAll", showAll);
        model.addAttribute("licensePlate", licensePlate);
        return "company-small-trucks/deduction_status";
    }

    // for user's records
    @org.springframework.beans.factory.annotation.Autowired
    private sv.timdev.service.TruckArrivals truckArrivals;

    @GetMapping("/user-record")
    public Object companySmallTrucksForUser(Model model,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") String sizeParam,
            @RequestParam(value = "all", defaultValue = "false") boolean showAll,
            @RequestParam(value = "licensePlate", required = false) String licensePlate,
            @RequestParam(value = "query", required = false) String query,
            @RequestParam(value = "startDate", required = false) @DateTimeFormat(pattern = "MMM dd, yyyy") LocalDate startDate,
            @RequestParam(value = "endDate", required = false) @DateTimeFormat(pattern = "MMM dd, yyyy") LocalDate endDate,
            @RequestParam(value = "export", required = false) String export,
            @RequestParam(defaultValue = "false") boolean noPending,
            HttpServletResponse response,
            RedirectAttributes redirectAttributes) throws IOException {

        List<CompanySmallTruck> trucks;
        int totalPages = 1;
        int size;

        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            redirectAttributes.addFlashAttribute("error", "Start date cannot be after end date!");
            return "redirect:/company-small-trucks/user-record";
        }

        if ("all".equalsIgnoreCase(sizeParam)) {
            size = Integer.MAX_VALUE;
        } else {
            size = Integer.parseInt(sizeParam);
        }

        if (query == null || query.isBlank()) query = licensePlate;
        if (query != null) query = query.strip();
        Sort sortByIdDesc = Sort.by(Sort.Direction.DESC, "id");
        if (noPending) {
            trucks = List.of();
        } else if (showAll) {
            trucks = service.findByFilterQueriesListAndSortAndStatus(startDate, endDate, query, sortByIdDesc, Status.PENDING);
        } else {
            Pageable pageable = PageRequest.of(page, size, sortByIdDesc);
            var truckPage = service.findPendingUserRecords(startDate, endDate, query, pageable);
            trucks = truckPage.getContent();
            totalPages = truckPage.getTotalPages();
        }

        model.addAttribute("trucks", trucks);
        var truckIds = trucks.stream().map(r -> r.getTruck().getId()).distinct().toList();
        model.addAttribute("maintenanceGateStatuses", maintenanceOperationGate.statuses(truckIds));
        model.addAttribute("driverAppGateStatuses",
                driverAppOperationGate != null ? driverAppOperationGate.statuses(truckIds) : Map.of());
        model.addAttribute("currentPage", page);
        model.addAttribute("totalPages", totalPages);
        model.addAttribute("pageSize", sizeParam);
        model.addAttribute("pageSizeNumber", size);
        model.addAttribute("showAll", showAll);
        model.addAttribute("licensePlate", licensePlate);
        model.addAttribute("query", query);
        model.addAttribute("startDate", startDate);
        model.addAttribute("endDate", endDate);
        model.addAttribute("truckStatuses", truckMaintenanceStatusService.getStatuses(
                trucks.stream().map(data -> data.getTruck().getLicensePlate()).toList()));
        model.addAttribute("fuelLoanBalances", fuelLoanService.companySmallTruckBalances(trucks));
        model.addAttribute("noPending", noPending);
        if (noPending || (trucks.isEmpty() && page == 0 && query != null && !query.isBlank()))
            truckArrivals.candidates(model, sv.timdev.enums.TruckSize.SMALL, query, page, size, showAll);
        return "company-small-trucks/trucks_for_users_mark";
    }

    @GetMapping("/user-record/report")
    public Object companySmallTrucksForUserReport(Model model,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") String sizeParam,
            @RequestParam(value = "all", defaultValue = "false") boolean showAll,
            @RequestParam(value = "licensePlate", required = false) String licensePlate,
            @RequestParam(value = "query", required = false) String query,
            @RequestParam(value = "startDate", required = false) @DateTimeFormat(pattern = "MMM dd, yyyy") LocalDate startDate,
            @RequestParam(value = "endDate", required = false) @DateTimeFormat(pattern = "MMM dd, yyyy") LocalDate endDate,
            @RequestParam(value = "export", required = false) String export,
            HttpServletResponse response,
            RedirectAttributes redirectAttributes) throws IOException {

        List<CompanySmallTruck> trucks;
        int totalPages = 1;
        int size;

        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            redirectAttributes.addFlashAttribute("error", "Start date cannot be after end date!");
            return "redirect:/company-small-trucks/user-record";
        }

        if ("all".equalsIgnoreCase(sizeParam)) {
            size = Integer.MAX_VALUE;
        } else {
            size = Integer.parseInt(sizeParam);
        }

        List<CompanySmallTruck> allTrucks;
        Sort sortByIdDesc = Sort.by(Sort.Direction.DESC, "id");

        allTrucks = service.findByFilterQueriesListAndSortAndStatus(startDate, endDate, query, sortByIdDesc,
                Status.DEDUCTED);

        if (showAll) {
            trucks = allTrucks;
        } else {
            Pageable pageable = PageRequest.of(page, size, sortByIdDesc);
            Page<CompanySmallTruck> truckPage = service.findByFilterQueriesPageAndStatus(startDate, endDate, query,
                    pageable, Status.DEDUCTED);

            trucks = truckPage.getContent();
            totalPages = truckPage.getTotalPages();
        }

        model.addAttribute("trucks", trucks);
        model.addAttribute("currentPage", page);
        model.addAttribute("totalPages", totalPages);
        model.addAttribute("pageSize", sizeParam);
        model.addAttribute("pageSizeNumber", size);
        model.addAttribute("showAll", showAll);
        model.addAttribute("licensePlate", licensePlate);
        model.addAttribute("query", query);
        model.addAttribute("startDate", startDate);
        model.addAttribute("endDate", endDate);
        model.addAttribute("fuelLoanBalances", fuelLoanService.companySmallTruckBalances(trucks));
        return "company-small-trucks/trucks_for_users_mark_report";
    }

    /**
     * Send import completion notification
     */
    private void sendImportNotification(int successCount, int errorCount,
            String fileName, String username, String title, String subTitle) {
        try {
            String statusEmoji = errorCount > 0 ? "⚠️" : "✅";
            String subTitle_ = statusEmoji + " *" + subTitle + "*";

            String currentTime = LocalDateTime.now()
                    .format(DateTimeFormatter.ofPattern("dd-MMM-yyyy HH:mm"));

            String message = String.format(
                    "%s\n\n" +
                            "📄 *File:* %s\n" +
                            "👤 *User:* %s\n" +
                            "⏰ *Time:* %s\n\n" +
                            "📊 *Results:*\n\n" +
                            "✅ Success: %d rows\n" +
                            "❌ Errors: %d rows\n\n" +
                            "_Import completed via Excel upload_",
                    subTitle_,
                    fileName,
                    username,
                    currentTime,
                    successCount,
                    errorCount);

            notificationService.sendMarkdownNotification(title, message);

        } catch (Exception e) {
            // Log error but don't break the import process
            System.err.println("Failed to send Telegram notification: " + e.getMessage());
        }
    }

    /**
     * Send error notification
     */
    private void sendErrorNotification(String fileName, String username, String errorMessage) {
        try {
            String message = String.format(
                    "🚨 *Import Failed*\n\n" +
                            "📄 *File:* %s\n" +
                            "👤 *User:* %s\n" +
                            "⏰ *Time:* %s\n\n" +
                            "❌ *Error:* %s\n\n" +
                            "_Please check the file and try again_",
                    fileName,
                    username,
                    LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd-MMM-yyyy HH:mm")),
                    errorMessage);

            notificationService.sendErrorNotification("Import failed", message);

        } catch (Exception e) {
            System.err.println("Failed to send error notification: " + e.getMessage());
        }
    }

    /**
     * Send detailed error notification with error list
     */
    private void sendDetailedErrorNotification(int successCount, int errorCount,
            String fileName, String username,
            List<String> errorMessages) {
        try {
            StringBuilder errors = new StringBuilder();
            int maxErrors = 5; // Limit to show only first 5 errors

            for (int i = 0; i < Math.min(errorMessages.size(), maxErrors); i++) {
                errors.append("• ").append(errorMessages.get(i)).append("\n");
            }

            if (errorMessages.size() > maxErrors) {
                errors.append("• ... and ").append(errorMessages.size() - maxErrors)
                        .append(" more errors\n");
            }

            String message = String.format(
                    "⚠️ *Import Completed with Errors*\n\n" +
                            "📄 *File:* %s\n" +
                            "👤 *User:* %s\n\n" +
                            "📊 *Results:*\n" +
                            "✅ Success: %d rows\n" +
                            "❌ Errors: %d rows\n\n" +
                            "🔍 *Error Details:*\n" +
                            "%s\n" +
                            "_Some rows failed to import. Please check the errors above._",
                    fileName,
                    username,
                    successCount,
                    errorCount,
                    errors.toString());

            notificationService.sendMarkdownNotification("Import Results", message);

        } catch (Exception e) {
            System.err.println("Failed to send detailed notification: " + e.getMessage());
        }
    }

    @ResponseBody
    @GetMapping(value = "/ajax/pending", produces = "application/json")
    public List<Map<String, Object>> pendingDestinations(
            @RequestParam(name = "q", required = false, defaultValue = "") String query,
            @RequestParam(name = "limit", required = false, defaultValue = "10") int limit,
            @RequestParam(name = "companySmallTruckId", required = false) Long companySmallTruckId) {

        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd-MMM-yyyy");
        DateTimeFormatter destinationDate = DateTimeFormatter.ofPattern("MMM dd, yyyy"); // for flatpickr();

        return service.searchPending(query, companySmallTruckId)
                .stream()
                .limit(limit)
                .map(d -> {
                    Map<String, Object> map = new HashMap<>();
                    map.put("id", d.getId());
                    map.put("date", d.getDate().format(destinationDate));
                    map.put("truckLicensePlate", d.getTruck().getLicensePlate());
                    map.put("truckId", d.getTruck().getId());
                    map.put("destination", d.getTotalDestination());

                    String label = d.getDate().format(fmt) + "  |  " +
                            d.getTruck().getLicensePlate() + "  |  " +
                            d.getTotalDestination();

                    map.put("text", label);
                    return map;
                })
                .toList();
    }

}
