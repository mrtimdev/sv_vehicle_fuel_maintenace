package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.util.List;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import sv.timdev.dto.Status;
import sv.timdev.entity.CompanyTruck;
import sv.timdev.entity.Destination;
import sv.timdev.entity.DestinationInvoice;
import sv.timdev.entity.DestinationInvoiceVerify;
import sv.timdev.entity.Truck;

class CompanyTruckExcelExportTest {

    static {
        System.setProperty("java.awt.headless", "true");
    }

    @Test
    void exportsInvoiceQuantitiesVerificationStatusesAndReasons() throws Exception {
        CompanyTruckController controller = new CompanyTruckController(null,
                null, null, null, null, null, null, null, null,org.mockito.Mockito.mock(sv.timdev.service.TruckMaintenanceOperationGate.class));
        MockHttpServletResponse response = new MockHttpServletResponse();

        ReflectionTestUtils.invokeMethod(controller, "exportCompanyTrucksReportToExcel",
                List.of(record()), response);

        assertEquals("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                response.getContentType());
        assertTrue(response.getHeader("Content-Disposition").contains("company_trucks_fuel_report.xlsx"));

        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(response.getContentAsByteArray()))) {
            Sheet sheet = workbook.getSheetAt(0);
            Row groupHeader = sheet.getRow(2);
            Row header = sheet.getRow(3);
            Row data = sheet.getRow(4);

            assertEquals("សរុបប្រេងចាក់អោយឡាន", header.getCell(8).getStringCellValue());
            assertEquals("Invoices Verify (ផ្ទៀងផ្ទាត់បុង)", groupHeader.getCell(9).getStringCellValue());
            assertEquals("KHB", header.getCell(9).getStringCellValue());
            assertEquals("General Cargo", header.getCell(10).getStringCellValue());
            assertEquals("Other", header.getCell(16).getStringCellValue());
            assertEquals("ស្ថានភាព", header.getCell(17).getStringCellValue());

            assertEquals("1 | គ្រប់", data.getCell(9).getStringCellValue());
            assertEquals("2 | មិនគ្រប់ | Reason: Missing paperwork", data.getCell(10).getStringCellValue());
            assertEquals("3 | រង់ចាំ", data.getCell(11).getStringCellValue());
            assertEquals(21, sheet.getMergedRegion(0).getLastColumn());
            assertEquals(21, sheet.getMergedRegion(1).getLastColumn());
            assertEquals(9, sheet.getMergedRegion(2).getFirstColumn());
            assertEquals(16, sheet.getMergedRegion(2).getLastColumn());
        }
    }

    private CompanyTruck record() {
        Truck truck = new Truck();
        truck.setLicensePlate("3H-2026");

        Destination destination = new Destination();
        destination.setKhb(1);
        destination.setGeneralCargo(2);
        destination.setBlSoNo(3);
        destination.setEirOut(4);
        destination.setEirIn(5);
        destination.setDeliveryNote(6);
        destination.setReceipt(7);
        destination.setOther(8);

        DestinationInvoice invoice = destination.getInvoice();
        DestinationInvoiceVerify verify = new DestinationInvoiceVerify();
        verify.setInvoice(invoice);
        verify.setKhbVerified(true);
        verify.setGeneralCargoVerified(false);
        verify.setGeneralCargoReason("Missing paperwork");
        invoice.setVerify(verify);

        CompanyTruck record = new CompanyTruck();
        record.setDate(LocalDate.of(2026, 9, 18));
        record.setTruck(truck);
        record.setDestination(destination);
        record.setTotalOilsChange(50D);
        record.setStatus(Status.PENDING);
        return record;
    }
}
