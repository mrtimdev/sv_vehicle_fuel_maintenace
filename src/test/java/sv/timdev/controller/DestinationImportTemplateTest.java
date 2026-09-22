package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import sv.timdev.service.DestinationService;
import sv.timdev.util.DestinationImportTemplate;

class DestinationImportTemplateTest {

    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private MockMvc mvc;
    private DestinationService destinationService;

    @BeforeEach
    void setUp() throws Exception {
        destinationService = Mockito.mock(DestinationService.class);
        Mockito.doAnswer(invocation -> {
            try {
                DestinationImportTemplate.write(invocation.getArgument(0));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return null;
        }).when(destinationService).generateImportTemplate(Mockito.any());

        mvc = MockMvcBuilders.standaloneSetup(
                new DestinationController(destinationService, null, null, null, null, null)).build();
    }

    @Test
    void downloadsTemplateWithCorrectHeadersAndColumns() throws Exception {
        byte[] bytes = mvc.perform(get("/destinations/import/template"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(XLSX))
                .andExpect(header().string("Content-Disposition",
                        "attachment; filename=destinations_import_template.xlsx"))
                .andReturn().getResponse().getContentAsByteArray();

        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            Sheet sheet = workbook.getSheet("Destinations");
            assertNotNull(sheet);

            // Row 0: Section Headers
            Row row0 = sheet.getRow(0);
            assertEquals("គោលដៅឡានដឹកទំនិញ", row0.getCell(0).getStringCellValue());
            assertEquals("ចំនួនបុងដឹកទំនិញ", row0.getCell(4).getStringCellValue());

            // Row 1: Column Headers (13 columns)
            Row row1 = sheet.getRow(1);
            assertEquals(13, row1.getLastCellNum());

            String[] expectedHeaders = {
                    "កាលបរិច្ឆេទ", "លេខឡាន", "លេខកូដ", "គោលដៅដឹកទំនិញ",
                    "KHB", "General Cargo", "BL/SO No", "EIR Out", "EIR In",
                    "Delivery Note", "Receipt", "Other", "Total"
            };

            for (int i = 0; i < expectedHeaders.length; i++) {
                assertEquals(expectedHeaders[i], row1.getCell(i).getStringCellValue());
            }

            // Row 2: Sample row
            Row row2 = sheet.getRow(2);
            assertNotNull(row2);
            assertEquals("12-Sep-26", row2.getCell(0).getStringCellValue());
            assertEquals("3H-0134", row2.getCell(1).getStringCellValue());
            assertEquals("D-0002", row2.getCell(2).getStringCellValue());
        }
    }
}
