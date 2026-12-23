package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;

import sv.timdev.dto.ExcelImportResult;
import sv.timdev.dto.CustomUserDetails;
import sv.timdev.entity.Destination;
import sv.timdev.entity.DestinationSetting;
import sv.timdev.entity.Truck;
import sv.timdev.repository.DestinationRepository;

class DestinationImportServiceTest {

    private DestinationRepository destinationRepository;
    private TruckService truckService;
    private DestinationSettingService destinationSettingService;
    private DestinationService destinationService;

    @BeforeEach
    void setUp() {
        destinationRepository = mock(DestinationRepository.class);
        truckService = mock(TruckService.class);
        destinationSettingService = mock(DestinationSettingService.class);

        destinationService = new DestinationService(
                destinationRepository,
                truckService,
                destinationSettingService);
    }

    @Test
    void parsesCargoDeliveryTicketsAndSetsAttributes() throws IOException {
        Truck truck = new Truck();
        truck.setId(1L);
        truck.setLicensePlate("3H-0134");

        DestinationSetting setting = new DestinationSetting();
        setting.setId(10L);
        setting.setCode("D-0002");
        setting.setName("KHB - ឃ្លាំងទំនិញរួចពន្ធ - KHB (Transfer)");
        setting.setDistance(65.0);

        when(truckService.findByLicensePlate("3H-0134")).thenReturn(Optional.of(truck));
        when(destinationSettingService.findByCode("D-0002")).thenReturn(setting);

        byte[] excelBytes = createExcel(
                new String[] {
                        "កាលបរិច្ឆេទ", "លេខឡាន", "លេខកូដ", "គោលដៅដឹកទំនិញ",
                        "KHB", "General Cargo", "BL/SO No", "EIR Out", "EIR In",
                        "Delivery Note", "Receipt", "Other", "Total"
                },
                new Object[] {
                        "12-Sep-26", "3H-0134", "D-0002", "KHB - ឃ្លាំងទំនិញរួចពន្ធ - KHB (Transfer)",
                        2, 1, 3, 1, 1, 2, 1, 0, 11
                });

        MockMultipartFile file = new MockMultipartFile(
                "file", "destinations.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                excelBytes);

        ExcelImportResult result = destinationService.readExcelFile(file);

        assertTrue(result.getErrorMessages().isEmpty(), "Errors: " + result.getErrorMessages());
        assertEquals(1, result.getDestinations().size());

        Destination d = result.getDestinations().get(0);
        assertEquals(LocalDate.of(2026, 9, 12), d.getDate());
        assertEquals(truck, d.getTruck());
        assertEquals("D-0002", d.getCode());
        assertEquals(65.0, d.getDistance());
        assertEquals(setting, d.getSetting());

        assertEquals(2, d.getKhb());
        assertEquals(1, d.getGeneralCargo());
        assertEquals(3, d.getBlSoNo());
        assertEquals(1, d.getEirOut());
        assertEquals(1, d.getEirIn());
        assertEquals(2, d.getDeliveryNote());
        assertEquals(1, d.getReceipt());
        assertEquals(0, d.getOther());
        assertEquals(11, d.getTotal());
    }

    @Test
    void calculatesTotalWhenTotalColumnIsEmpty() throws IOException {
        Truck truck = new Truck();
        truck.setId(2L);
        truck.setLicensePlate("3D-4224");

        DestinationSetting setting = new DestinationSetting();
        setting.setId(20L);
        setting.setCode("D-0001");
        setting.setName("Warehouse Central");
        setting.setDistance(40.0);

        when(truckService.findByLicensePlate("3D-4224")).thenReturn(Optional.of(truck));
        when(destinationSettingService.findByCode("D-0001")).thenReturn(setting);

        byte[] excelBytes = createExcel(
                new String[] {
                        "កាលបរិច្ឆេទ", "លេខឡាន", "លេខកូដ", "គោលដៅដឹកទំនិញ",
                        "KHB", "General Cargo", "BL/SO No", "EIR Out", "EIR In",
                        "Delivery Note", "Receipt", "Other", "Total"
                },
                new Object[] {
                        "2026-09-15", "3D-4224", "D-0001", "Warehouse Central",
                        1, 2, 1, 0, 0, 1, 0, 0, null // total empty
                });

        MockMultipartFile file = new MockMultipartFile(
                "file", "destinations.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                excelBytes);

        ExcelImportResult result = destinationService.readExcelFile(file);

        assertTrue(result.getErrorMessages().isEmpty());
        assertEquals(1, result.getDestinations().size());

        Destination d = result.getDestinations().get(0);
        assertEquals(5, d.getTotal());
    }

    @Test
    void supportsLegacyDistanceColumnFormat() throws IOException {
        Truck truck = new Truck();
        truck.setId(3L);
        truck.setLicensePlate("3C-7985");

        DestinationSetting setting = new DestinationSetting();
        setting.setId(30L);
        setting.setCode("D-0003");
        setting.setName("Port Station");
        setting.setDistance(120.0);

        when(truckService.findByLicensePlate("3C-7985")).thenReturn(Optional.of(truck));
        when(destinationSettingService.findByCode("D-0003")).thenReturn(setting);

        byte[] excelBytes = createExcel(
                new String[] { "Date", "License Plate", "Code", "Name", "Distance" },
                new Object[] { "2026-09-16", "3C-7985", "D-0003", "Port Station", 120.0 });

        MockMultipartFile file = new MockMultipartFile(
                "file", "legacy.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                excelBytes);

        ExcelImportResult result = destinationService.readExcelFile(file);

        assertTrue(result.getErrorMessages().isEmpty());
        assertEquals(1, result.getDestinations().size());

        Destination d = result.getDestinations().get(0);
        assertEquals(120.0, d.getDistance());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(ints = { 0 })
    void importsAndSavesZeroInvoiceQuantities(Integer total) throws IOException {
        Truck truck = new Truck();
        truck.setId(1L);
        truck.setLicensePlate("3H-0134");
        DestinationSetting setting = new DestinationSetting();
        setting.setId(10L);
        setting.setCode("D-0002");
        setting.setName("Warehouse");
        setting.setDistance(65.0);
        when(truckService.findByLicensePlate("3H-0134")).thenReturn(Optional.of(truck));
        when(destinationSettingService.findByCode("D-0002")).thenReturn(setting);

        byte[] excelBytes = createExcel(
                new String[] { "Date", "License Plate", "Code", "Name",
                        "KHB", "General Cargo", "BL/SO No", "EIR Out", "EIR In",
                        "Delivery Note", "Receipt", "Other", "Total" },
                new Object[] { "2026-09-23", "3H-0134", "D-0002", "Warehouse",
                        0, 0, 0, 0, 0, 0, 0, 0, total });
        MockMultipartFile file = new MockMultipartFile(
                "file", "destinations.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", excelBytes);

        ExcelImportResult result = destinationService.readExcelFile(file);
        assertTrue(result.getErrorMessages().isEmpty());
        assertEquals(1, result.getDestinations().size());
        Destination destination = result.getDestinations().get(0);
        assertEquals(0, destination.getTotal());

        List<String> errors = destinationService.validateAndSaveDestinations(
                result, mock(CustomUserDetails.class));

        assertTrue(errors.isEmpty(), "Errors: " + errors);
        verify(destinationRepository).saveAll(List.of(destination));
        org.junit.jupiter.api.Assertions.assertTrue(destination.fromImport());
    }

    private byte[] createExcel(String[] headers, Object[] rowValues) throws IOException {
        try (Workbook workbook = new XSSFWorkbook();
                ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Destinations");

            Row groupRow = sheet.createRow(0);
            groupRow.createCell(0).setCellValue("គោលដៅឡានដឹកទំនិញ");
            if (headers.length > 4) {
                groupRow.createCell(4).setCellValue("ចំនួនបុងដឹកទំនិញ");
            }

            Row headerRow = sheet.createRow(1);
            for (int i = 0; i < headers.length; i++) {
                headerRow.createCell(i).setCellValue(headers[i]);
            }

            Row dataRow = sheet.createRow(2);
            for (int i = 0; i < rowValues.length; i++) {
                if (rowValues[i] == null) {
                    continue;
                }
                if (rowValues[i] instanceof Number number) {
                    dataRow.createCell(i).setCellValue(number.doubleValue());
                } else {
                    dataRow.createCell(i).setCellValue(rowValues[i].toString());
                }
            }

            workbook.write(out);
            return out.toByteArray();
        }
    }
}
