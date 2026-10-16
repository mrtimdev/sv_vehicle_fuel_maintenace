package sv.timdev.util;

import static org.junit.jupiter.api.Assertions.*;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.mock.web.MockMultipartFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import sv.timdev.service.CompanyTruckService;
import sv.timdev.dto.CompanyTruckRequestDTO;

class CompanyTruckDeductionDateImportTest {
    private MockMultipartFile file(String deductionDate) throws Exception {
        try (var workbook = new XSSFWorkbook(); var output = new ByteArrayOutputStream()) {
            var row = workbook.createSheet().createRow(4); // Reference workbook starts data on row 5.
            row.createCell(0).setCellValue("2026-09-10"); row.createCell(1).setCellValue("3D-0122");
            row.createCell(3).setCellValue("D-1"); row.createCell(6).setCellValue("MILD");
            row.createCell(7).setCellValue(40); row.createCell(9).setCellValue(40);
            if (deductionDate.equals("numeric")) row.createCell(10).setCellValue(46306D);
            else row.createCell(10).setCellValue(deductionDate);
            row.createCell(11).setCellValue("Keep note in L");
            workbook.write(output);
            return new MockMultipartFile("file", "trucks.xlsx", "application/octet-stream", output.toByteArray());
        }
    }
    @ParameterizedTest @ValueSource(strings = {"numeric", "11/10/2026", "2026-10-11"})
    void bothImportsReadRequiredDateInKAndNotesInL(String value) throws Exception {
        var upload = file(value);
        var main = new CompanyTruckService().readExcel(upload).get(0);
        var temporary = TemporaryCompanyTruckExcelReader.read(upload).get(0);
        assertNull(temporary.error()); assertEquals(LocalDate.of(2026, 10, 11), main.getDeductionDate());
        assertEquals(main.getDeductionDate(), temporary.dto().getDeductionDate());
        assertEquals("Keep note in L", main.getNote()); assertEquals(main.getNote(), temporary.dto().getNote());
        assertNotEquals(main.getDate(), main.getDeductionDate());
    }
    @Test void bothImportsRejectMissingDeductionDate() throws Exception {
        var main = assertThrows(IllegalArgumentException.class, () -> new CompanyTruckService().readExcel(file("")));
        assertTrue(main.getMessage().contains("Deduction Date is required (column K)"));
        assertTrue(TemporaryCompanyTruckExcelReader.read(file("")).get(0).error().contains("Deduction Date is required"));
        var error = assertThrows(IllegalArgumentException.class,
                () -> new CompanyTruckService().createTruck(new CompanyTruckRequestDTO()));
        assertEquals("Deduction Date is required", error.getMessage());
    }
}
