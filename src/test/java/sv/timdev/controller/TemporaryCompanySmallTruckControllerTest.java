package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

import org.apache.poi.ss.usermodel.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.domain.Page;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import sv.timdev.dto.CustomUserDetails;
import sv.timdev.dto.TemporaryCompanySmallTruckRequestDTO;
import sv.timdev.entity.User;
import sv.timdev.service.TemporaryCompanySmallTruckService;
import sv.timdev.service.CompanySmallTruckService;
import sv.timdev.service.TruckService;
import sv.timdev.util.TemporaryCompanySmallTruckExcelReader;

class TemporaryCompanySmallTruckControllerTest {
    private static final String BASE = "/temporary/company-small-trucks";
    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final LocalDate DATE = LocalDate.of(2026, 9, 11);
    private final TemporaryCompanySmallTruckService service = mock(TemporaryCompanySmallTruckService.class);
    private final TruckService truckService = mock(TruckService.class);
    private MockMvc mvc;
    private User user;

    @BeforeEach
    void setup() {
        user = new User(); user.setId(1L);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new CustomUserDetails(user), null, List.of()));
        mvc = MockMvcBuilders.standaloneSetup(new TemporaryCompanySmallTruckController(service, truckService))
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void listAndFormsUseTheTemporaryViews() throws Exception {
        when(service.search(any(), any(), any(), any())).thenReturn(Page.empty());
        mvc.perform(get(BASE)).andExpect(status().isOk()).andExpect(view().name("temporary/company-small-trucks/index"))
                .andExpect(model().attribute("startIndex", 0L)).andExpect(model().attribute("totalElements", 0L));
        mvc.perform(get(BASE + "/create").param("truck_id", "3"))
                .andExpect(status().isOk()).andExpect(view().name("temporary/company-small-trucks/form"))
                .andExpect(model().attributeExists("truckDto", "trucks", "statuses"));
        when(service.getForm(7L)).thenReturn(new TemporaryCompanySmallTruckRequestDTO());
        mvc.perform(get(BASE + "/edit/7")).andExpect(status().isOk())
                .andExpect(view().name("temporary/company-small-trucks/form"));
        mvc.perform(get(BASE + "/import")).andExpect(status().isOk())
                .andExpect(view().name("temporary/company-small-trucks/import"));
    }

    @Test
    void invalidFormReturnsInputsAndValidationInsteadOfSaving() throws Exception {
        mvc.perform(post(BASE + "/save").param("date", "invalid").param("totalDestination", ""))
                .andExpect(status().isOk()).andExpect(view().name("temporary/company-small-trucks/form"))
                .andExpect(model().attributeHasFieldErrors("truckDto", "date", "truckId", "totalDestination", "totalOilsChange"))
                .andExpect(model().attributeExists("trucks", "statuses"));
        verify(service, never()).saveForm(any(), any());
    }

    @Test
    void savesTheFormAndRedisplaysValidationErrors() throws Exception {
        mvc.perform(post(BASE + "/save").locale(Locale.ENGLISH).param("date", "Sep 11, 2026").param("deductionDate", "2026-09-12")
                .param("truckId", "3").param("totalDestination", "Route").param("measurement", "Per trip").param("totalOilsChange", "45.75"))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl(BASE));
        verify(service).saveForm(argThat(dto -> dto.getTruckId() == 3L && dto.getDate().equals(DATE)), same(user));

        doThrow(new IllegalArgumentException("Invalid fuel quantity"))
                .when(service).saveForm(any(), any());
        mvc.perform(post(BASE + "/save").locale(Locale.ENGLISH).param("date", "Sep 11, 2026").param("deductionDate", "2026-09-12")
                .param("truckId", "3").param("totalDestination", "missing").param("measurement", "Per trip").param("totalOilsChange", "45.75"))
                .andExpect(status().isOk()).andExpect(view().name("temporary/company-small-trucks/form"))
                .andExpect(model().hasErrors()).andExpect(model().attributeExists("statuses"));
    }

    @Test
    void rejectsReversedDateFilterWithoutQuerying() throws Exception {
        mvc.perform(get(BASE).locale(Locale.ENGLISH).param("startDate", "Sep 11, 2026").param("endDate", "Sep 01, 2026"))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl(BASE))
                .andExpect(flash().attributeExists("error"));
        verifyNoInteractions(service);
    }

    @Test
    void deletionRequiresPostAndReturnsToTemporaryList() throws Exception {
        mvc.perform(get(BASE + "/delete/7")).andExpect(status().isMethodNotAllowed());
        verify(service, never()).delete(anyLong());
        mvc.perform(post(BASE + "/delete/7")).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(BASE))
                .andExpect(flash().attribute("success", "Temporary company small truck entry deleted successfully"));
        verify(service).delete(7L);
    }

    @Test
    void bindsStatusFromEditFormAndRejectsUnknownStatus() throws Exception {
        mvc.perform(post(BASE + "/save").locale(Locale.ENGLISH).param("id", "7")
                .param("date", "Sep 11, 2026").param("deductionDate", "2026-09-12").param("truckId", "3")
                .param("totalDestination", "Route").param("measurement", "Per trip").param("totalOilsChange", "45.75").param("status", "DEDUCTED"))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl(BASE));
        verify(service).saveForm(argThat(dto -> dto.getId() == 7L && dto.getStatus() == sv.timdev.dto.Status.DEDUCTED), same(user));
        clearInvocations(service);
        mvc.perform(post(BASE + "/save").locale(Locale.ENGLISH).param("date", "Sep 11, 2026").param("deductionDate", "2026-09-12")
                .param("truckId", "3").param("totalDestination", "Route").param("measurement", "Per trip").param("totalOilsChange", "45.75")
                .param("status", "UNKNOWN"))
                .andExpect(view().name("temporary/company-small-trucks/form"))
                .andExpect(model().attributeHasFieldErrors("truckDto", "status"))
                .andExpect(model().attributeExists("statuses"));
        verify(service, never()).saveForm(any(), any());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void templateRoundTripsTextAndExcelDatesAndFormulaValues(boolean excelDate) throws Exception {
        byte[] template = template();
        assertTrue(TemporaryCompanySmallTruckExcelReader.read(upload(template)).isEmpty());
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(template))) {
            Sheet sheet = workbook.getSheetAt(0);
            sheet.getRow(2).getCell(0).setCellValue("កាលបរិច្ឆេទ");
            sheet.getRow(2).getCell(1).setCellValue("ស្លាកលេខ");
            fill(sheet, 5, excelDate);
            sheet.getRow(5).getCell(6).setCellFormula("E6*0.4");
            var rows = TemporaryCompanySmallTruckExcelReader.read(upload(bytes(workbook)));
            assertEquals(1, rows.size());
            assertNull(rows.get(0).error());
            assertEquals(6, rows.get(0).number());
            var dto = rows.get(0).dto();
            assertEquals(DATE, dto.getDate());
            assertEquals(DATE.plusDays(1), dto.getDeductionDate());
            assertEquals(1, dto.getKhb()); assertEquals(2, dto.getCoke());
            assertEquals(3, dto.getFsmcg()); assertEquals(4, dto.getOther());
            assertEquals("00123", dto.getLicensePlate());
            assertEquals("D-1", dto.getTotalDestination());
            assertEquals("Per trip", dto.getMeasurement());
            assertEquals(50.0, dto.getLitreQuantity());
            assertEquals(46.0, dto.getTotalOilsChange());
        }
    }

    @Test
    void importsValidRowsAndReportsExactExcelRowNumbersForInvalidRows() throws Exception {
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(template()))) {
            Sheet sheet = workbook.getSheetAt(0);
            fill(sheet, 5, false);
            fill(sheet, 7, false); sheet.getRow(7).getCell(4).setCellValue("1.2.3 km");
            fill(sheet, 8, false); sheet.getRow(8).getCell(3).setCellValue("missing");
            doThrow(new IllegalArgumentException("Invalid fuel quantity"))
                    .when(service).saveImport(argThat(dto -> dto.getTotalDestination().equals("missing")), any());
            var result = mvc.perform(multipart(BASE + "/import").file(upload(bytes(workbook))))
                    .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl(BASE + "/import"))
                    .andExpect(flash().attribute("success", "Imported successfully: 1 rows"))
                    .andExpect(flash().attribute("errorCount", 2)).andReturn();
            var errors = (List<?>) result.getFlashMap().get("errorDetails");
            assertTrue(errors.get(0).toString().startsWith("Row 8:"));
            assertTrue(errors.get(1).toString().startsWith("Row 9 (00123):"));
            verify(service, times(2)).saveImport(any(), same(user));
        }
    }

    @Test
    void handlesEmptyAndInvalidWorkbooksWithoutSaving() throws Exception {
        mvc.perform(multipart(BASE + "/import").file(upload(template())))
                .andExpect(flash().attribute("error", "No data rows found. Enter records starting at row 4."));
        mvc.perform(multipart(BASE + "/import").file(upload(new byte[] {1, 2, 3})))
                .andExpect(flash().attributeExists("error"));
        mvc.perform(multipart(BASE + "/import").file(upload(new byte[0])))
                .andExpect(flash().attributeExists("error"));
        verify(service, never()).saveImport(any(), any());
    }

    @Test
    void sharesCachedFormulaResultsAndLegacyUnitsWithOriginalImport() throws Exception {
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(template()))) {
            Sheet sheet = workbook.getSheetAt(0);
            fill(sheet, 3, false);
            Row row = sheet.getRow(3);
            row.getCell(0).setCellValue("11/09/26");
            row.getCell(4).setCellValue("1,250.5 km");
            row.getCell(5).setCellValue("ដឹកជញ្ជូន");
            row.getCell(6).setCellValue("50.25 L");
            row.getCell(7).setCellFormula("1/0");
            row.getCell(7).setCellValue(45.75);
            byte[] data = bytes(workbook);
            var original = new CompanySmallTruckService().readExcel(upload(data)).get(0);
            var parsed = TemporaryCompanySmallTruckExcelReader.read(upload(data)).get(0);
            assertNull(parsed.error());
            assertEquals(4, parsed.number());
            var temporary = parsed.dto();
            assertEquals(DATE, temporary.getDate());
            assertEquals(1250.5, temporary.getTotalKm());
            assertEquals("ដឹកជញ្ជូន", temporary.getMeasurement());
            assertEquals(50.0, temporary.getLitreQuantity());
            assertEquals(46.0, temporary.getTotalOilsChange());
            assertEquals(original.getDate(), temporary.getDate());
            assertEquals(original.getTotalKm(), temporary.getTotalKm());
            assertEquals(original.getMeasurement(), temporary.getMeasurement());
            assertEquals(original.getLitreQuantity(), temporary.getLitreQuantity());
            assertEquals(original.getTotalOilsChange(), temporary.getTotalOilsChange());
        }
    }

    @Test
    void missingDeductionDateIsRejectedInManualAndImportPaths() throws Exception {
        mvc.perform(post(BASE + "/save").locale(Locale.ENGLISH).param("date", "Sep 11, 2026")
                .param("truckId", "3").param("totalDestination", "Route").param("totalOilsChange", "45.75"))
                .andExpect(view().name("temporary/company-small-trucks/form"))
                .andExpect(model().attributeHasFieldErrors("truckDto", "deductionDate"));
        verify(service, never()).saveForm(any(), any());
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(template()))) {
            var sheet = workbook.getSheetAt(0); fill(sheet, 3, false); sheet.getRow(3).getCell(8).setBlank();
            var result = mvc.perform(multipart(BASE + "/import").file(upload(bytes(workbook))))
                    .andExpect(flash().attribute("errorCount", 1)).andReturn();
            assertTrue(result.getFlashMap().get("errorDetails").toString().contains("Deduction Date is required"));
            verify(service, never()).saveImport(any(), any());
        }
    }

    private byte[] template() throws Exception {
        return mvc.perform(get(BASE + "/import/template")).andExpect(status().isOk())
                .andExpect(content().contentType(XLSX))
                .andExpect(header().string("Content-Disposition", "attachment; filename=temporary_company_small_trucks_import_template.xlsx"))
                .andReturn().getResponse().getContentAsByteArray();
    }

    private void fill(Sheet sheet, int index, boolean excelDate) {
        Row row = sheet.createRow(index);
        Object[] values = {excelDate ? DATE : DATE.toString(), "00123", "5T", "D-1", 125.5,
                "Per trip", 50.25, 45.75, excelDate ? DATE.plusDays(1) : DATE.plusDays(1).toString(), 1, 2, 3, 4};
        for (int i = 0; i < values.length; i++) {
            if (values[i] == null) continue;
            Cell cell = row.createCell(i); cell.setCellStyle(sheet.getColumnStyle(i));
            if (values[i] instanceof LocalDate date) cell.setCellValue(date);
            else if (values[i] instanceof Number number) cell.setCellValue(number.doubleValue());
            else cell.setCellValue(values[i].toString());
        }
    }

    private byte[] bytes(Workbook workbook) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        workbook.write(output);
        return output.toByteArray();
    }

    private MockMultipartFile upload(byte[] bytes) {
        return new MockMultipartFile("file", "temporary.xlsx", XLSX, bytes);
    }
}
