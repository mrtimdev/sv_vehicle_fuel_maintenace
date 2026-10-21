package sv.timdev.util;

import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.mock.web.MockMultipartFile;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CompanySmallTruckInvoiceImportTest {
    private MockMultipartFile file(boolean extended, String khb) throws Exception {
        try (var workbook = new XSSFWorkbook(); var output = new ByteArrayOutputStream()) {
            var row = workbook.createSheet().createRow(3);
            String[] values = {"2026-10-14", "00123", "Small", "PP", "20", "MILD", "10", "10"};
            for (int i = 0; i < values.length; i++) row.createCell(i).setCellValue(values[i]);
            if (extended) {
                var date = row.createCell(8); date.setCellValue(java.sql.Date.valueOf("2026-10-15"));
                var style = workbook.createCellStyle(); style.setDataFormat(workbook.createDataFormat().getFormat("yyyy-mm-dd")); date.setCellStyle(style);
                row.createCell(9).setCellValue(khb); row.createCell(10).setCellValue(2); row.createCell(11).setCellValue(3); row.createCell(12).setCellValue(4);
            }
            workbook.write(output);
            return new MockMultipartFile("file", "small.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", output.toByteArray());
        }
    }
    @Test void readsExtendedColumnsAndExcelDeductionDate() throws Exception {
        var row = CompanySmallTruckExcelReader.read(file(true, "1")).get(0);
        assertNull(row.error()); assertEquals(LocalDate.of(2026, 10, 15), row.dto().getDeductionDate());
        assertEquals(1, row.dto().getKhb()); assertEquals(2, row.dto().getCoke());
        assertEquals(3, row.dto().getFsmcg()); assertEquals(4, row.dto().getOther());
    }
    @Test void retainsLegacyEightColumnImports() throws Exception {
        var row = CompanySmallTruckExcelReader.read(file(false, "")).get(0);
        assertNull(row.error()); assertNull(row.dto().getDeductionDate()); assertNull(row.dto().getKhb());
    }
    @Test void rejectsNegativeAndFractionalInvoiceQuantities() throws Exception {
        assertNotNull(CompanySmallTruckExcelReader.read(file(true, "-1")).get(0).error());
        assertNotNull(CompanySmallTruckExcelReader.read(file(true, "1.5")).get(0).error());
    }
    @Test void bothSmallTruckImportsAcceptMissingDeductionDate() throws Exception {
        var rows = new sv.timdev.service.CompanySmallTruckService().readExcel(file(false, ""));
        assertEquals(1, rows.size()); assertNull(rows.get(0).getDeductionDate());
        var temporary = TemporaryCompanySmallTruckExcelReader.read(file(false, "")).get(0);
        assertNull(temporary.error()); assertNull(temporary.dto().getDeductionDate());
    }
}
