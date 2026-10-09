package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import sv.timdev.entity.*;
import sv.timdev.enums.*;
import sv.timdev.repository.*;
import sv.timdev.util.TruckMaintenanceDuplicateKey;

class TruckMaintenanceDuplicateTest {
    private final TruckMaintenanceRepository repository=mock(TruckMaintenanceRepository.class);
    private final TruckRepository trucks=mock(TruckRepository.class);
    private final sv.timdev.repository.TruckMaintenanceHistoryRepository histories=mock(sv.timdev.repository.TruckMaintenanceHistoryRepository.class);
    private final ApplicationSettingService settings=mock(ApplicationSettingService.class);
    @org.junit.jupiter.api.BeforeEach void enableExactChecks(){when(settings.maintenanceDuplicateFields()).thenReturn(EnumSet.allOf(TruckMaintenanceDuplicateField.class));}
    private final TruckMaintenanceService service=new TruckMaintenanceService(repository,trucks,mock(ApplicationEventPublisher.class),mock(sv.timdev.repository.UserRepository.class),histories,settings);
    private final TruckMaintenanceExcelService excel=new TruckMaintenanceExcelService();
    private TruckMaintenance record() {
        var truck=new Truck();truck.setId(10L);truck.setLicensePlate("DUP-1");
        var r=new TruckMaintenance();r.setTruck(truck);r.setRequestDate(LocalDate.of(2026,10,7));r.setDepartment("រថយន្តផ្នែកការរ៉ាស់ព្រៃស");
        r.setIntervalKm(new BigDecimal("4000"));r.setCurrentKm(new BigDecimal("82688.452"));r.setLastChangeDate(LocalDate.of(2026,9,6));r.setLastChangeKm(new BigDecimal("76856.452"));r.setNextRange(new BigDecimal("80856.45"));
        when(trucks.findById(10L)).thenReturn(Optional.of(truck));return r;
    }
    @Test void normalizesDecimalsAndDepartmentAndExcludesModelYearAndWorkflow() {
        var first=record();var second=record();second.setDepartment(" "+first.getDepartment()+" ");second.setIntervalKm(new BigDecimal("4000.000"));second.setModel("Changed model");second.setYear(2000);second.setStatus(TruckMaintenanceStatus.OPENED);
        second.getTruck().setLicensePlate("RENAMED");
        assertEquals(TruckMaintenanceDuplicateKey.of(first),TruckMaintenanceDuplicateKey.of(second));
        second.setMaintenanceType(TruckMaintenanceType.ENGINE_OIL_CHANGE);assertNotEquals(TruckMaintenanceDuplicateKey.of(first),TruckMaintenanceDuplicateKey.of(second));
        first.setDepartment(null);second.setDepartment("");second.setMaintenanceType(first.getMaintenanceType());assertEquals(TruckMaintenanceDuplicateKey.of(first),TruckMaintenanceDuplicateKey.of(second));
    }
    @Test void repeatedFileRowRejectsWholeImportWithoutSavingEarlierRows() throws Exception {
        var first=record();var second=record();second.setModel("Other model");second.setYear(1999);
        var error=assertThrows(IllegalArgumentException.class,()->service.importWorkbookWithResult(new ByteArrayInputStream(excel.export(List.of(first,second)))));
        assertTrue(error.getMessage().contains("Row 3"));assertTrue(error.getMessage().contains("Duplicate of row 2"));
        verify(repository,never()).saveAll(any());verify(repository,never()).save(any());
    }
    @Test void existingActiveTypeRejectsWholeImportWithoutSaving() throws Exception {
        var source=record();var existing=record();existing.setId(1L);var history=new TruckMaintenanceHistory();history.setTruckMaintenance(existing);
        when(histories.findByTruckIdAndMaintenanceTypeAndActiveTrue(10L,source.getMaintenanceType())).thenReturn(Optional.of(history));
        var error=assertThrows(IllegalArgumentException.class,()->service.importWorkbookWithResult(new ByteArrayInputStream(excel.export(List.of(source)))));
        assertTrue(error.getMessage().contains("Row 2"));assertTrue(error.getMessage().contains("active"));verify(repository,never()).saveAll(any());
    }
    @Test void manualDuplicateIsRejectedAndEditingSameRecordIsAllowed() {
        var input=record();service.validate(input);input.refreshDuplicateKey();var existing=record();existing.setId(1L);
        var active=new TruckMaintenanceHistory();active.setTruckMaintenance(existing);when(histories.findByTruckIdAndMaintenanceTypeAndActiveTrue(10L,input.getMaintenanceType())).thenReturn(Optional.of(active));
        assertThrows(IllegalArgumentException.class,()->service.save(null,input,"admin"));verify(repository,never()).save(any());
        when(repository.lockById(1L)).thenReturn(Optional.of(existing));when(repository.save(any())).thenAnswer(i->i.getArgument(0));
        var history=new sv.timdev.entity.TruckMaintenanceHistory();history.setTruckMaintenance(existing);when(histories.findByTruckMaintenanceId(1L)).thenReturn(Optional.of(history));assertSame(existing,service.save(1L,input,"admin"));
    }
    @Test void changedRequestDateOrKmCreatesDistinctRecord() throws Exception {
        var first=record();var date=record();date.setRequestDate(first.getRequestDate().plusDays(1));var km=record();km.setCurrentKm(first.getCurrentKm().add(BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class,()->service.importWorkbookWithResult(new ByteArrayInputStream(excel.export(List.of(first,date,km)))));verify(repository,never()).saveAll(any());
    }
    @Test void historicalExactDuplicateRejectedForImportAndManualWhenEnabled() throws Exception {
        var input=record();service.validate(input);input.refreshDuplicateKey();
        when(repository.exists(org.mockito.ArgumentMatchers.<org.springframework.data.jpa.domain.Specification<TruckMaintenance>>any())).thenReturn(true);
        assertThrows(IllegalArgumentException.class,()->service.save(null,input,"admin"));
        var failure=assertThrows(IllegalArgumentException.class,()->service.importWorkbookWithResult(new ByteArrayInputStream(excel.export(List.of(input)))));
        assertTrue(failure.getMessage().contains("selected duplicate-check fields"));verify(repository,never()).saveAll(any());verify(repository,never()).save(any());
    }
    @Test void disabledCheckAllowsHistoricalDuplicateImportButStillEnforcesActiveType() throws Exception {
        var input=record();when(settings.maintenanceDuplicateFields()).thenReturn(Set.of());
        assertEquals(1,service.importWorkbookWithResult(new ByteArrayInputStream(excel.export(List.of(input)))).inserted());
        verify(repository,never()).exists(org.mockito.ArgumentMatchers.<org.springframework.data.jpa.domain.Specification<TruckMaintenance>>any());
        var existing=record();existing.setId(1L);var active=new TruckMaintenanceHistory();active.setTruckMaintenance(existing);
        when(histories.findByTruckIdAndMaintenanceTypeAndActiveTrue(10L,input.getMaintenanceType())).thenReturn(Optional.of(active));
        assertThrows(IllegalArgumentException.class,()->service.save(null,input,"admin"));
    }
    @Test void editExcludesItselfButRejectsMatchingOtherRecord() {
        var input=record();var existing=record();existing.setId(1L);
        when(repository.lockById(1L)).thenReturn(Optional.of(existing));
        when(repository.exists(org.mockito.ArgumentMatchers.<org.springframework.data.jpa.domain.Specification<TruckMaintenance>>any())).thenReturn(true);
        assertThrows(IllegalArgumentException.class,()->service.save(1L,input,"admin"));verify(repository,never()).save(any());
    }

    @Test void disabledCheckAllowsManualEditWithoutComparingHistoricalRows() {
        var input=record();var existing=record();existing.setId(1L);
        when(settings.maintenanceDuplicateFields()).thenReturn(Set.of());
        when(repository.lockById(1L)).thenReturn(Optional.of(existing));
        var history=new TruckMaintenanceHistory();history.setTruckMaintenance(existing);history.setActive(false);
        when(histories.findByTruckMaintenanceId(1L)).thenReturn(Optional.of(history));
        when(repository.save(any())).thenAnswer(i->i.getArgument(0));
        assertSame(existing,service.save(1L,input,"admin"));
        verify(repository,never()).exists(org.mockito.ArgumentMatchers.<org.springframework.data.jpa.domain.Specification<TruckMaintenance>>any());
    }

    @Test void selectedFieldsRejectMatchingFileRowsEvenWhenOtherFieldsDiffer() throws Exception {
        when(settings.maintenanceDuplicateFields()).thenReturn(EnumSet.of(TruckMaintenanceDuplicateField.REQUEST_DATE));
        var first=record();var second=record();second.setMaintenanceType(TruckMaintenanceType.ENGINE_OIL_CHANGE);second.setCurrentKm(BigDecimal.ONE);
        var failure=assertThrows(IllegalArgumentException.class,()->service.importWorkbookWithResult(new ByteArrayInputStream(excel.export(List.of(first,second)))));
        assertTrue(failure.getMessage().contains("Duplicate of row 2"));verify(repository,never()).saveAll(any());
        when(settings.maintenanceDuplicateFields()).thenReturn(EnumSet.of(TruckMaintenanceDuplicateField.REQUEST_DATE,TruckMaintenanceDuplicateField.MAINTENANCE_TYPE));
        assertEquals(2,service.importWorkbookWithResult(new ByteArrayInputStream(excel.export(List.of(first,second)))).inserted());
    }

}
