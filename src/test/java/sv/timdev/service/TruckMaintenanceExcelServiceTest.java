package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.io.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.apache.poi.ss.usermodel.*;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import sv.timdev.entity.TruckMaintenance;
import sv.timdev.enums.*;
import sv.timdev.repository.TruckMaintenanceRepository;

class TruckMaintenanceExcelServiceTest {
    private final TruckMaintenanceExcelService excel = new TruckMaintenanceExcelService();

    @Test void templateHasTypeDropdownAndBlankBalanceFormula() throws Exception {
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(excel.template(List.of())))) {
            Sheet sheet = wb.getSheetAt(0);
            assertEquals("Maintenance Type", sheet.getRow(0).getCell(12).getStringCellValue());
            assertArrayEquals(new String[]{"GREASING", "ENGINE OIL CHANGE"}, sheet.getDataValidations().get(0).getValidationConstraint().getExplicitListValues());
            assertEquals(CellType.FORMULA, sheet.getRow(1).getCell(11).getCellType());
            assertEquals("", wb.getCreationHelper().createFormulaEvaluator().evaluate(sheet.getRow(1).getCell(11)).getStringValue());
            assertNotNull(sheet.getPaneInformation());
        }
    }

    @Test void exportRoundTripsBothTypesAndImportDefaultsWorkflowToClosed() throws Exception {
        var repository = mock(TruckMaintenanceRepository.class);
        var importer = new TruckMaintenanceService(repository, trucks(), mock(ApplicationEventPublisher.class),mock(sv.timdev.repository.UserRepository.class),mock(sv.timdev.repository.TruckMaintenanceHistoryRepository.class),mock(ApplicationSettingService.class));
        var grease = record(TruckMaintenanceType.GREASING);
        var oil = record(TruckMaintenanceType.ENGINE_OIL_CHANGE); oil.setStatus(TruckMaintenanceStatus.OPENED);
        byte[] bytes = excel.export(List.of(grease, oil));
        assertEquals(2, importer.importWorkbook(new ByteArrayInputStream(bytes)));
        var captor = org.mockito.ArgumentCaptor.forClass(Iterable.class);
        verify(repository).saveAll(captor.capture());
        var iterator = captor.getValue().iterator();
        TruckMaintenance first = (TruckMaintenance) iterator.next(), second = (TruckMaintenance) iterator.next();
        assertEquals(TruckMaintenanceType.GREASING, first.getMaintenanceType());
        assertEquals(TruckMaintenanceType.ENGINE_OIL_CHANGE, second.getMaintenanceType());
        assertEquals(TruckMaintenanceStatus.CLOSED, second.getStatus());
        assertEquals(new BigDecimal("-1832.002"), second.getKmBalance());
    }

    @Test void rejectsInvalidAndMissingTypeWithoutSavingAnyRows() throws Exception {
        for (String type : List.of("UNKNOWN", "")) {
            var repository = mock(TruckMaintenanceRepository.class);
            var importer = new TruckMaintenanceService(repository, trucks(), mock(ApplicationEventPublisher.class),mock(sv.timdev.repository.UserRepository.class),mock(sv.timdev.repository.TruckMaintenanceHistoryRepository.class),mock(ApplicationSettingService.class));
            try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(excel.export(List.of(record(TruckMaintenanceType.GREASING))))); var out = new ByteArrayOutputStream()) {
                wb.getSheetAt(0).getRow(1).getCell(12).setCellValue(type); wb.write(out);
                var error = assertThrows(IllegalArgumentException.class, () -> importer.importWorkbook(new ByteArrayInputStream(out.toByteArray())));
                assertTrue(error.getMessage().contains("Row 2"));
                verify(repository, never()).saveAll(any());
            }
        }
    }

    private sv.timdev.repository.TruckRepository trucks() {
        var repository=mock(sv.timdev.repository.TruckRepository.class);var t=new sv.timdev.entity.Truck();t.setId(10L);t.setLicensePlate("3F-2029");when(repository.findById(10L)).thenReturn(java.util.Optional.of(t));when(repository.findByLicensePlate("3F-2029")).thenReturn(java.util.Optional.of(t));return repository;
    }
    @Test void templateContainsTruckCatalogAndIdValidation() throws Exception {
        var t=new sv.timdev.entity.Truck();t.setId(10L);t.setLicensePlate("3F-2029");
        try(var wb=WorkbookFactory.create(new ByteArrayInputStream(excel.template(List.of(t))))) {
            assertEquals("Truck ID",wb.getSheetAt(0).getRow(0).getCell(2).getStringCellValue());
            assertEquals(10,wb.getSheet("Trucks").getRow(1).getCell(0).getNumericCellValue());
            assertEquals("3F-2029",wb.getSheet("Trucks").getRow(1).getCell(1).getStringCellValue());
            assertEquals("TruckIds",wb.getSheetAt(0).getDataValidations().get(0).getValidationConstraint().getFormula1());
        }
    }
    @Test void unknownExportedLicensePlateRejectsImportWithoutSaving() throws Exception {
        var repository=mock(TruckMaintenanceRepository.class);var importer=new TruckMaintenanceService(repository,mock(sv.timdev.repository.TruckRepository.class),mock(ApplicationEventPublisher.class),mock(sv.timdev.repository.UserRepository.class),mock(sv.timdev.repository.TruckMaintenanceHistoryRepository.class),mock(ApplicationSettingService.class));
        var error=assertThrows(IllegalArgumentException.class,()->importer.importWorkbook(new ByteArrayInputStream(excel.export(List.of(record(TruckMaintenanceType.GREASING))))));
        assertTrue(error.getMessage().contains("No existing truck matches license plate"));verify(repository,never()).saveAll(any());
    }
    @Test void exportUsesLicensePlateAsTextInsteadOfTruckId() throws Exception {
        var record = record(TruckMaintenanceType.GREASING);
        record.getTruck().setLicensePlate("00123");
        try (var wb = WorkbookFactory.create(new ByteArrayInputStream(excel.export(List.of(record))))) {
            assertEquals("License Plate", wb.getSheetAt(0).getRow(0).getCell(2).getStringCellValue());
            var cell = wb.getSheetAt(0).getRow(1).getCell(2);
            assertEquals(CellType.STRING, cell.getCellType());
            assertEquals("00123", cell.getStringCellValue());
        }
    }
    private TruckMaintenance record(TruckMaintenanceType type) {
        var r = new TruckMaintenance(); r.setMaintenanceType(type); var truck=new sv.timdev.entity.Truck();truck.setId(10L);truck.setLicensePlate("3F-2029");r.setTruck(truck);
        r.setRequestDate(LocalDate.of(2026,10,7)); r.setLastChangeDate(LocalDate.of(2026,9,6));
        r.setIntervalKm(new BigDecimal("4000")); r.setCurrentKm(new BigDecimal("82688.452"));
        r.setLastChangeKm(new BigDecimal("76856.452")); r.setNextRange(new BigDecimal("80856.45"));
        return r;
    }
}
