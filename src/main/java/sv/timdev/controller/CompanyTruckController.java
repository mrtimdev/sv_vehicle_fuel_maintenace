package sv.timdev.controller;

import sv.timdev.enums.ReviseStatus;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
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
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.servlet.http.HttpServletResponse;
import lombok.AllArgsConstructor;
import sv.timdev.dto.CompanyTruckRequestDTO;
import sv.timdev.dto.CustomUserDetails;
import sv.timdev.dto.Measurement;
import sv.timdev.dto.RequestStatus;
import sv.timdev.dto.Status;
import sv.timdev.service.TruckIndexOperations;
import sv.timdev.service.FuelDistanceSync;
import sv.timdev.entity.CompanySmallTruck;
import sv.timdev.dto.CompanyTruckFuelBalance;
import sv.timdev.entity.CompanyTruck;
import sv.timdev.entity.Destination;
import sv.timdev.entity.DestinationInvoice;
import sv.timdev.entity.DestinationInvoiceVerify;
import sv.timdev.entity.Truck;
import sv.timdev.entity.User;
import sv.timdev.service.CompanySmallTruckService;
import sv.timdev.service.CompanyTruckService;
import sv.timdev.service.DestinationService;
import sv.timdev.service.DestinationSettingService;
import sv.timdev.service.NotificationService;
import sv.timdev.service.TruckService;
import sv.timdev.service.TruckMaintenanceStatusService;
import sv.timdev.service.FuelLoanService;
import sv.timdev.util.CompanyTruckImportTemplate;

@Controller
@RequestMapping("/company-trucks")
public class CompanyTruckController {
    private sv.timdev.service.FuelShiftService fuelShiftService;

    private CompanyTruckService service;
    private TruckService truckService;

    private DestinationService destinationService;
    private DestinationSettingService destinationSettingService;

    private NotificationService notificationService;

    private CompanySmallTruckService smallTruckService;
    private TruckMaintenanceStatusService truckMaintenanceStatusService;
    private FuelLoanService fuelLoanService;
    private sv.timdev.service.TruckMaintenanceOperationGate maintenanceOperationGate;
    private sv.timdev.service.DriverAppBlockingOperationGate driverAppOperationGate;

    public CompanyTruckController(sv.timdev.service.FuelShiftService fuelShiftService, CompanyTruckService service,
            TruckService truckService, DestinationService destinationService, DestinationSettingService destinationSettingService,
            NotificationService notificationService, CompanySmallTruckService smallTruckService,
            TruckMaintenanceStatusService truckMaintenanceStatusService, FuelLoanService fuelLoanService,
            sv.timdev.service.TruckMaintenanceOperationGate maintenanceOperationGate) {
        this(fuelShiftService, service, truckService, destinationService, destinationSettingService,
                notificationService, smallTruckService, truckMaintenanceStatusService, fuelLoanService,
                maintenanceOperationGate, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public CompanyTruckController(sv.timdev.service.FuelShiftService fuelShiftService, CompanyTruckService service,
            TruckService truckService, DestinationService destinationService, DestinationSettingService destinationSettingService,
            NotificationService notificationService, CompanySmallTruckService smallTruckService,
            TruckMaintenanceStatusService truckMaintenanceStatusService, FuelLoanService fuelLoanService,
            sv.timdev.service.TruckMaintenanceOperationGate maintenanceOperationGate,
            sv.timdev.service.DriverAppBlockingOperationGate driverAppOperationGate) {
        this.fuelShiftService = fuelShiftService;
        this.service = service;
        this.truckService = truckService;
        this.destinationService = destinationService;
        this.destinationSettingService = destinationSettingService;
        this.notificationService = notificationService;
        this.smallTruckService = smallTruckService;
        this.truckMaintenanceStatusService = truckMaintenanceStatusService;
        this.fuelLoanService = fuelLoanService;
        this.maintenanceOperationGate = maintenanceOperationGate;
        this.driverAppOperationGate = driverAppOperationGate;
    }

    @GetMapping({"", "/data"})
    public Object index(Model model,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") String sizeParam,
            @RequestParam(value = "query", required = false) String query,
            @RequestParam(value = "licensePlate", required = false) String licensePlate,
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
            model.addAttribute("licensePlate", licensePlate);
            model.addAttribute("currentPage", Math.max(0, page));
            model.addAttribute("pageSize", sizeParam);
            return "company-trucks/index";
        }
        model.addAttribute("ajaxShell", false);
        model.addAttribute("requestPathWithParams", "/company-trucks" + (request.getQueryString() == null ? "" : "?" + request.getQueryString()));
        var filter = new TruckIndexOperations.Filter(startDate, endDate, query, licensePlate, status,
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

        Page<CompanyTruck> resultPage = filter.bigPage(service, pageable);
        if (!fetchAll && page > 0 && page >= resultPage.getTotalPages()) {
            page = Math.max(0, resultPage.getTotalPages() - 1);
            resultPage = filter.bigPage(service, PageRequest.of(page, size, sort));
        }
        List<CompanyTruck> trucks = resultPage.getContent();

        int totalPages = fetchAll ? 1 : resultPage.getTotalPages();

        long totalElements = fetchAll
                ? trucks.size()
                : resultPage.getTotalElements();

        // ===== EXPORT =====
        if ("excel".equalsIgnoreCase(export)) {
            exportCompanyTrucksReportToExcel(trucks, response);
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
        model.addAttribute("licensePlate", licensePlate);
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
        model.addAttribute("fuelLoanBalances", fuelLoanService.companyTruckBalances(trucks));
        model.addAttribute("truckStatuses", truckMaintenanceStatusService.getStatuses(
                trucks.stream().map(data -> data.getTruck().getLicensePlate()).toList()));

        return dataRequest ? "company-trucks/index :: results" : "company-trucks/index";
    }

    private long calculateEndIndex(int currentPage, int pageSizeNumber, long totalElements) {
        long endIndex = (long) currentPage * pageSizeNumber + pageSizeNumber;
        return Math.min(endIndex, totalElements);
    }

    @org.springframework.beans.factory.annotation.Autowired
    private sv.timdev.service.TruckQuickLinks quickLinks;

    @GetMapping(value = "/{token}/details", params = "quickView=true")
    public String quickView(@PathVariable String token, Model model) {
        details(quickLinks.decode(false, token), model);
        model.addAttribute("smallTruck", false);
        return "partials/truck-quick-view";
    }

    @GetMapping(value = "/{id}/details", params = "!quickView")
    public String modalDetails(@PathVariable Long id, Model model) {
        String fragment = details(id, model);
        if (quickLinks.configured()) model.addAttribute("quickUrl", quickLinks.path(false, id));
        return fragment;
    }

    public String details(@PathVariable Long id, Model model) {
        CompanyTruck record = service.findById(id).orElseThrow(() ->
                new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND, "Record not found"));
        model.addAttribute("record", record);
        model.addAttribute("balance", fuelLoanService.companyTruckBalances(List.of(record)).get(id));
        return "company-trucks/details :: details";
    }

    @GetMapping("/create")
    @org.springframework.security.access.prepost.PreAuthorize("hasAuthority('COMPANY_TRUCK_CREATE')")
    public String createForm(@RequestParam(name = "truck_id", required = false) Long truckId, Model model) {
        CompanyTruckRequestDTO dto = new CompanyTruckRequestDTO();
        if (truckId != null) {
            dto.setTruckId(truckId);
        }

        model.addAttribute("truckDto", dto);
        model.addAttribute("selectedTruckId", truckId);
        model.addAttribute("trucks", truckService.getAll());
        model.addAttribute("currentDate", LocalDate.now());
        model.addAttribute("measurements", Measurement.values());
        return "company-trucks/form";
    }

    // --- Edit Form ---
    @GetMapping("/edit/{id}")
    @org.springframework.security.access.prepost.PreAuthorize("hasAuthority('COMPANY_TRUCK_UPDATE')")
    public String editForm(@PathVariable Long id, Model model, RedirectAttributes redirectAttributes) {
        CompanyTruck companyTruck = service.getTruckById(id);
        if (companyTruck.getReviseStatus() == ReviseStatus.REVISED) {
            redirectAttributes.addFlashAttribute("error", "Revised records cannot be edited or deleted");
            return "redirect:/company-trucks";
        }
        CompanyTruckRequestDTO dto = service.convertToDto(companyTruck);

        model.addAttribute("truckDto", dto);
        model.addAttribute("companyTruck", companyTruck);
        model.addAttribute("trucks", truckService.getAll());
        model.addAttribute("currentDate", dto.getDate());
        model.addAttribute("measurements", Measurement.values());

        return "company-trucks/form";
    }

    // --- Save or Update ---
    @PostMapping("/save")
    @org.springframework.security.access.prepost.PreAuthorize("(#dto.id == null and hasAuthority('COMPANY_TRUCK_CREATE')) or (#dto.id != null and hasAuthority('COMPANY_TRUCK_UPDATE'))")
    public String saveTruck(@ModelAttribute("truckDto") CompanyTruckRequestDTO dto,
            RedirectAttributes redirectAttributes, @AuthenticationPrincipal CustomUserDetails userDetails,
            Model model) {
        if (dto.getId() != null) {
            CompanyTruck existing = service.getTruckById(dto.getId());
            if (existing == null || existing.getReviseStatus() == ReviseStatus.REVISED) {
                redirectAttributes.addFlashAttribute("error", existing == null ? "Company truck report not found"
                        : "Revised records cannot be edited or deleted");
                return "redirect:/company-trucks";
            }
        }
        User user = userDetails.getUser();
        Truck truck = dto.getTruckId() == null ? null : truckService.findById(dto.getTruckId()).orElse(null);
        if (truck == null) {
            redirectAttributes.addFlashAttribute("error", "Truck not found!");
            return "redirect:/company-trucks";
        }

        dto.setLitreQuantity(dto.getLitreQuantity() != null ? Math.round(dto.getLitreQuantity()) : 0.0);
        dto.setTotalOilsChange(dto.getTotalOilsChange() != null ? Math.round(dto.getTotalOilsChange()) : 0.0);
        try {
            if (dto.getId() == null) {
                dto.setCreatedBy(user.getId());
                service.createTruck(dto);
            } else {
                dto.setUpdatedBy(user.getId());
                service.updateTruck(dto.getId(), dto);
            }
        } catch (IllegalArgumentException | IllegalStateException ex) {
            model.addAttribute("error", ex.getMessage());
            model.addAttribute("truckDto", dto);
            model.addAttribute("selectedTruckId", dto.getTruckId());
            model.addAttribute("trucks", truckService.getAll());
            model.addAttribute("currentDate", dto.getDate());
            model.addAttribute("measurements", Measurement.values());
            return "company-trucks/form";
        }

        redirectAttributes.addFlashAttribute(
                "success",
                "✅ Report for truck " + truck.getLicensePlate() + " on " + dto.getDate() + " saved successfully!");

        return "redirect:/company-trucks?licensePlate=" + truck.getLicensePlate();
    }

    @GetMapping("/delete/{id}")
    @org.springframework.security.access.prepost.PreAuthorize("hasAuthority('COMPANY_TRUCK_DELETE')")
    public String delete(@PathVariable Long id, Model model, RedirectAttributes redirectAttributes) {
        try {
            Optional<CompanyTruck> truckOpt = service.findById(id);
            if (truckOpt.isEmpty()) {
                redirectAttributes.addFlashAttribute("error", "Truck not found");
                return "redirect:/company-trucks";
            } else {
                CompanyTruck companyTruck = truckOpt.get();
                if (companyTruck.getReviseStatus() == ReviseStatus.REVISED) {
                    redirectAttributes.addFlashAttribute("error", "Revised records cannot be edited or deleted");
                    return "redirect:/company-trucks";
                }
                DateTimeFormatter formatter = DateTimeFormatter.ofPattern("MMM dd, yyyy");
                service.validateDelete(id);
                String dateString = companyTruck.getDate().format(formatter);

                if (Status.DEDUCTED.equals(companyTruck.getStatus())) {
                    redirectAttributes.addFlashAttribute(
                            "error",
                            "Oops, This truck transaction " + companyTruck.getTruck().getLicensePlate() + " on "
                                    + dateString + " fuel has been filled, can not deletable!");

                    return "redirect:/company-trucks?licensePlate=" + companyTruck.getTruck().getLicensePlate();
                }

                service.deleteById(id);
                redirectAttributes.addFlashAttribute("success", "Record on " + dateString + ", "
                        + companyTruck.getTruck().getLicensePlate() + " deleted successfully!");
            }
        } catch (RuntimeException e) {
            redirectAttributes.addFlashAttribute("error", "Something went wrong: " + e.getMessage());
        }
        return "redirect:/company-trucks";
    }

    @GetMapping("/import")
    @org.springframework.security.access.prepost.PreAuthorize("hasAuthority('COMPANY_TRUCK_CREATE')")
    public String showImportForm() {
        return "company-trucks/import";
    }

    @GetMapping("/import/template")
    public void downloadImportTemplate(HttpServletResponse response) throws IOException {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename=company_trucks_import_template.xlsx");
        CompanyTruckImportTemplate.writeBigTrucks(response.getOutputStream());
    }

    @PostMapping("/import")
    @org.springframework.security.access.prepost.PreAuthorize("hasAuthority('COMPANY_TRUCK_CREATE')")
    public String importExcel(@RequestParam("file") MultipartFile file,
            RedirectAttributes redirectAttributes,
            @AuthenticationPrincipal CustomUserDetails userDetails) {

        String fileName = file.getOriginalFilename();
        String username = userDetails != null ? userDetails.getUsername() : "System";

        try {
            int successCount = service.importExcel(file, userDetails.getUser());
            redirectAttributes.addFlashAttribute("success", "Imported successfully: " + successCount + " rows");
            sendImportNotification(successCount, 0, fileName, username, "Import Notification",
                    "Company Big Trucks Import Completed");

        } catch (Exception e) {
            String errorMsg = "Import failed. No rows were imported: " + e.getMessage();
            redirectAttributes.addFlashAttribute("error", errorMsg);
            sendErrorNotification(fileName, username, errorMsg);
        }

        return "redirect:/company-trucks/import";
    }

    void exportCompanyTrucksReportToExcel(List<CompanyTruck> trucks, HttpServletResponse response)
            throws IOException {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename=\"company_trucks_fuel_report.xlsx\"");

        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("របាយការណ៏តួរលេខចាក់ប្រេងឡាន");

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

            String[] headers = {
                    "កាលបរិច្ឆេទ",
                    "លេខឡាន",
                    "គោលដៅសរុប",
                    "ចម្ងាយសរុប (គីឡូម៉ែត្រ)",
                    "មធ្យមភាគ (Average)",
                    "ប្រភេទវាស់វែង",
                    "ចំនួនប្រេង",
                    "ប្រេងផ្សេងៗ",
                    "សរុបប្រេងចាក់អោយឡាន",
                    "KHB",
                    "General Cargo",
                    "BL/SO",
                    "EIR Out",
                    "EIR In",
                    "Delivery Note",
                    "Receipt",
                    "Other",
                    "ស្ថានភាព",
                    "បង្កើតនៅ",
                    "កែប្រែចុងក្រោយ",
                    "អ្នកបង្កើត",
                    "លេខ DO"
            };

            // Create title row
            Row titleRow = sheet.createRow(0);
            titleRow.setHeightInPoints(35);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue("របាយការណ៏តួរលេខចាក់ប្រេងឡាន");
            titleCell.setCellStyle(titleStyle);
            sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, headers.length - 1));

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
            sheet.addMergedRegion(new CellRangeAddress(1, 1, 0, headers.length - 1));

            // Create merged group header for the invoice verification columns
            Row groupHeaderRow = sheet.createRow(2);
            groupHeaderRow.setHeightInPoints(25);
            for (int i = 9; i <= 16; i++) {
                createCell(groupHeaderRow, i, i == 9 ? "Invoices Verify (ផ្ទៀងផ្ទាត់បុង)" : "", headerStyle);
            }
            sheet.addMergedRegion(new CellRangeAddress(2, 2, 9, 16));

            // Create column header row
            Row headerRow = sheet.createRow(3);
            headerRow.setHeightInPoints(25);

            for (int i = 0; i < headers.length; i++) {
                createCell(headerRow, i, headers[i], headerStyle);
            }

            // Create data rows
            int rowNum = 4;
            for (CompanyTruck truck : trucks) {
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

                // Total Destination
                createCell(row, 2, truck.getTotalDestination() != null ? truck.getTotalDestination() : "0", dataStyle);

                // Total KM
                createCell(row, 3, truck.getTotalKm() != null ? truck.getTotalKmFormat() : 0.0, numberStyle);

                // Average
                createCell(row, 4, truck.getAverage() != null ? truck.getAverageFormat() : 0.0, numberStyle);

                // Measurement
                createCell(row, 5, truck.getMeasurement() != null ? truck.getMeasurement().name() : "", dataStyle);

                // Litre Quantity
                createCell(row, 6, truck.getLitreQuantity() != null ? truck.getLitreQuantityFormat() : 0.0,
                        numberStyle);

                // Other Oils
                createCell(row, 7, truck.getOtherOils() != null ? truck.getOtherOils() : "", dataStyle);

                // Total Oils Change
                createCell(row, 8, truck.getTotalOilsChange() != null ? truck.getTotalOilsChangeFormat() : 0.0,
                        numberStyle);

                // Invoice quantity and verification
                createCell(row, 9, formatInvoiceVerification(truck, "khb"), dataStyle);
                createCell(row, 10, formatInvoiceVerification(truck, "generalCargo"), dataStyle);
                createCell(row, 11, formatInvoiceVerification(truck, "blSoNo"), dataStyle);
                createCell(row, 12, formatInvoiceVerification(truck, "eirOut"), dataStyle);
                createCell(row, 13, formatInvoiceVerification(truck, "eirIn"), dataStyle);
                createCell(row, 14, formatInvoiceVerification(truck, "deliveryNote"), dataStyle);
                createCell(row, 15, formatInvoiceVerification(truck, "receipt"), dataStyle);
                createCell(row, 16, formatInvoiceVerification(truck, "other"), dataStyle);

                // Status
                createCell(row, 17, truck.getStatus() != null ? truck.getStatus().name() : "", dataStyle);
                // Created At
                createCell(row, 18, truck.getCreatedAt() != null ? truck.getCreatedAt() : LocalDateTime.now(),
                        datetimeStyle);

                // Updated At
                createCell(row, 19, truck.getUpdatedAt() != null ? truck.getUpdatedAt() : "", datetimeStyle);

                // Created By
                createCell(row, 20,
                        truck.getCreatedBy() != null && truck.getCreatedBy().fullName() != null
                                ? truck.getCreatedBy().fullName()
                                : "",
                        dataStyle);

                // DO Number
                createCell(row, 21,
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

            // Freeze title, info, group header, and column header rows
            sheet.createFreezePane(0, 4);

            // Add auto-filter to header row
            sheet.setAutoFilter(new CellRangeAddress(3, 3, 0, headers.length - 1));

            workbook.write(response.getOutputStream());
        }
    }

    private String formatInvoiceVerification(CompanyTruck truck, String fieldName) {
        Destination destination = truck.getDestination();
        if (destination == null || destination.getInvoice() == null) {
            return "—";
        }

        DestinationInvoice invoice = destination.getInvoice();
        Integer quantity = switch (fieldName) {
            case "khb" -> invoice.getKhb();
            case "generalCargo" -> invoice.getGeneralCargo();
            case "blSoNo" -> invoice.getBlSoNo();
            case "eirOut" -> invoice.getEirOut();
            case "eirIn" -> invoice.getEirIn();
            case "deliveryNote" -> invoice.getDeliveryNote();
            case "receipt" -> invoice.getReceipt();
            case "other" -> invoice.getOther();
            default -> null;
        };

        int value = quantity != null ? quantity : 0;
        DestinationInvoiceVerify verify = invoice.getVerify();
        if (verify == null || verify.getFieldVerified(fieldName) == null) {
            return value + " | រង់ចាំ";
        }
        if (verify.isFieldVerified(fieldName)) {
            return value + " | គ្រប់";
        }

        String reason = verify.getFieldReason(fieldName);
        return value + " | មិនគ្រប់ | Reason: "
                + (reason != null && !reason.isBlank() ? reason : "មិនមានមូលហេតុ");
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

        Optional<CompanyTruck> optional = service.findById(id);
        if (optional.isEmpty()) {
            redirectAttributes.addFlashAttribute("error", "CompanyTruck not found");
            return "redirect:" + backUrl;
        }

        CompanyTruck truck = optional.get();
        User user = userDetails.getUser();

        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("MMM dd, yyyy");
        String dateString = truck.getDate().format(formatter);

        switch (action.toUpperCase()) {
            case "DEDUCTED" -> {
                if (truck.getClearStatus() == sv.timdev.enums.ClearStatus.CLEARED) {
                    redirectAttributes.addFlashAttribute("error", "This record has been cleared from the deduction report.");
                    return "redirect:" + backUrl;
                }

                if(maintenanceOperationGate.blockedForOperation(truck.getTruck().getId())) {
                    redirectAttributes.addFlashAttribute("error",maintenanceOperationGate.blockedMessage());return "redirect:"+backUrl;
                }
                if (driverAppOperationGate != null && driverAppOperationGate.blockedForOperation(truck.getTruck().getId())) {
                    redirectAttributes.addFlashAttribute("error", driverAppOperationGate.blockedMessage());
                    return "redirect:" + backUrl;
                }
                if (truck.getStatus() == Status.DEDUCTED) return "redirect:" + backUrl;
                sv.timdev.entity.FuelShift operationShift;
                try { operationShift = fuelShiftService.operationShift(user); }
                catch (IllegalArgumentException shiftRequired) {
                    redirectAttributes.addFlashAttribute("error", shiftRequired.getMessage());
                    return "redirect:/fuel-shifts?required=true&returnTo=/company-trucks/user-record";
                }
                DestinationInvoice invoice = truck.getDestination() != null
                        ? truck.getDestination().getInvoice() : null;
                if (isByAdmin == null && invoice != null
                        && (invoice.getVerify() == null || !invoice.getVerify().isAllActioned())) {
                    redirectAttributes.addFlashAttribute("error", invoice.getPositiveFields().isEmpty()
                            ? "សូមបញ្ចូលមូលហេតុក្នុងបុងផ្សេងៗមុនពេលបន្ត"
                            : "សូមផ្ទៀងផ្ទាត់បុងដឹកទំនិញមុនពេលបន្ត");
                    return "redirect:" + backUrl;
                }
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

                Map<Long, CompanyTruckFuelBalance> balances = fuelLoanService.companyTruckBalances(List.of(truck));
                CompanyTruckFuelBalance fuelBalance = balances.get(truck.getId());
                String fuelTotal = fuelBalance != null ? fuelBalance.getRemainingQuantityFormat() : "N/A";

                StringBuilder invoiceInfo = new StringBuilder();
                Destination dest = truck.getDestination();
                if (dest != null && dest.getInvoice() != null) {
                    DestinationInvoice inv = dest.getInvoice();
                    DestinationInvoiceVerify vfy = inv.getVerify();

                    String[][] fields = {
                        {"KHB", "khb"}, {"General Cargo", "generalCargo"}, {"BL/SO No", "blSoNo"},
                        {"EIR Out", "eirOut"}, {"EIR In", "eirIn"}, {"Delivery Note", "deliveryNote"},
                        {"Receipt", "receipt"}, {"Other", "other"}
                    };
                    invoiceInfo.append("\n\n📋 *ចំនួនបុងដឹកទំនិញ* (Total: `").append(inv.getTotal()).append("`)");
                    for (String[] f : fields) {
                        String label = f[0];
                        String fieldName = f[1];
                        Integer qty = switch (fieldName) {
                            case "khb" -> inv.getKhb();
                            case "generalCargo" -> inv.getGeneralCargo();
                            case "blSoNo" -> inv.getBlSoNo();
                            case "eirOut" -> inv.getEirOut();
                            case "eirIn" -> inv.getEirIn();
                            case "deliveryNote" -> inv.getDeliveryNote();
                            case "receipt" -> inv.getReceipt();
                            case "other" -> inv.getOther();
                            default -> null;
                        };
                        int val = qty != null ? qty : 0;
                        if (vfy != null && vfy.getFieldVerified(fieldName) != null) {
                            boolean verified = Boolean.TRUE.equals(vfy.getFieldVerified(fieldName));
                            if (verified) {
                                invoiceInfo.append("\n• ").append(label).append(": `").append(val).append("` ✅ មានគ្រប់");
                            } else {
                                String reason = vfy.getFieldReason(fieldName);
                                invoiceInfo.append("\n• ").append(label).append(": `").append(val).append("` ❌ មិនគ្រប់");
                                if (reason != null && !reason.isBlank()) {
                                    invoiceInfo.append(" — _").append(reason).append("_");
                                }
                            }
                        } else {
                            invoiceInfo.append("\n• ").append(label).append(": `").append(val).append("` ⚠️ មិនទាន់ផ្ទៀងផ្ទាត់");
                        }
                    }
                }

                String message = String.format(
                        """
                                📌 *Transaction Information*
                                • License Plate: `%s`
                                • Record Date: `%s`
                                • Destination: `%s`

                                ⚙️ *Action Performed*
                                • Status Changed To: *DEDUCTED*
                                • សរុបប្រេងចាក់អោយឡាន: `%s`
                                • Performed By: `%s`%s""",
                        truck.getTruck().getLicensePlate(),
                        dateString,
                        truck.getTotalDestination(),
                        fuelTotal,
                        user.fullName(),
                        invoiceInfo);
                redirectAttributes.addFlashAttribute("success", "Record on " + dateString + ", "
                        + truck.getTruck().getLicensePlate() + " update status to " + action.toUpperCase());

                Integer existingMsgId = truck.getTelegramMessageId();
                Integer sentMsgId;
                if (existingMsgId != null) {
                    sentMsgId = notificationService.replyMarkdownNotification(
                            "🔔 Big Truck Re-Deduction Notify",
                            message, existingMsgId);
                } else {
                    sentMsgId = notificationService.sendMarkdownNotification(
                            "🔔 Big Truck Deduction Notify",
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
                            "🔄 Big Truck Status Changed",
                            pendingMessage, existingMsgId);
                } else {
                    notificationService.sendMarkdownNotification(
                            "🔄 Big Truck Status Changed",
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
            var result = service.saveDeduction(truck);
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
        CompanyTruck companyTruck = service.findById(id).orElse(null);
        if (companyTruck == null) {
            redirectAttributes.addFlashAttribute("error", "CompanyTruck not found!");
            return "redirect:/company-trucks/deduction/status";
        }

        User currentUser = userDetails.getUser();
        if (status.equals(RequestStatus.APPROVED)) {
            companyTruck.setRequestStatus(status);
            companyTruck.setApprovedAt(LocalDateTime.now());
            companyTruck.setApprovedBy(currentUser);
        }

        else if (status.equals(RequestStatus.REJECTED)) {
            companyTruck.setRequestStatus(status);
            companyTruck.setRejectedAt(LocalDateTime.now());
            companyTruck.setRejectedBy(currentUser);
        } else if (status.equals(status)) {
            companyTruck.setRequestStatus(RequestStatus.REQUESTED);
            companyTruck.setRejectedAt(LocalDateTime.now());
            companyTruck.setRejectedBy(currentUser);
        }

        service.saveTruck(companyTruck);
        redirectAttributes.addFlashAttribute("success", "Request has been " + status);
        return "redirect:/company-trucks/deduction/status";
    }

    @GetMapping("/deduction/status")
    public Object userRequestTruckForChangeToDeduction(Model model,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") String sizeParam,
            @RequestParam(value = "all", defaultValue = "false") boolean showAll,
            @RequestParam(value = "query", required = false) String query,
            @RequestParam(value = "startDate", required = false) @DateTimeFormat(pattern = "MMM dd, yyyy") LocalDate startDate,
            @RequestParam(value = "endDate", required = false) @DateTimeFormat(pattern = "MMM dd, yyyy") LocalDate endDate,
            @RequestParam(value = "status", required = false) Status status,
            @RequestParam(value = "export", required = false) String export,
            HttpServletResponse response,
            RedirectAttributes redirectAttributes) throws IOException {

        List<CompanyTruck> trucks;
        int totalPages = 1;
        int size;

        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            redirectAttributes.addFlashAttribute("error", "Start date cannot be after end date!");
            return "redirect:/company-trucks/deduction/status";
        }

        if ("all".equalsIgnoreCase(sizeParam)) {
            size = Integer.MAX_VALUE;
        } else {
            size = Integer.parseInt(sizeParam);
        }

        List<CompanyTruck> allTrucks;
        Sort sortByIdDesc = Sort.by(Sort.Direction.DESC, "id");

        allTrucks = service.findByFilterQueriesListAndSort(startDate, endDate, query, sortByIdDesc);
        allTrucks = service.findByFilterQueriesListAndSortAndStatus(startDate, endDate, query, sortByIdDesc, status);

        if (showAll) {
            trucks = allTrucks;
        } else {
            Pageable pageable = PageRequest.of(page, size, sortByIdDesc);
            // Page<CompanyTruck> truckPage = service.findByFilterQueriesPage(startDate,
            // endDate, query, pageable);
            Page<CompanyTruck> truckPage = service.findByFilterQueriesPageAndStatus(startDate, endDate, query, pageable,
                    status);

            trucks = truckPage.getContent();
            totalPages = truckPage.getTotalPages();
        }

        if ("excel".equalsIgnoreCase(export)) {
            exportCompanyTrucksReportToExcel(trucks, response);
            return null;
        }

        model.addAttribute("trucks", trucks);
        model.addAttribute("currentPage", page);
        model.addAttribute("totalPages", totalPages);
        model.addAttribute("pageSize", sizeParam);
        model.addAttribute("pageSizeNumber", size);
        model.addAttribute("showAll", showAll);
        model.addAttribute("query", query);
        model.addAttribute("startDate", startDate);
        model.addAttribute("endDate", endDate);
        model.addAttribute("statuses", Status.values());
        model.addAttribute("status", status);
        return "company-trucks/deduction_status";
    }

    // for user's records
    @org.springframework.beans.factory.annotation.Autowired
    private sv.timdev.service.TruckArrivals truckArrivals;

    @GetMapping("/user-record")
    public Object companyTrucksForUser(Model model,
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

        List<CompanyTruck> trucks;
        int totalPages = 1;
        int size;

        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            redirectAttributes.addFlashAttribute("error", "Start date cannot be after end date!");
            return "redirect:/company-trucks/user-record";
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
        var truckIds = trucks.stream().map(r->r.getTruck().getId()).distinct().toList();
        model.addAttribute("maintenanceGateStatuses",maintenanceOperationGate.statuses(truckIds));
        model.addAttribute("driverAppGateStatuses", driverAppOperationGate != null ? driverAppOperationGate.statuses(truckIds) : Map.of());
        model.addAttribute("currentPage", page);
        model.addAttribute("totalPages", totalPages);
        model.addAttribute("pageSize", sizeParam);
        model.addAttribute("pageSizeNumber", size);
        model.addAttribute("showAll", showAll);
        model.addAttribute("licensePlate", licensePlate);
        model.addAttribute("query", query);
        model.addAttribute("startDate", startDate);
        model.addAttribute("endDate", endDate);
        model.addAttribute("fuelLoanBalances", fuelLoanService.companyTruckBalances(trucks));
        model.addAttribute("truckStatuses", truckMaintenanceStatusService.getStatuses(
                trucks.stream().map(data -> data.getTruck().getLicensePlate()).toList()));
        model.addAttribute("noPending", noPending);
        if (noPending || (trucks.isEmpty() && page == 0 && query != null && !query.isBlank()))
            truckArrivals.candidates(model, sv.timdev.enums.TruckSize.BIG, query, page, size, showAll);
        return "company-trucks/trucks_for_users_mark";
    }

    @GetMapping("/user-record/report")
    public Object companyTrucksForUserReport(Model model,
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

        List<CompanyTruck> trucks;
        int totalPages = 1;
        int size;

        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            redirectAttributes.addFlashAttribute("error", "Start date cannot be after end date!");
            return "redirect:/company-trucks/user-record";
        }

        if ("all".equalsIgnoreCase(sizeParam)) {
            size = Integer.MAX_VALUE;
        } else {
            size = Integer.parseInt(sizeParam);
        }

        List<CompanyTruck> allTrucks;
        Sort sortByIdDesc = Sort.by(Sort.Direction.DESC, "id");

        allTrucks = service.findByFilterQueriesListAndSortAndStatus(startDate, endDate, query, sortByIdDesc,
                Status.DEDUCTED);

        if (showAll) {
            trucks = allTrucks;
        } else {
            Pageable pageable = PageRequest.of(page, size, sortByIdDesc);
            Page<CompanyTruck> truckPage = service.findByFilterQueriesPageAndStatus(startDate, endDate, query, pageable,
                    Status.DEDUCTED);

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
        model.addAttribute("fuelLoanBalances", fuelLoanService.companyTruckBalances(trucks));
        return "company-trucks/trucks_for_users_mark_report";
    }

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

    @GetMapping("/main/reports")
    public String mainReports(Model model,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") String sizeParam,
            @RequestParam(value = "query", required = false) String query,
            @RequestParam(value = "startDate", required = false) @DateTimeFormat(pattern = "MMM dd, yyyy") LocalDate startDate,
            @RequestParam(value = "endDate", required = false) @DateTimeFormat(pattern = "MMM dd, yyyy") LocalDate endDate,
            @RequestParam(value = "status", required = false) Status status,
            @RequestParam(value = "export", required = false) String export,
            HttpServletResponse response,
            RedirectAttributes redirectAttributes) throws IOException {

        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            redirectAttributes.addFlashAttribute("error", "Start date cannot be after end date!");
            return "redirect:/company-trucks/main/reports";
        }

        // ===== SIZE / ALL =====
        boolean fetchAll = "all".equalsIgnoreCase(sizeParam);
        int size = fetchAll ? Integer.MAX_VALUE : Integer.parseInt(sizeParam);
        Sort sort = Sort.by(Sort.Direction.DESC, "id");
        Pageable pageable = fetchAll ? Pageable.unpaged() : PageRequest.of(page, size, sort);

        // ===== QUERY =====
        Page<CompanyTruck> truckPage = service.findByFilterQueriesPageAndStatus(startDate, endDate, query, pageable,
                status);
        Page<CompanySmallTruck> smallTruckPage = smallTruckService.findByFilterQueriesPageAndStatus(startDate, endDate,
                query, pageable, status);

        List<CompanyTruck> companyTrucks = truckPage.getContent();
        List<CompanySmallTruck> companySmallTrucks = smallTruckPage.getContent();

        int totalPages = fetchAll ? 1 : Math.max(truckPage.getTotalPages(), smallTruckPage.getTotalPages());
        long totalElements = fetchAll
                ? companyTrucks.size() + companySmallTrucks.size()
                : truckPage.getTotalElements() + smallTruckPage.getTotalElements();

        // ===== EXPORT =====
        if ("excel".equalsIgnoreCase(export)) {
            exportCompanySmallAndBigTrucksReportToExcel(companyTrucks, companySmallTrucks, response);
            return null;
        }

        // ===== INDEX =====
        long startIndex = fetchAll ? 1 : (long) page * size + 1;
        long endIndex = fetchAll ? totalElements : calculateEndIndex(page, size, totalElements);

        // ===== MODEL =====
        model.addAttribute("companyTrucks", companyTrucks);
        model.addAttribute("companySmallTrucks", companySmallTrucks);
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

        return "company-trucks/main_reports";
    }

    private void exportCompanySmallAndBigTrucksReportToExcel(
            List<CompanyTruck> trucks,
            List<CompanySmallTruck> smallTrucks,
            HttpServletResponse response) throws IOException {

        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename=\"company_trucks_fuel_report.xlsx\"");

        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("របាយការណ៏តួរលេខចាក់ប្រេងឡាន");

            // --- Create styles ---
            CellStyle headerStyle = createHeaderStyle(workbook);
            CellStyle titleStyle = createTitleStyle(workbook);
            CellStyle dataStyle = createDataStyle(workbook);
            CellStyle numberStyle = createNumberStyle(workbook);
            CellStyle dateStyle = createDateStyle(workbook);
            CellStyle datetimeStyle = createDateTimeStyle(workbook);

            // --- Title row ---
            Row titleRow = sheet.createRow(0);
            titleRow.setHeightInPoints(35);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue("របាយការណ៏តួរលេខចាក់ប្រេងឡាន");
            titleCell.setCellStyle(titleStyle);
            sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 13));

            // --- Info row (generated at) ---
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
            sheet.addMergedRegion(new CellRangeAddress(1, 1, 0, 13));

            // --- Header row ---
            Row headerRow = sheet.createRow(2);
            headerRow.setHeightInPoints(25);
            String[] headers = {
                    "កាលបរិច្ឆេទ", "លេខឡាន", "គោលដៅសរុប", "ចម្ងាយសរុប (គីឡូម៉ែត្រ)",
                    "មធ្យមភាគ (Average)", "ប្រភេទវាស់វែង", "ចំនួនប្រេង", "ប្រេងផ្សេងៗ",
                    "សរុបប្រេងចាក់អោយឡាន", "ស្ថានភាព", "បង្កើតនៅ", "កែប្រែចុងក្រោយ", "អ្នកបង្កើត", "លេខ DO"
            };
            for (int i = 0; i < headers.length; i++) {
                createCell(headerRow, i, headers[i], headerStyle);
            }

            int rowNum = 3;

            // --- Section: Company Trucks ---
            rowNum = addSectionTitle(sheet, rowNum, "Company Trucks", headerStyle);

            for (CompanyTruck truck : trucks) {
                Row row = sheet.createRow(rowNum++);
                row.setHeightInPoints(20);
                fillTruckRow(row, truck, dataStyle, numberStyle, dateStyle, datetimeStyle);
            }

            // --- Section: Company Small Trucks ---
            rowNum = addSectionTitle(sheet, rowNum, "Company Small Trucks", headerStyle);

            for (CompanySmallTruck truck : smallTrucks) {
                Row row = sheet.createRow(rowNum++);
                row.setHeightInPoints(20);
                fillSmallTruckRow(row, truck, dataStyle, numberStyle, dateStyle, datetimeStyle);
            }

            // --- Auto-size columns ---
            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
                int currentWidth = sheet.getColumnWidth(i);
                sheet.setColumnWidth(i, Math.min(currentWidth + 1024, 256 * 256));
            }

            // --- Freeze headers and add auto-filter ---
            sheet.createFreezePane(0, 3);
            sheet.setAutoFilter(new CellRangeAddress(2, 2, 0, headers.length - 1));

            workbook.write(response.getOutputStream());
        }
    }

    private int addSectionTitle(Sheet sheet, int rowNum, String title, CellStyle style) {
        Row row = sheet.createRow(rowNum++);
        Cell cell = row.createCell(0);
        cell.setCellValue(title);
        style.setAlignment(HorizontalAlignment.LEFT);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        cell.setCellStyle(style);
        sheet.addMergedRegion(new CellRangeAddress(row.getRowNum(), row.getRowNum(), 0, 13));
        return rowNum;
    }

    private void fillTruckRow(Row row, CompanyTruck truck, CellStyle dataStyle, CellStyle numberStyle,
            CellStyle dateStyle, CellStyle datetimeStyle) {
        createCell(row, 0, truck.getDate() != null ? truck.getDate() : LocalDate.now(), dateStyle);
        createCell(row, 1, truck.getTruck() != null ? truck.getTruck().getLicensePlate() : "", dataStyle);
        createCell(row, 2, truck.getTotalDestination() != null ? truck.getTotalDestination() : "0", dataStyle);
        createCell(row, 3, truck.getTotalKm() != null ? truck.getTotalKmFormat() : 0.0, numberStyle);
        createCell(row, 4, truck.getAverage() != null ? truck.getAverageFormat() : 0.0, numberStyle);
        createCell(row, 5, truck.getMeasurement() != null ? truck.getMeasurement().name() : "", dataStyle);
        createCell(row, 6, truck.getLitreQuantity() != null ? truck.getLitreQuantityFormat() : 0.0, numberStyle);
        createCell(row, 7, truck.getOtherOils() != null ? truck.getOtherOils() : "", dataStyle);
        createCell(row, 8, truck.getTotalOilsChange() != null ? truck.getTotalOilsChangeFormat() : 0.0, numberStyle);
        createCell(row, 9, truck.getStatus() != null ? truck.getStatus().name() : "", dataStyle);
        createCell(row, 10, truck.getCreatedAt() != null ? truck.getCreatedAt() : LocalDateTime.now(), datetimeStyle);
        createCell(row, 11, truck.getUpdatedAt() != null ? truck.getUpdatedAt() : "", datetimeStyle);
        createCell(row, 12, truck.getCreatedBy() != null ? truck.getCreatedBy().fullName() : "", dataStyle);
        createCell(row, 13, truck.getDeliveryOrder() != null && truck.getDeliveryOrder().getNumber() != null
                ? truck.getDeliveryOrder().getNumber()
                : "", dataStyle);
    }

    private void fillSmallTruckRow(Row row, CompanySmallTruck truck, CellStyle dataStyle, CellStyle numberStyle,
            CellStyle dateStyle, CellStyle datetimeStyle) {
        createCell(row, 0, truck.getDate() != null ? truck.getDate() : LocalDate.now(), dateStyle);
        createCell(row, 1, truck.getTruck().getLicensePlate() != null ? truck.getTruck().getLicensePlate() : "",
                dataStyle);
        createCell(row, 2, truck.getTotalDestination() != null ? truck.getTotalDestination() : "0", dataStyle);
        createCell(row, 3, truck.getTotalKm() != null ? truck.getTotalKmFormat() : 0.0, numberStyle);
        createCell(row, 4, truck.getAverage() != null ? truck.getAverageFormat() : 0.0, numberStyle);
        createCell(row, 5, truck.getMeasurement() != null ? truck.getMeasurement() : "", dataStyle);
        createCell(row, 6, truck.getLitreQuantity() != null ? truck.getLitreQuantityFormat() : 0.0, numberStyle);
        createCell(row, 7, truck.getOtherOils() != null ? truck.getOtherOils() : "", dataStyle);
        createCell(row, 8, truck.getTotalOilsChange() != null ? truck.getTotalOilsChangeFormat() : 0.0, numberStyle);
        createCell(row, 9, truck.getStatus() != null ? truck.getStatus().name() : "", dataStyle);
        createCell(row, 10, truck.getCreatedAt() != null ? truck.getCreatedAt() : LocalDateTime.now(), datetimeStyle);
        createCell(row, 11, truck.getUpdatedAt() != null ? truck.getUpdatedAt() : "", datetimeStyle);
        createCell(row, 12, truck.getCreatedBy() != null ? truck.getCreatedBy().fullName() : "", dataStyle);
        createCell(row, 13, truck.getDeliveryOrder() != null && truck.getDeliveryOrder().getNumber() != null
                ? truck.getDeliveryOrder().getNumber()
                : "", dataStyle);
    }

    private CellStyle createHeaderStyle(Workbook workbook) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        font.setFontHeightInPoints((short) 12);
        font.setColor(IndexedColors.WHITE.getIndex());
        style.setFont(font);
        style.setAlignment(HorizontalAlignment.CENTER);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        style.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
        return style;
    }

    private CellStyle createTitleStyle(Workbook workbook) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        font.setFontHeightInPoints((short) 16);
        font.setColor(IndexedColors.DARK_BLUE.getIndex());
        style.setFont(font);
        style.setAlignment(HorizontalAlignment.CENTER);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        return style;
    }

    private CellStyle createDataStyle(Workbook workbook) {
        CellStyle style = workbook.createCellStyle();
        style.setAlignment(HorizontalAlignment.CENTER);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
        style.setWrapText(true);
        return style;
    }

    private CellStyle createNumberStyle(Workbook workbook) {
        CellStyle style = createDataStyle(workbook);
        style.setDataFormat(workbook.createDataFormat().getFormat("#,##0.00"));
        return style;
    }

    private CellStyle createDateStyle(Workbook workbook) {
        CellStyle style = createDataStyle(workbook);
        style.setDataFormat(workbook.createDataFormat().getFormat("MMM dd, yyyy"));
        return style;
    }

    private CellStyle createDateTimeStyle(Workbook workbook) {
        CellStyle style = createDataStyle(workbook);
        style.setDataFormat(workbook.createDataFormat().getFormat("MMM dd, yyyy HH:mm a"));
        return style;
    }

}
