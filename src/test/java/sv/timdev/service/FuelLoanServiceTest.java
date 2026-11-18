package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.ArrayList;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import com.fasterxml.jackson.databind.ObjectMapper;
import sv.timdev.dto.FuelLoanRequest;
import sv.timdev.dto.Status;
import sv.timdev.entity.CompanyTruck;
import sv.timdev.entity.FuelLoanUsage;
import sv.timdev.repository.FuelLoanUsageRepository;
import sv.timdev.enums.FuelLoanStatus;
import sv.timdev.entity.FuelLoan;
import sv.timdev.entity.Truck;
import sv.timdev.repository.TruckRepository;
import java.util.Optional;
import sv.timdev.repository.FuelLoanRepository;
import sv.timdev.repository.CompanyTruckRepository;

@ExtendWith(MockitoExtension.class)
class FuelLoanServiceTest {
    @Mock FuelLoanRepository repository;
    @Mock AuditLogService audit;
    @Mock TruckRepository trucks;
    @Mock CompanyTruckRepository companyTrucks;
    @Mock FuelLoanUsageRepository usages;
    FuelLoanService service;

    @BeforeEach void setUp() { service = new FuelLoanService(repository, audit, new ObjectMapper(), trucks, companyTrucks, usages); }

    @Test void bigTruckLoanAllocationSkipsClearedRecordsAndKeepsPendingAndLegacyRecordsEligible() {
        var cleared = oilRecord(1L, 100.0);
        cleared.setClearStatus(sv.timdev.enums.ClearStatus.CLEARED);
        var pending = oilRecord(2L, 5.0);
        var legacy = oilRecord(3L, 3.0);
        legacy.setClearStatus(null);
        var loan = loan(1L, "20.00");
        when(companyTrucks.findByTruck_IdAndStatusOrderByIdAsc(1L, Status.PENDING))
                .thenReturn(List.of(cleared, pending, legacy));
        when(repository.findByTruck_IdAndStatusNotOrderByIdAsc(1L, FuelLoanStatus.COMPLETED)).thenReturn(List.of(loan));
        service.calculateForTruck(1L, "admin");
        assertEquals(new BigDecimal("12.00"), loan.getBalance());
        var saved = ArgumentCaptor.forClass(FuelLoanUsage.class);
        verify(usages, times(2)).save(saved.capture());
        assertEquals(List.of(2L, 3L), saved.getAllValues().stream().map(u -> u.getCompanyTruck().getId()).toList());
        verify(usages).sumByCompanyTruckIds(List.of(2L, 3L));
    }

    @Test void smallTruckLoanAllocationSkipsClearedRecordsAndKeepsPendingAndLegacyRecordsEligible() {
        var smallRecords = mock(sv.timdev.repository.CompanySmallTruckRepository.class);
        var smallUsages = mock(sv.timdev.repository.SmallTruckFuelLoanUsageRepository.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "companySmallTruckRepository", smallRecords);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "smallUsageRepository", smallUsages);
        var records = new ArrayList<sv.timdev.entity.CompanySmallTruck>();
        for (long id = 1; id <= 3; id++) {
            var record = new sv.timdev.entity.CompanySmallTruck();
            record.setId(id); record.setTruck(truck(1L, "SM-001"));
            record.setTotalOilsChange(id == 1 ? 100.0 : id == 2 ? 5.0 : 3.0);
            if (id == 1) record.setClearStatus(sv.timdev.enums.ClearStatus.CLEARED);
            if (id == 3) record.setClearStatus(null);
            records.add(record);
        }
        var loan = loan(1L, "20.00");
        when(smallRecords.findByTruck_IdAndStatusOrderByIdAsc(1L, Status.PENDING)).thenReturn(records);
        when(repository.findByTruck_IdAndStatusNotOrderByIdAsc(1L, FuelLoanStatus.COMPLETED)).thenReturn(List.of(loan));
        service.calculateForTruck(1L, "admin");
        assertEquals(new BigDecimal("12.00"), loan.getBalance());
        var saved = ArgumentCaptor.forClass(sv.timdev.entity.SmallTruckFuelLoanUsage.class);
        verify(smallUsages, times(2)).save(saved.capture());
        assertEquals(List.of(2L, 3L), saved.getAllValues().stream().map(u -> u.getCompanySmallTruck().getId()).toList());
        verify(smallUsages).sumByCompanySmallTruckIds(List.of(2L, 3L));
        verify(usages, never()).save(any());
    }

    @Test void smallTruckAllocationIsPersistedAndRepeatedCalculationDoesNotReuseFuel() {
        var smallRecords = mock(sv.timdev.repository.CompanySmallTruckRepository.class);
        var smallUsages = mock(sv.timdev.repository.SmallTruckFuelLoanUsageRepository.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "companySmallTruckRepository", smallRecords);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "smallUsageRepository", smallUsages);
        var record = new sv.timdev.entity.CompanySmallTruck();
        record.setId(9L); record.setTruck(truck(1L, "SM-001")); record.setTotalOilsChange(20.0);
        FuelLoan loan = new FuelLoan(); loan.setId(7L); loan.setTruck(record.getTruck());
        loan.setDate(LocalDate.of(2026, 10, 5)); loan.setQuantity(new BigDecimal("30.00"));
        loan.setBalance(new BigDecimal("30.00")); loan.setStatus(FuelLoanStatus.PENDING);
        when(smallRecords.findByTruck_IdAndStatusOrderByIdAsc(1L, Status.PENDING)).thenReturn(List.of(record));
        when(repository.findByTruck_IdAndStatusNotOrderByIdAsc(1L, FuelLoanStatus.COMPLETED)).thenReturn(List.of(loan));
        service.calculateForTruck(1L, "manager");
        assertEquals(new BigDecimal("10.00"), loan.getBalance());
        assertEquals(FuelLoanStatus.PARTIAL, loan.getStatus());
        var captured = ArgumentCaptor.forClass(sv.timdev.entity.SmallTruckFuelLoanUsage.class);
        verify(smallUsages).save(captured.capture());
        assertSame(record, captured.getValue().getCompanySmallTruck());
        assertEquals(new BigDecimal("20.00"), captured.getValue().getQuantity());
        var total = mock(sv.timdev.repository.SmallTruckFuelLoanUsageRepository.UsedQuantity.class);
        when(total.getCompanySmallTruckId()).thenReturn(9L);
        when(total.getQuantity()).thenReturn(new BigDecimal("20.00"));
        when(smallUsages.sumByCompanySmallTruckIds(List.of(9L))).thenReturn(List.of(total));
        service.calculateForTruck(1L, "manager");
        verify(smallUsages, times(1)).save(any());
        assertEquals(new BigDecimal("10.00"), loan.getBalance());
        var balance = service.companySmallTruckBalances(List.of(record)).get(9L);
        assertTrue(balance.isDepleted());
    }

    @Test void manualEntryCapturesCreatorAndAuditWithSavedId() {
        when(repository.save(any())).thenAnswer(call -> {
            FuelLoan loan = call.getArgument(0); loan.setId(25L); return loan;
        });
        FuelLoanRequest request = new FuelLoanRequest(); request.setQuantity(new java.math.BigDecimal("25.50"));
        request.setDate(LocalDate.of(2026, 9, 9)); request.setTruckId(1L);
        when(trucks.findById(1L)).thenReturn(Optional.of(truck(1L, "AB-001")));
        FuelLoan loan = service.create(request, "manager");
        assertEquals("AB-001", loan.getTruck().getLicensePlate());
        assertEquals("manager", loan.getCreatedBy());
        assertEquals("MANUAL", loan.getSource());
        assertEquals(new java.math.BigDecimal("25.50"), loan.getQuantity());
        assertNotNull(loan.getCreatedAt());
        verify(audit).log(eq("CREATE"), eq("FuelLoan"), eq(25L), isNull(), contains("AB-001"),
                eq("manager"), isNull(), isNull(), eq("Fuel loan created via MANUAL"));
    }

    @Test void importsXlsxExcelDatesAndTextDatesWithAudit() throws Exception {
        try (Workbook workbook = new XSSFWorkbook()) {
            var sheet = workbook.createSheet();
            sheet.createRow(0).createCell(0).setCellValue("Date");
            sheet.getRow(0).createCell(1).setCellValue("License Plate");
            var date = sheet.createRow(1).createCell(0);
            date.setCellValue(LocalDate.of(2026, 9, 9));
            var style = workbook.createCellStyle();
            style.setDataFormat(workbook.createDataFormat().getFormat("yyyy-mm-dd")); date.setCellStyle(style);
            sheet.getRow(1).createCell(1).setCellValue("001-AB");
            sheet.createRow(3).createCell(0).setCellValue("2026-09-10");
            sheet.getRow(3).createCell(1).setCellValue(" SMALL-2 ");
            when(trucks.findByLicensePlate("001-AB")).thenReturn(Optional.of(truck(1L, "001-AB")));
            when(trucks.findByLicensePlate("SMALL-2")).thenReturn(Optional.of(truck(2L, "SMALL-2")));
            assertEquals(2, service.importExcel(input(workbook), "admin"));
            var loans = ArgumentCaptor.forClass(FuelLoan.class);
            verify(repository, times(2)).save(loans.capture());
            assertEquals(LocalDate.of(2026, 9, 9), loans.getAllValues().get(0).getDate());
            assertEquals("001-AB", loans.getAllValues().get(0).getTruck().getLicensePlate());
            assertEquals("SMALL-2", loans.getAllValues().get(1).getTruck().getLicensePlate());
            assertTrue(loans.getAllValues().stream().allMatch(l -> l.getSource().equals("EXCEL") && l.getCreatedBy().equals("admin")));
            verify(audit, times(2)).log(eq("CREATE"), eq("FuelLoan"), isNull(), isNull(), anyString(), eq("admin"), isNull(), isNull(), eq("Fuel loan created via EXCEL"));
        }
    }

    @Test void supportsXlsAndReorderedHeaders() throws Exception {
        try (Workbook workbook = new HSSFWorkbook()) {
            var sheet = workbook.createSheet();
            sheet.createRow(0).createCell(0).setCellValue("License Plate");
            sheet.getRow(0).createCell(1).setCellValue("Date");
            sheet.createRow(1).createCell(0).setCellValue("AB-01");
            sheet.getRow(1).createCell(1).setCellValue("2026-09-09");
            when(trucks.findByLicensePlate("AB-01")).thenReturn(Optional.of(truck(1L, "AB-01")));
            assertEquals(1, service.importExcel(input(workbook), "admin"));
        }
    }

    @Test void invalidLaterRowPreventsAllWrites() throws Exception {
        try (Workbook workbook = new XSSFWorkbook()) {
            var sheet = workbook.createSheet();
            sheet.createRow(0).createCell(0).setCellValue("Date");
            sheet.getRow(0).createCell(1).setCellValue("License Plate");
            sheet.createRow(1).createCell(0).setCellValue("2026-09-09");
            sheet.getRow(1).createCell(1).setCellValue("VALID");
            sheet.createRow(2).createCell(0).setCellValue("2026-02-30");
            sheet.getRow(2).createCell(1).setCellValue("INVALID");
            when(trucks.findByLicensePlate("VALID")).thenReturn(Optional.of(truck(1L, "VALID")));
            var error = assertThrows(IllegalArgumentException.class, () -> service.importExcel(input(workbook), "admin"));
            assertTrue(error.getMessage().contains("Row 3"));
            verifyNoInteractions(repository, audit);
        }
    }

    @Test void rejectsMissingHeadersAndEmptyWorkbook() throws Exception {
        try (Workbook workbook = new XSSFWorkbook()) {
            workbook.createSheet().createRow(0).createCell(0).setCellValue("Wrong");
            assertThrows(IllegalArgumentException.class, () -> service.importExcel(input(workbook), "admin"));
            verifyNoInteractions(repository, audit);
        }
    }

    @Test void rejectsMissingManualTruck() {
        FuelLoanRequest request = new FuelLoanRequest(); request.setQuantity(new java.math.BigDecimal("25.50")); request.setDate(LocalDate.now()); request.setTruckId(null);
        assertThrows(IllegalArgumentException.class, () -> service.create(request, "admin"));
        verifyNoInteractions(repository, audit);
    }

    @Test void unknownImportedTruckRejectsWholeWorkbook() throws Exception {
        try (Workbook workbook = new XSSFWorkbook()) {
            var sheet = workbook.createSheet();
            sheet.createRow(0).createCell(0).setCellValue("Date");
            sheet.getRow(0).createCell(1).setCellValue("License Plate");
            sheet.createRow(1).createCell(0).setCellValue("2026-09-09");
            sheet.getRow(1).createCell(1).setCellValue("UNKNOWN");
            var error = assertThrows(IllegalArgumentException.class,
                    () -> service.importExcel(input(workbook), "admin"));
            assertTrue(error.getMessage().contains("Row 2: Truck not found"));
            verifyNoInteractions(repository, audit);
        }
    }

    @Test void unknownManualTruckIsRejected() {
        FuelLoanRequest request = new FuelLoanRequest(); request.setQuantity(new java.math.BigDecimal("25.50"));
        request.setDate(LocalDate.now()); request.setTruckId(999L);
        assertThrows(IllegalArgumentException.class, () -> service.create(request, "admin"));
        verifyNoInteractions(repository, audit);
    }

    @Test void rejectsInvalidManualQuantities() {
        for (String value : new String[] {"0", "-1", "1.001", "10000000000"}) {
            FuelLoanRequest request = new FuelLoanRequest();
            request.setDate(LocalDate.now()); request.setTruckId(1L);
            request.setQuantity(new java.math.BigDecimal(value));
            assertThrows(IllegalArgumentException.class, () -> service.create(request, "admin"));
        }
        verifyNoInteractions(repository, audit, trucks);
    }

    @Test void invalidExcelQuantityReportsRowWithoutWrites() throws Exception {
        try (Workbook workbook = new XSSFWorkbook()) {
            var sheet = workbook.createSheet();
            sheet.createRow(0).createCell(0).setCellValue("Date");
            sheet.getRow(0).createCell(1).setCellValue("License Plate");
            sheet.createRow(1).createCell(0).setCellValue("2026-09-09");
            sheet.getRow(1).createCell(1).setCellValue("AB-01");
            sheet.getRow(1).createCell(2).setCellValue(-5);
            var error = assertThrows(IllegalArgumentException.class, () -> service.importExcel(input(workbook), "admin"));
            assertTrue(error.getMessage().contains("Row 2: Quantity must be greater than zero"));
            verifyNoInteractions(repository, audit, trucks);
        }
    }

    @Test void editsLoanAndAuditsBeforeAndAfter() {
        FuelLoan loan = new FuelLoan(); loan.setId(9L); loan.setDate(LocalDate.of(2026, 9, 9));
        loan.setTruck(truck(1L, "OLD")); loan.setQuantity(new java.math.BigDecimal("10.00"));
        loan.setCreatedBy("original"); loan.setSource("EXCEL");
        when(repository.findById(9L)).thenReturn(Optional.of(loan));
        when(trucks.findById(2L)).thenReturn(Optional.of(truck(2L, "NEW")));
        FuelLoanRequest request = new FuelLoanRequest(); request.setDate(LocalDate.of(2026, 9, 10));
        request.setTruckId(2L); request.setQuantity(new java.math.BigDecimal("20.00"));
        service.update(9L, request, "editor");
        assertEquals("NEW", loan.getTruck().getLicensePlate());
        assertEquals("original", loan.getCreatedBy());
        assertEquals("EXCEL", loan.getSource());
        verify(audit).log(eq("UPDATE"), eq("FuelLoan"), eq(9L), contains("OLD"), contains("NEW"), eq("editor"), isNull(), isNull(), anyString());
    }

    @Test void deletesLegacyLoanAndKeepsAuditSnapshot() {
        FuelLoan loan = new FuelLoan(); loan.setId(9L); loan.setDate(LocalDate.of(2026, 9, 9));
        loan.setTruck(truck(1L, "OLD"));
        when(repository.findById(9L)).thenReturn(Optional.of(loan));
        service.delete(9L, "admin");
        verify(repository).delete(loan);
        verify(audit).log(eq("DELETE"), eq("FuelLoan"), eq(9L), contains("OLD"), isNull(), eq("admin"), isNull(), isNull(), anyString());
    }

    @Test void fiftyOilAgainstSixtyLoanStoresUsageAndLeavesTenPartial() {
        FuelLoan loan = loan(1L, "60.00");
        CompanyTruck record = oilRecord(10L, 50.0);
        Ledger ledger = ledger(List.of(loan), List.of(record));
        service.calculateBalance(1L, "admin");
        assertEquals(new BigDecimal("10.00"), loan.getBalance());
        assertEquals(FuelLoanStatus.PARTIAL, loan.getStatus());
        assertEquals(new BigDecimal("60.00"), loan.getQuantity());
        assertEquals(50.0, record.getTotalOilsChange());
        assertEquals(1, ledger.usages.size());
        FuelLoanUsage usage = ledger.usages.get(0);
        assertSame(loan, usage.getFuelLoan());
        assertSame(record, usage.getCompanyTruck());
        assertEquals(new BigDecimal("50.00"), usage.getQuantity());
        assertEquals("admin", usage.getCreatedBy());
        assertNotNull(usage.getCreatedAt());
        verify(repository).findByTruck_IdAndStatusNotOrderByIdAsc(1L, FuelLoanStatus.COMPLETED);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(doubles = {60, 75})
    void exactAndExcessOilCompleteWithZeroBalance(double oil) {
            FuelLoan loan = loan(1L, "60.00");
            Ledger ledger = ledger(List.of(loan), List.of(oilRecord(10L, oil)));
            service.calculateBalance(1L, "admin");
            assertEquals(new BigDecimal("0.00"), loan.getBalance());
            assertEquals(FuelLoanStatus.COMPLETED, loan.getStatus());
            assertEquals(new BigDecimal("60.00"), ledger.usages.get(0).getQuantity());
    }

    @Test void noPendingOilKeepsFullBalancePending() {
        FuelLoan loan = loan(1L, "60.00");
        Ledger ledger = ledger(List.of(loan), List.of());
        service.calculateBalance(1L, "admin");
        assertEquals(new BigDecimal("60.00"), loan.getBalance());
        assertEquals(FuelLoanStatus.PENDING, loan.getStatus());
        assertTrue(ledger.usages.isEmpty());
    }

    @Test void nullZeroNegativeAndNonFiniteOilDoNotRepayLoan() {
        FuelLoan loan = loan(1L, "60.00");
        Ledger ledger = ledger(List.of(loan), List.of(oilRecord(1L, null), oilRecord(2L, 0.0),
                oilRecord(3L, -5.0), oilRecord(4L, Double.NaN), oilRecord(5L, Double.POSITIVE_INFINITY)));
        service.calculateBalance(1L, "admin");
        assertEquals(new BigDecimal("60.00"), loan.getBalance());
        assertEquals(FuelLoanStatus.PENDING, loan.getStatus());
        assertTrue(ledger.usages.isEmpty());
    }

    @Test void skipsOtherTrucksAndNonPendingCompanyRecords() {
        FuelLoan loan = loan(1L, "60.00");
        CompanyTruck deducted = oilRecord(1L, 100.0); deducted.setStatus(Status.DEDUCTED);
        CompanyTruck completed = oilRecord(2L, 100.0); completed.setStatus(Status.COMPLETED);
        CompanyTruck other = oilRecord(3L, 100.0); other.setTruck(truck(2L, "OTHER"));
        CompanyTruck pending = oilRecord(4L, 5.0);
        Ledger ledger = ledger(List.of(loan), List.of(deducted, completed, other, pending));
        service.calculateBalance(1L, "admin");
        assertEquals(new BigDecimal("55.00"), loan.getBalance());
        assertEquals(1, ledger.usages.size());
        assertSame(pending, ledger.usages.get(0).getCompanyTruck());
    }

    @Test void allocatesByIdAcrossRowsAndDoesNotDuplicateUsageOnRepeat() {
        FuelLoan first = loan(1L, "60.00");
        FuelLoan second = loan(2L, "20.00");
        FuelLoan third = loan(3L, "5.00");
        second.setDate(first.getDate().minusDays(1));
        Ledger ledger = ledger(List.of(third, second, first), List.of(oilRecord(11L, 15.0), oilRecord(10L, 50.0)));
        service.calculateBalance(1L, "admin");
        assertEquals(FuelLoanStatus.COMPLETED, first.getStatus());
        assertEquals(new BigDecimal("15.00"), second.getBalance());
        assertEquals(FuelLoanStatus.PARTIAL, second.getStatus());
        assertEquals(FuelLoanStatus.PENDING, third.getStatus());
        assertEquals(List.of(10L, 11L, 11L), ledger.usages.stream().map(u -> u.getCompanyTruck().getId()).toList());
        assertEquals(List.of(new BigDecimal("50.00"), new BigDecimal("10.00"), new BigDecimal("5.00")),
                ledger.usages.stream().map(FuelLoanUsage::getQuantity).toList());
        clearInvocations(usages, repository, audit);
        service.calculateBalance(1L, "admin");
        assertEquals(3, ledger.usages.size());
        verify(usages, never()).save(any());
        verify(repository, never()).save(any());
        verifyNoInteractions(audit);
    }

    @Test void partialLoanResumesFromBalanceAndCompletedLoanIsExcluded() {
        FuelLoan loan = loan(1L, "60.00");
        Ledger ledger = ledger(List.of(loan), List.of(oilRecord(10L, 50.0)));
        service.calculateBalance(1L, "admin");
        assertEquals(new BigDecimal("10.00"), loan.getBalance());
        assertEquals(FuelLoanStatus.PARTIAL, loan.getStatus());
        FuelLoanUsage originalUsage = ledger.usages.get(0);
        ledger.records.add(oilRecord(11L, 50.0));
        service.calculateBalance(1L, "admin");
        assertEquals(new BigDecimal("0.00"), loan.getBalance());
        assertEquals(FuelLoanStatus.COMPLETED, loan.getStatus());
        assertEquals(2, ledger.usages.size());
        assertSame(originalUsage, ledger.usages.get(0));
        assertEquals(new BigDecimal("10.00"), ledger.usages.get(1).getQuantity());
        ledger.records.add(oilRecord(12L, 50.0));
        service.calculateBalance(1L, "admin");
        assertEquals(FuelLoanStatus.COMPLETED, loan.getStatus());
        assertEquals(2, ledger.usages.size());
    }

    @Test void olderPartialLoanUsesNewRecordBeforeNewPendingLoan() {
        FuelLoan partial = loan(1L, "60.00");
        Ledger ledger = ledger(List.of(partial), List.of(oilRecord(10L, 50.0)));
        service.calculateBalance(1L, "admin");
        FuelLoan pending = loan(2L, "20.00");
        ledger.loans.add(pending);
        ledger.records.add(oilRecord(11L, 50.0));
        service.calculateForTruck(1L, "admin");
        assertEquals(FuelLoanStatus.COMPLETED, partial.getStatus());
        assertEquals(FuelLoanStatus.COMPLETED, pending.getStatus());
        assertEquals(new BigDecimal("0.00"), pending.getBalance());
        assertEquals(new BigDecimal("10.00"), ledger.usages.get(1).getQuantity());
        assertSame(partial, ledger.usages.get(1).getFuelLoan());
        assertEquals(new BigDecimal("20.00"), ledger.usages.get(2).getQuantity());
        assertSame(pending, ledger.usages.get(2).getFuelLoan());
        assertSame(ledger.usages.get(1).getCompanyTruck(), ledger.usages.get(2).getCompanyTruck());
    }

    @Test void fractionalOilUsesDecimalArithmetic() {
        FuelLoan loan = loan(1L, "0.30");
        ledger(List.of(loan), List.of(oilRecord(10L, 0.1), oilRecord(11L, 0.2)));
        service.calculateBalance(1L, "admin");
        assertEquals(new BigDecimal("0.00"), loan.getBalance());
        assertEquals(FuelLoanStatus.COMPLETED, loan.getStatus());
    }

    @Test void createAppliesToCompanyTruckLinkedToCompletedLoanWhenOilRemains() {
        FuelLoan old = loan(1L, "30.00");
        Ledger ledger = ledger(List.of(old), List.of(oilRecord(10L, 50.0)));
        service.calculateBalance(1L, "admin");
        assertEquals(FuelLoanStatus.COMPLETED, old.getStatus());
        assertEquals(new BigDecimal("0.00"), old.getBalance());
        when(trucks.findById(1L)).thenReturn(Optional.of(old.getTruck()));
        FuelLoan added = service.create(request(1L, "60.00"), "admin");
        assertEquals(new BigDecimal("40.00"), added.getBalance());
        assertEquals(FuelLoanStatus.PARTIAL, added.getStatus());
        assertEquals(2, ledger.usages.size());
        assertEquals(new BigDecimal("30.00"), ledger.usages.get(0).getQuantity());
        assertEquals(new BigDecimal("20.00"), ledger.usages.get(1).getQuantity());
        var balance = service.companyTruckBalances(List.of(oilRecord(10L, 50.0))).get(10L);
        assertEquals("50 L", balance.getLoanQuantityFormat());
        assertEquals("0 L", balance.getRemainingQuantityFormat());
    }

    @Test void appliesToCompletedLoanRecordAndContinuesWithNextEligibleRecord() {
        FuelLoan old = loan(1L, "30.00");
        Ledger ledger = ledger(List.of(old), List.of(oilRecord(10L, 50.0)));
        service.calculateBalance(1L, "admin");
        ledger.records.add(oilRecord(11L, 25.0));
        when(trucks.findById(1L)).thenReturn(Optional.of(old.getTruck()));
        FuelLoan added = service.create(request(1L, "60.00"), "admin");
        assertEquals(new BigDecimal("15.00"), added.getBalance());
        assertEquals(FuelLoanStatus.PARTIAL, added.getStatus());
        assertEquals(List.of(10L, 10L, 11L), ledger.usages.stream().map(u -> u.getCompanyTruck().getId()).toList());
        assertEquals(new BigDecimal("20.00"), ledger.usages.get(1).getQuantity());
        assertEquals(new BigDecimal("25.00"), ledger.usages.get(2).getQuantity());
    }

    @Test void completedLinkedLoanAllowsFurtherDeductionWhenOilIncreases() {
        FuelLoan completed = loan(1L, "30.00");
        FuelLoan partial = loan(2L, "60.00");
        CompanyTruck shared = oilRecord(10L, 50.0);
        Ledger ledger = ledger(List.of(completed, partial), List.of(shared));
        service.calculateForTruck(1L, "admin");
        assertEquals(FuelLoanStatus.COMPLETED, completed.getStatus());
        assertEquals(new BigDecimal("40.00"), partial.getBalance());
        assertEquals(2, ledger.usages.size());

        shared.setTotalOilsChange(100.0);
        ledger.records.add(oilRecord(11L, 25.0));
        service.calculateForTruck(1L, "admin");
        assertEquals(new BigDecimal("0.00"), partial.getBalance());
        assertEquals(FuelLoanStatus.COMPLETED, partial.getStatus());
        assertEquals(List.of(10L, 10L, 10L), ledger.usages.stream().map(u -> u.getCompanyTruck().getId()).toList());
        assertEquals(new BigDecimal("40.00"), ledger.usages.get(2).getQuantity());
    }

    @Test void multipleLoansAccumulateOnSingleCompanyTruckRecordUpToCapacity() {
        CompanyTruck record = oilRecord(17419L, 272.0);
        FuelLoan loan1 = loan(1L, "150.00");
        FuelLoan loan2 = loan(2L, "90.00");
        Ledger ledger = ledger(List.of(loan1, loan2), List.of(record));

        service.calculateForTruck(1L, "admin");

        assertEquals(FuelLoanStatus.COMPLETED, loan1.getStatus());
        assertEquals(new BigDecimal("0.00"), loan1.getBalance());
        assertEquals(FuelLoanStatus.COMPLETED, loan2.getStatus());
        assertEquals(new BigDecimal("0.00"), loan2.getBalance());
        assertEquals(2, ledger.usages.size());
        assertEquals(new BigDecimal("150.00"), ledger.usages.get(0).getQuantity());
        assertEquals(new BigDecimal("90.00"), ledger.usages.get(1).getQuantity());

        var balance = service.companyTruckBalances(List.of(record)).get(17419L);
        assertEquals("240 L", balance.getLoanQuantityFormat());
        assertEquals("32 L", balance.getRemainingQuantityFormat());
    }

    @Test void editingReplacesOwnUsageAndPreservesOtherLoanUsage() {
        FuelLoan first = loan(1L, "60.00");
        FuelLoan partial = loan(2L, "30.00");
        FuelLoan pending = loan(3L, "10.00");
        Ledger ledger = ledger(List.of(first, partial, pending), List.of(oilRecord(10L, 70.0), oilRecord(11L, 10.0)));
        when(trucks.findById(1L)).thenReturn(Optional.of(first.getTruck()));
        service.calculateBalance(1L, "admin");
        FuelLoanUsage retained = ledger.usages.get(1);
        service.update(1L, request(1L, "40.00"), "admin");
        assertEquals(FuelLoanStatus.COMPLETED, first.getStatus());
        assertEquals(FuelLoanStatus.COMPLETED, partial.getStatus());
        assertEquals(new BigDecimal("0.00"), partial.getBalance());
        assertEquals(FuelLoanStatus.COMPLETED, pending.getStatus());
        assertTrue(ledger.usages.contains(retained));
        assertEquals(new BigDecimal("40.00"), ledger.usages.stream().filter(u -> u.getFuelLoan() == first)
                .map(FuelLoanUsage::getQuantity).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    @Test void movingLoanReleasesOldTruckUsageAndCalculatesBothTrucks() {
        FuelLoan moved = loan(1L, "60.00");
        FuelLoan pending = loan(2L, "30.00");
        CompanyTruck otherOil = oilRecord(20L, 5.0); otherOil.setTruck(truck(2L, "OTHER"));
        Ledger ledger = ledger(List.of(moved, pending), List.of(oilRecord(10L, 50.0), otherOil));
        when(trucks.findById(2L)).thenReturn(Optional.of(otherOil.getTruck()));
        service.calculateBalance(1L, "admin");
        service.update(1L, request(2L, "60.00"), "admin");
        assertEquals(new BigDecimal("55.00"), moved.getBalance());
        assertEquals(FuelLoanStatus.COMPLETED, pending.getStatus());
        assertTrue(ledger.usages.stream().allMatch(u -> u.getFuelLoan().getTruck().getId()
                .equals(u.getCompanyTruck().getTruck().getId())));
    }

    @Test void deletionRemovesLinkedUsageAndAutomaticallyRepaysPendingLoans() {
        FuelLoan first = loan(1L, "60.00");
        FuelLoan second = loan(2L, "30.00");
        Ledger ledger = ledger(List.of(first, second), List.of(oilRecord(10L, 60.0)));
        service.calculateBalance(1L, "admin");
        service.delete(1L, "admin");
        assertEquals(FuelLoanStatus.COMPLETED, second.getStatus());
        assertEquals(new BigDecimal("0.00"), second.getBalance());
        assertEquals(1, ledger.usages.size());
        assertSame(second, ledger.usages.get(0).getFuelLoan());
        var order = inOrder(usages, repository);
        order.verify(usages).deleteAll(anyList());
        order.verify(usages).flush();
        order.verify(repository).delete(first);
    }

    @Test void excelImportCalculatesAfterSavingAllRows() throws Exception {
        Ledger ledger = ledger(List.of(), List.of(oilRecord(10L, 40.0)));
        when(trucks.findByLicensePlate("AB-001")).thenReturn(Optional.of(truck(1L, "AB-001")));
        try (Workbook workbook = new XSSFWorkbook()) {
            var sheet = workbook.createSheet();
            sheet.createRow(0).createCell(0).setCellValue("Date");
            sheet.getRow(0).createCell(1).setCellValue("License Plate");
            for (int i = 1; i <= 2; i++) {
                sheet.createRow(i).createCell(0).setCellValue("2026-09-09");
                sheet.getRow(i).createCell(1).setCellValue("AB-001");
            }
            assertEquals(2, service.importExcel(input(workbook), "admin"));
        }
        assertEquals(FuelLoanStatus.COMPLETED, ledger.loans.get(0).getStatus());
        assertEquals(new BigDecimal("11.00"), ledger.loans.get(1).getBalance());
        assertEquals(FuelLoanStatus.PARTIAL, ledger.loans.get(1).getStatus());
        assertEquals(2, ledger.usages.size());
        verify(companyTrucks).findByTruck_IdAndStatusOrderByIdAsc(1L, Status.PENDING);
    }

    @Test void companyTruckListShowsUsedLoanQuantityEvenForDeductedRecords() {
        FuelLoan loan = loan(1L, "60.00");
        CompanyTruck record = oilRecord(10L, 50.0);
        CompanyTruck unused = oilRecord(11L, 20.0);
        ledger(List.of(loan), List.of(record));
        service.calculateBalance(1L, "admin");
        record.setStatus(Status.DEDUCTED);
        var balances = service.companyTruckBalances(List.of(record, unused));
        assertEquals("50 L", balances.get(10L).getLoanQuantityFormat());
        assertEquals("0 L", balances.get(10L).getRemainingQuantityFormat());
        assertTrue(balances.get(10L).isDepleted());
        assertEquals("0 L", balances.get(11L).getLoanQuantityFormat());
        assertEquals("20 L", balances.get(11L).getRemainingQuantityFormat());
        assertFalse(balances.get(11L).isDepleted());
    }

    @Test void companyTruckDisplayClampsNegativeRemainingOil() {
        var balance = sv.timdev.dto.CompanyTruckFuelBalance.from(50.0, new BigDecimal("60.00"), new BigDecimal("60.00"));
        assertEquals("0 L", balance.getRemainingQuantityFormat());
        assertTrue(balance.isDepleted());
        assertEquals("60 L", balance.getLoanQuantityFormat());
    }

    @Test void deductedLinkedCompanyTruckBlocksDeletionBeforeAnyWrites() {
        FuelLoan loan = loan(1L, "60.00");
        CompanyTruck pending = oilRecord(10L, 30.0);
        CompanyTruck deducted = oilRecord(11L, 30.0); deducted.setStatus(Status.DEDUCTED);
        when(repository.findById(1L)).thenReturn(Optional.of(loan));
        when(companyTrucks.findUsedByFuelLoanForUpdate(1L)).thenReturn(List.of(pending, deducted));
        var error = assertThrows(IllegalArgumentException.class, () -> service.delete(1L, "admin"));
        assertTrue(error.getMessage().contains("#11 is DEDUCTED"));
        verify(repository, never()).delete(any());
        verifyNoInteractions(usages, audit);
    }

    @Test void usageDetailsIncludeCompanyRecordsTotalsAndDeletionRestriction() {
        FuelLoan loan = loan(1L, "60.00"); loan.setBalance(new BigDecimal("10.00")); loan.setStatus(FuelLoanStatus.PARTIAL);
        CompanyTruck first = oilRecord(10L, 30.0); first.setDate(LocalDate.of(2026, 9, 10)); first.setTotalDestination("DEPOT");
        CompanyTruck second = oilRecord(11L, 20.0); second.setStatus(Status.DEDUCTED);
        when(repository.findById(1L)).thenReturn(Optional.of(loan));
        when(usages.findByFuelLoan_IdOrderByCompanyTruck_IdAscIdAsc(1L)).thenReturn(List.of(
                new FuelLoanUsage(loan, first, new BigDecimal("30.00"), "manager"),
                new FuelLoanUsage(loan, second, new BigDecimal("20.00"), "admin")));
        var details = service.usageDetails(1L);
        assertEquals("AB-001", details.licensePlate());
        assertEquals(new BigDecimal("50.00"), details.totalUsed());
        assertEquals(new BigDecimal("10.00"), details.balance());
        assertTrue(details.deleteBlocked());
        assertEquals(2, details.usages().size());
        assertEquals(10L, details.usages().get(0).companyTruckId());
        assertEquals("DEPOT", details.usages().get(0).destination());
        assertEquals("manager", details.usages().get(0).createdBy());
        assertEquals(Status.DEDUCTED, details.usages().get(1).companyTruckStatus());
        verify(repository, never()).save(any());
        verifyNoInteractions(audit);
    }

    @Test void unusedLoanReturnsEmptyUsageAndZeroTotal() {
        when(repository.findById(1L)).thenReturn(Optional.of(loan(1L, "60.00")));
        var details = service.usageDetails(1L);
        assertTrue(details.usages().isEmpty());
        assertEquals(BigDecimal.ZERO, details.totalUsed());
        assertFalse(details.deleteBlocked());
    }

    private record Total(Long companyTruckId, BigDecimal quantity) implements FuelLoanUsageRepository.UsedQuantity {
        public Long getCompanyTruckId() { return companyTruckId; }
        public BigDecimal getQuantity() { return quantity; }
    }

    private static class Ledger {
        final List<FuelLoan> loans;
        final List<CompanyTruck> records;
        final List<FuelLoanUsage> usages = new ArrayList<>();
        Ledger(List<FuelLoan> loans, List<CompanyTruck> records) {
            this.loans = new ArrayList<>(loans); this.records = new ArrayList<>(records);
        }
    }

    private Ledger ledger(List<FuelLoan> loans, List<CompanyTruck> records) {
        Ledger ledger = new Ledger(loans, records);
        // These stubs model stored rows across separate service calls.
        lenient().when(repository.findById(anyLong())).thenAnswer(call -> ledger.loans.stream()
                .filter(l -> l.getId().equals(call.getArgument(0))).findFirst());
        lenient().when(repository.findByTruck_IdAndStatusNotOrderByIdAsc(anyLong(), eq(FuelLoanStatus.COMPLETED)))
                .thenAnswer(call -> ledger.loans.stream().filter(l -> l.getTruck().getId().equals(call.getArgument(0))
                        && l.getStatus() != FuelLoanStatus.COMPLETED).sorted(java.util.Comparator.comparing(FuelLoan::getId)).toList());
        lenient().when(companyTrucks.findByTruck_IdAndStatusOrderByIdAsc(anyLong(), eq(Status.PENDING)))
                .thenAnswer(call -> ledger.records.stream().filter(r -> r.getTruck().getId().equals(call.getArgument(0))
                        && r.getStatus() == Status.PENDING).sorted(java.util.Comparator.comparing(CompanyTruck::getId)).toList());
        lenient().when(repository.save(any())).thenAnswer(call -> {
            FuelLoan loan = call.getArgument(0);
            if (loan.getId() == null) loan.setId(ledger.loans.stream().mapToLong(FuelLoan::getId).max().orElse(0) + 1);
            if (!ledger.loans.contains(loan)) ledger.loans.add(loan);
            return loan;
        });
        lenient().doAnswer(call -> { ledger.loans.remove(call.getArgument(0)); return null; }).when(repository).delete(any());
        lenient().when(usages.save(any())).thenAnswer(call -> {
            FuelLoanUsage usage = call.getArgument(0); ledger.usages.add(usage); return usage;
        });
        lenient().when(usages.findByFuelLoan_Id(anyLong())).thenAnswer(call -> ledger.usages.stream()
                .filter(u -> u.getFuelLoan().getId().equals(call.getArgument(0))).toList());
        lenient().when(usages.findCompanyTruckIdsByLoanStatus(anyList(), eq(FuelLoanStatus.COMPLETED)))
                .thenAnswer(call -> {
                    List<Long> ids = call.getArgument(0);
                    return ledger.usages.stream()
                            .filter(u -> ids.contains(u.getCompanyTruck().getId())
                                    && u.getFuelLoan().getStatus() == FuelLoanStatus.COMPLETED)
                            .map(u -> u.getCompanyTruck().getId()).distinct().toList();
                });
        lenient().doAnswer(call -> { ledger.usages.removeAll(call.getArgument(0)); return null; }).when(usages).deleteAll(anyList());
        lenient().when(usages.sumByCompanyTruckIds(anyList())).thenAnswer(call -> {
            List<Long> ids = call.getArgument(0);
            java.util.Map<Long, BigDecimal> totals = new java.util.HashMap<>();
            ledger.usages.stream().filter(u -> ids.contains(u.getCompanyTruck().getId()))
                    .forEach(u -> totals.merge(u.getCompanyTruck().getId(), u.getQuantity(), BigDecimal::add));
            return totals.entrySet().stream().map(e -> new Total(e.getKey(), e.getValue())).toList();
        });
        return ledger;
    }

    private FuelLoan loan(Long id, String quantity) {
        FuelLoan loan = new FuelLoan();
        loan.setId(id); loan.setTruck(truck(1L, "AB-001")); loan.setDate(LocalDate.of(2026, 9, 9));
        loan.setQuantity(new BigDecimal(quantity)); loan.setBalance(new BigDecimal(quantity));
        loan.setCreatedBy("admin"); loan.setSource("MANUAL");
        return loan;
    }

    private CompanyTruck oilRecord(Long id, Double oil) {
        CompanyTruck record = new CompanyTruck();
        record.setId(id); record.setTruck(truck(1L, "AB-001"));
        record.setStatus(Status.PENDING); record.setTotalOilsChange(oil);
        return record;
    }

    private FuelLoanRequest request(Long truckId, String quantity) {
        FuelLoanRequest request = new FuelLoanRequest();
        request.setTruckId(truckId); request.setDate(LocalDate.of(2026, 9, 9));
        request.setQuantity(new BigDecimal(quantity));
        return request;
    }

    private Truck truck(Long id, String plate) {
        Truck truck = new Truck(); truck.setId(id); truck.setLicensePlate(plate); return truck;
    }

    private ByteArrayInputStream input(Workbook workbook) throws Exception {
        var sheet = workbook.getSheetAt(0);
        sheet.getRow(0).createCell(2).setCellValue("Quantity");
        for (int i = 1; i <= sheet.getLastRowNum(); i++) {
            if (sheet.getRow(i) != null && sheet.getRow(i).getCell(2) == null) sheet.getRow(i).createCell(2).setCellValue(25.5);
        }
        var bytes = new ByteArrayOutputStream(); workbook.write(bytes); return new ByteArrayInputStream(bytes.toByteArray());
    }
}
