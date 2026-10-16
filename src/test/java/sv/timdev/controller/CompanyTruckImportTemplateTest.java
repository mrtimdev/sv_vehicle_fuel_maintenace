package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import sv.timdev.dto.CompanySmallTruckRequestDTO;
import sv.timdev.dto.CompanyTruckRequestDTO;
import sv.timdev.dto.Measurement;
import sv.timdev.service.CompanySmallTruckService;
import sv.timdev.service.CompanyTruckService;

class CompanyTruckImportTemplateTest {

    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final LocalDate DATE = LocalDate.of(2026, 9, 11);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(
                new CompanyTruckController(null, null, null, null, null, null, null, null, null,org.mockito.Mockito.mock(sv.timdev.service.TruckMaintenanceOperationGate.class)),
                new CompanySmallTruckController(null, null, null, null, null, null, null, null,org.mockito.Mockito.mock(sv.timdev.service.TruckMaintenanceOperationGate.class))).build();
    }

    @ParameterizedTest
    @CsvSource({
            "company-trucks, company_trucks_import_template.xlsx",
            "company-small-trucks, company_small_trucks_import_template.xlsx"
    })
    void downloadsEmptyWorkbookWithoutImportingInstructions(String path, String filename) throws Exception {
        byte[] bytes = mvc.perform(get("/" + path + "/import/template"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(XLSX))
                .andExpect(header().string("Content-Disposition", "attachment; filename=" + filename))
                .andReturn().getResponse().getContentAsByteArray();

        if (path.equals("company-trucks")) {
            assertTrue(new CompanyTruckService().readExcel(upload(bytes)).isEmpty());
        } else {
            assertTrue(new CompanySmallTruckService().readExcel(upload(bytes)).isEmpty());
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void filledBigTruckTemplateMatchesImporter(boolean excelDate) throws Exception {
        byte[] bytes = fillTemplate("company-trucks", 5, new String[] {
                "Date", "License Plate", "Unused (leave blank)", "Destination Code / Name", "Total KM", "Average",
                "Measurement", "Litre Quantity", "Other Oils", "Total Fuel (L)", "Deduction Date (Required)", "Note"
        }, new Object[] {
                excelDate ? DATE : DATE.toString(), "00123", null, "DEST-01", 125.5, 32.25,
                "MODERATE", 40.0, "Additional fuel", 45.0, DATE.plusDays(1).toString(), "Imported record"
        });

        var records = new CompanyTruckService().readExcel(upload(bytes));
        assertEquals(1, records.size());
        CompanyTruckRequestDTO dto = records.get(0);
        assertEquals(DATE, dto.getDate());
        assertEquals("00123", dto.getLicensePlate());
        assertEquals("DEST-01", dto.getTotalDestination());
        assertEquals(125.5, dto.getTotalKm());
        assertEquals(32.25, dto.getAverage());
        assertEquals(Measurement.MODERATE, dto.getMeasurement());
        assertEquals(40.0, dto.getLitreQuantity());
        assertEquals("Additional fuel", dto.getOtherOils());
        assertEquals(45.0, dto.getTotalOilsChange());
        assertEquals("Imported record", dto.getNote());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void filledSmallTruckTemplateMatchesImporter(boolean excelDate) throws Exception {
        byte[] bytes = fillTemplate("company-small-trucks", 3, new String[] {
                "Date", "License Plate", "Truck Size", "Destination Code", "Total KM", "Measurement",
                "Litre Quantity", "Total Fuel (L)", "Deduction Date (Required)", "KHB", "Coke", "FSMCG", "Other"
        }, new Object[] {
                excelDate ? DATE : DATE.toString(), "00456", "5T", "DEST-02", 75.5, "MILD", 20.0, 25.0, DATE.toString(), 1, 2, 3, 4
        });

        var records = new CompanySmallTruckService().readExcel(upload(bytes));
        assertEquals(1, records.size());
        CompanySmallTruckRequestDTO dto = records.get(0);
        assertEquals(DATE, dto.getDate());
        assertEquals("00456", dto.getLicensePlate());
        assertEquals("5T", dto.getSizeOfTruck());
        assertEquals("DEST-02", dto.getTotalDestination());
        assertEquals(75.5, dto.getTotalKm());
        assertEquals("MILD", dto.getMeasurement());
        assertEquals(20.0, dto.getLitreQuantity());
        assertEquals(25.0, dto.getTotalOilsChange());
        assertEquals(DATE, dto.getDeductionDate());
        assertEquals(2, dto.getCoke());
    }

    private byte[] fillTemplate(String path, int firstDataRow, String[] headers, Object[] values) throws Exception {
        byte[] template = mvc.perform(get("/" + path + "/import/template"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(template));
                ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.getSheetAt(0);
            Row headerRow = sheet.getRow(firstDataRow - 1);
            assertEquals(headers.length, headerRow.getLastCellNum());
            Row row = sheet.createRow(firstDataRow);
            for (int i = 0; i < values.length; i++) {
                assertEquals(headers[i], headerRow.getCell(i).getStringCellValue());
                if (values[i] == null) {
                    continue;
                }
                Cell cell = row.createCell(i);
                cell.setCellStyle(sheet.getColumnStyle(i));
                if (values[i] instanceof LocalDate date) {
                    cell.setCellValue(date);
                } else if (values[i] instanceof Number number) {
                    cell.setCellValue(number.doubleValue());
                } else {
                    cell.setCellValue(values[i].toString());
                }
            }
            workbook.write(output);
            return output.toByteArray();
        }
    }

    private MockMultipartFile upload(byte[] bytes) {
        return new MockMultipartFile("file", "template.xlsx", XLSX, bytes);
    }
}
