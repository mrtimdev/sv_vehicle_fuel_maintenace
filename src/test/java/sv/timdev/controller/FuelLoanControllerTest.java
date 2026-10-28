package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.io.ByteArrayInputStream;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import sv.timdev.service.FuelLoanService;

class FuelLoanControllerTest {
    FuelLoanService service;
    MockMvc mvc;
    @BeforeEach void setup() {
        service = mock(FuelLoanService.class);
        mvc = MockMvcBuilders.standaloneSetup(new FuelLoanController(service)).build();
    }
    @Test void manualEntryUsesAuthenticatedUsername() throws Exception {
        mvc.perform(post("/fuel-loans/add").principal(() -> "admin").param("date", "2026-09-09").param("truckId", "1").param("quantity", "25.50"))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/fuel-loans"));
        verify(service).create(argThat(r -> r.getTruckId().equals(1L)), eq("admin"));
    }
    @Test void invalidManualDateReturnsFormErrors() throws Exception {
        when(service.list("", 0)).thenReturn(Page.empty());
        mvc.perform(post("/fuel-loans/add").principal(() -> "admin").param("date", "invalid").param("truckId", "1").param("quantity", "25.50"))
                .andExpect(status().isOk()).andExpect(view().name("fuel-loans/index"))
                .andExpect(model().attributeHasFieldErrors("fuelLoan", "date"));
        verify(service, never()).create(any(), any());
    }
    @Test void missingQuantityReturnsValidationError() throws Exception {
        when(service.list("", 0)).thenReturn(Page.empty());
        mvc.perform(post("/fuel-loans/add").principal(() -> "admin")
                .param("date", "2026-09-09").param("truckId", "1"))
                .andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("fuelLoan", "quantity"));
        verify(service, never()).create(any(), any());
    }

    @Test void editAndDeleteUseAuthenticatedUser() throws Exception {
        mvc.perform(post("/fuel-loans/edit/9").principal(() -> "editor").param("date", "2026-09-09")
                .param("truckId", "1").param("quantity", "10.00"))
                .andExpect(redirectedUrl("/fuel-loans"));
        verify(service).update(eq(9L), any(), eq("editor"));
        mvc.perform(post("/fuel-loans/delete/9").principal(() -> "editor"))
                .andExpect(redirectedUrl("/fuel-loans"));
        verify(service).delete(9L, "editor");
    }

    @Test void invalidEditKeepsEditMode() throws Exception {
        when(service.list("", 0)).thenReturn(Page.empty());
        mvc.perform(post("/fuel-loans/edit/9").principal(() -> "editor").param("date", "2026-09-09")
                .param("truckId", "1").param("quantity", "-1"))
                .andExpect(model().attribute("editingId", 9L))
                .andExpect(model().attributeHasFieldErrors("fuelLoan", "quantity"));
        verify(service, never()).update(any(), any(), any());
    }

    @Test void calculateBalanceUsesAuthenticatedUserAndReturnsToFuelLoans() throws Exception {
        mvc.perform(post("/fuel-loans/calculate/9").principal(() -> "manager"))
                .andExpect(redirectedUrl("/fuel-loans"))
                .andExpect(flash().attributeExists("success"));
        verify(service).calculateBalance(9L, "manager");
    }

    @Test void calculateMissingLoanShowsError() throws Exception {
        doThrow(new IllegalArgumentException("Fuel loan not found")).when(service).calculateBalance(99L, "admin");
        mvc.perform(post("/fuel-loans/calculate/99").principal(() -> "admin"))
                .andExpect(redirectedUrl("/fuel-loans"))
                .andExpect(flash().attribute("error", "Fuel loan not found"));
    }

    @Test void rejectsNonExcelUploads() throws Exception {
        mvc.perform(multipart("/fuel-loans/import").file(new MockMultipartFile("file", "data.csv", "text/csv", "Date,License Plate".getBytes())).principal(() -> "admin"))
                .andExpect(redirectedUrl("/fuel-loans")).andExpect(flash().attributeExists("error"));
        verifyNoInteractions(service);
    }

    @Test void usageEndpointReturnsModalDetails() throws Exception {
        var item = new sv.timdev.dto.FuelLoanUsageViewDTO.Usage(12L, "AB-001", java.time.LocalDate.of(2026, 9, 10),
                "DEPOT", sv.timdev.dto.Status.DEDUCTED, new java.math.BigDecimal("50.00"), "manager", null);
        when(service.usageDetails(9L)).thenReturn(new sv.timdev.dto.FuelLoanUsageViewDTO(9L, "AB-001", null,
                new java.math.BigDecimal("60.00"), new java.math.BigDecimal("10.00"), new java.math.BigDecimal("50.00"),
                sv.timdev.enums.FuelLoanStatus.PARTIAL, true, java.util.List.of(item)));
        mvc.perform(get("/fuel-loans/usage/9"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.loanId").value(9))
                .andExpect(jsonPath("$.totalUsed").value(50)).andExpect(jsonPath("$.deleteBlocked").value(true))
                .andExpect(jsonPath("$.usages[0].companyTruckId").value(12))
                .andExpect(jsonPath("$.usages[0].companyTruckStatus").value("DEDUCTED"));
    }

    @Test void missingUsageLoanReturnsNotFound() throws Exception {
        when(service.usageDetails(99L)).thenThrow(new IllegalArgumentException("Fuel loan not found"));
        mvc.perform(get("/fuel-loans/usage/99"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("Fuel loan not found"));
    }

    @Test void blockedDeletionShowsErrorWithoutSuccess() throws Exception {
        doThrow(new IllegalArgumentException("Cannot delete fuel loan: company truck record #12 is DEDUCTED."))
                .when(service).delete(9L, "admin");
        mvc.perform(post("/fuel-loans/delete/9").principal(() -> "admin"))
                .andExpect(redirectedUrl("/fuel-loans")).andExpect(flash().attributeExists("error"))
                .andExpect(flash().attributeCount(1));
    }

    @Test void indexShellAvoidsDataQueriesAndReturnsShell() throws Exception {
        mvc.perform(get("/fuel-loans").servletPath("/fuel-loans"))
                .andExpect(status().isOk())
                .andExpect(view().name("fuel-loans/index"))
                .andExpect(model().attribute("ajaxShell", true));
        verify(service, never()).list(any(), any(), any(), any(), any());
    }

    @Test void indexSuppliesBlockedLoanIdsForDisabledButtons() throws Exception {
        var loan = new sv.timdev.entity.FuelLoan(); loan.setId(9L);
        when(service.list(any(), any(), any(), any(), any())).thenReturn(new org.springframework.data.domain.PageImpl<>(java.util.List.of(loan)));
        when(service.deletionBlockedLoanIds(java.util.List.of(9L))).thenReturn(java.util.Set.of(9L));
        mvc.perform(get("/fuel-loans/data").servletPath("/fuel-loans/data"))
                .andExpect(status().isOk())
                .andExpect(view().name("fuel-loans/index :: results"))
                .andExpect(model().attribute("ajaxShell", false))
                .andExpect(model().attribute("deleteBlockedLoanIds", java.util.Set.of(9L)));
    }

    @Test void ajaxExportReturnsExcelFile() throws Exception {
        var loan = new sv.timdev.entity.FuelLoan(); loan.setId(9L);
        when(service.exportLoans(any(), any(), any(), any(), eq("page"), eq(0), eq("20"), any()))
                .thenReturn(java.util.List.of(loan));
        mvc.perform(post("/fuel-loans/ajax/export").param("scope", "page")
                .contentType("application/json").content("{\"ids\":[]}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"fuel_loans_report.xlsx\""))
                .andExpect(header().string("Content-Type", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
    }

    @Test void ajaxDeleteReturnsDeletedCount() throws Exception {
        when(service.deleteMultiple(java.util.List.of(9L, 10L), "admin")).thenReturn(2);
        mvc.perform(post("/fuel-loans/ajax/delete").principal(() -> "admin")
                .contentType("application/json").content("{\"ids\":[9, 10]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(2))
                .andExpect(jsonPath("$.message").value("2 fuel loan records deleted."));
    }
    @Test void autocompleteReturnsSelect2ResultsAndPagination() throws Exception {
        when(service.searchTrucks("ABC", 1)).thenReturn(new org.springframework.data.domain.PageImpl<>(
                java.util.List.of(new sv.timdev.dto.FuelLoanTruckOption(5L, "ABC-5")),
                org.springframework.data.domain.PageRequest.of(1, 20), 45));
        mvc.perform(get("/fuel-loans/trucks").param("q", "ABC").param("page", "2"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.results[0].id").value(5))
                .andExpect(jsonPath("$.results[0].text").value("ABC-5"))
                .andExpect(jsonPath("$.pagination.more").value(true));
    }

    @Test void templateRoundTripsThroughExcelParser() throws Exception {
        byte[] bytes = mvc.perform(get("/fuel-loans/template"))
                .andExpect(status().isOk()).andExpect(header().string("Content-Disposition", "attachment; filename=fuel-loans-template.xlsx"))
                .andReturn().getResponse().getContentAsByteArray();
        try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            assertEquals("Date", workbook.getSheetAt(0).getRow(0).getCell(0).getStringCellValue());
            assertEquals("License Plate", workbook.getSheetAt(0).getRow(0).getCell(1).getStringCellValue());
            assertEquals("@", workbook.getSheetAt(0).getColumnStyle(1).getDataFormatString());
            assertEquals("Quantity", workbook.getSheetAt(0).getRow(0).getCell(2).getStringCellValue());
        }
    }
}
