package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import java.time.LocalDate;
import java.util.*;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.*;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.ContextConfiguration;
import sv.timdev.dto.*;
import sv.timdev.entity.*;
import sv.timdev.enums.*;
import sv.timdev.listener.AuditListener;
import sv.timdev.repository.*;

@DataJpaTest(showSql = false, properties = {
        "spring.datasource.url=jdbc:h2:mem:duplicate-review;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE",
        "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect", "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.docker.compose.enabled=false", "logging.level.root=WARN", "debug=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes = DuplicateDataPersistenceTest.Config.class)
public class DuplicateDataPersistenceTest {
    @Configuration @EntityScan(basePackageClasses = CompanyTruck.class)
    @EnableJpaRepositories(basePackageClasses = CompanyTruckRepository.class)
    @Import({DuplicateDataRepository.class, DuplicateDataService.class})
    static class Config {}
    @Autowired DuplicateDataService service;
    @Autowired CompanyTruckRepository records;
    @Autowired TruckRepository trucks;
    @Autowired UserRepository users;
    @Autowired EntityManager em;
    @MockBean AuditLogService audit;
    @MockBean FuelLoanService loans;
    private Truck truck;
    private User user;
    private final LocalDate day = LocalDate.of(2026, 10, 7);
    private final String prefix = "ការ៉ាស់ថ្មី - KHB - KRG7";
    private CompanyTruck a, b, c, d;

    // H2's test-only equivalent of the production MySQL/MariaDB function.
    public static String substringIndex(String text, String delimiter, int count) {
        if (text == null) return null;
        var parts = text.split(java.util.regex.Pattern.quote(delimiter), -1);
        return String.join(delimiter, Arrays.copyOfRange(parts, 0, Math.min(count, parts.length)));
    }
    @BeforeEach void setup() {
        em.createNativeQuery("CREATE ALIAS IF NOT EXISTS SUBSTRING_INDEX FOR 'sv.timdev.service.DuplicateDataPersistenceTest.substringIndex'").executeUpdate();
        new AuditListener().init(audit);
        truck = truck("3H-0146"); user = new User(); user.setUsername("duplicate-admin"); user.setRole(RoleType.ADMIN); users.saveAndFlush(user);
        a = record(truck, day, prefix + " - ការ៉ាស់ថ្មី"); b = record(truck, day, prefix + " - ការ៉ាស់ថ្មី");
        c = record(truck, day, prefix); d = record(truck, day.plusDays(1), prefix + " - Road 3");
        record(truck, day, "ការ៉ាស់ថ្មី - KHB - KCG4"); record(truck("3D-0122"), day, prefix);
    }
    private Truck truck(String plate) { var value = new Truck(); value.setLicensePlate(plate); return trucks.saveAndFlush(value); }
    private CompanyTruck record(Truck truck, LocalDate date, String route) {
        var value = new CompanyTruck(); value.setTruck(truck); value.setDate(date); value.setTotalDestination(route);
        value.setMeasurement(sv.timdev.dto.Measurement.MILD); value.setTotalOilsChange(100D); return records.saveAndFlush(value);
    }
    private DuplicateDataRepository.Filter filter(int mode) { return new DuplicateDataRepository.Filter(mode, null, null, "", "PENDING", "ALL", "PENDING", ""); }
    @Test void smallReviewKeepsBigRowsSeparateAndProtectsLastSmallTrip() {
        var fleet = DuplicateDataRepository.Fleet.SMALL;
        var filter = new DuplicateDataRepository.Filter(4, day, day, "", "PENDING", "ALL", "PENDING", "3H-0146", fleet);
        assertEquals(0, service.list(filter, 0, 10).totalRecords());
        var first = new CompanySmallTruck();
        var second = new CompanySmallTruck();
        for (var trip : List.of(first, second)) {
            trip.setTruck(truck);
            trip.setDate(day);
            trip.setTotalDestination(trip == first ? "A" : "B");
            trip.setTotalKm(2D);
            em.persist(trip);
        }
        em.flush();
        assertEquals(2, service.list(filter, 0, 10).totalRecords());
        assertEquals("CHECKED", service.review(first.getId(), 4, false, user, fleet).checkStatus());
        assertEquals("CLEARED", service.review(first.getId(), 4, true, user, fleet).clearStatus());
        em.flush();
        assertEquals(ClearSource.DUPLICATE_CHECKED, first.getClearSource());
        assertEquals(user, first.getClearedBy());
        assertEquals(ClearStatus.PENDING, a.getClearStatus());
        assertEquals(0, service.list(filter, 0, 10).totalRecords());
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> service.review(second.getId(), 4, true, user, fleet));
    }

    @Test void reportLicensePlateFilterCombinesWithRouteAndStatus() {
        var pageable = org.springframework.data.domain.PageRequest.of(0, 20);
        assertEquals(5, records.findReportWithLicensePlate(null, null, prefix, null, pageable, null).getTotalElements());
        assertEquals(4, records.findReportWithLicensePlate(null, null, prefix, "3h-0146", pageable, Status.PENDING).getTotalElements());
        assertEquals(1, records.findReportWithLicensePlate(null, null, prefix, "3D-0122", pageable, null).getTotalElements());
        assertEquals(0, records.findReportWithLicensePlate(null, null, "KCG4", "3D-0122", pageable, null).getTotalElements());
        assertEquals(0, records.findReportWithLicensePlate(null, null, prefix, "3H-0146", pageable, Status.DEDUCTED).getTotalElements());
        assertEquals(6, records.findReportWithLicensePlate(null, null, "", "", pageable, null).getTotalElements());
    }
    @Test void duplicateLicensePlateFilterCombinesWithSearchDateAndPagination() {
        var other = truck("3A-0001"); record(other, day, prefix); record(other, day, prefix);
        var matching = new DuplicateDataRepository.Filter(2, day, day, prefix, "PENDING", "ALL", "PENDING", "3h-0146");
        var result = service.list(matching, 0, 1);
        assertEquals(1, result.totalGroups()); assertEquals(3, result.totalRecords());
        assertEquals(truck.getId(), result.groups().get(0).truckId());
        var unmatched = new DuplicateDataRepository.Filter(2, day, day, "KCG4", "PENDING", "ALL", "PENDING", "3A-0001");
        assertEquals(0, service.list(unmatched, 0, 10).totalGroups());
    }
    @Test void excelExportsWholeGroupsForCurrentPageAndAllFilteredResults() throws Exception {
        var another = truck("3A-0001"); record(another, day, "Other route"); record(another, day, "Other route");
        var output = new java.io.ByteArrayOutputStream();
        service.exportExcel(filter(1), 1, 1, "page", output);
        try (var workbook = new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(output.toByteArray()))) {
            var sheet = workbook.getSheetAt(0);
            assertEquals(6, sheet.getLastRowNum()); // 5 title/header rows + two member rows
            assertEquals(2D, sheet.getRow(5).getCell(0).getNumericCellValue());
            assertEquals("3H-0146", sheet.getRow(5).getCell(2).getStringCellValue());
            assertTrue(sheet.getMergedRegions().contains(new org.apache.poi.ss.util.CellRangeAddress(5, 6, 1, 1)));
            assertNotNull(sheet.getPaneInformation());
            for (int row : new int[]{4, 5, 6}) {
                for (int col = 0; col < 17; col++) {
                    var style = sheet.getRow(row).getCell(col).getCellStyle();
                    assertEquals(org.apache.poi.ss.usermodel.BorderStyle.THIN, style.getBorderTop());
                    assertEquals(org.apache.poi.ss.usermodel.BorderStyle.THIN, style.getBorderBottom());
                    assertEquals(org.apache.poi.ss.usermodel.BorderStyle.THIN, style.getBorderLeft());
                    assertEquals(org.apache.poi.ss.usermodel.BorderStyle.THIN, style.getBorderRight());
                }
            }
            assertEquals(org.apache.poi.ss.usermodel.CellType.NUMERIC, sheet.getRow(5).getCell(1).getCellType());
            assertEquals(100D, sheet.getRow(5).getCell(8).getNumericCellValue());
        }
        output.reset(); service.exportExcel(filter(1), 1, 1, "all", output);
        try (var workbook = new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(output.toByteArray()))) {
            assertEquals(8, workbook.getSheetAt(0).getLastRowNum()); // both groups, regardless of page
        }
        service.review(a.getId(), 3, false, user);
        output.reset(); service.exportExcel(filter(3), 0, 10, "all", output);
        try (var workbook = new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(output.toByteArray()))) {
            var sheet = workbook.getSheetAt(0);
            assertTrue(sheet.getMergedRegions().stream().noneMatch(region -> region.getFirstRow() >= 5 && region.getFirstColumn() == 1));
            boolean auditFound = false;
            for (int row = 5; row <= sheet.getLastRowNum(); row++) {
                var cell = sheet.getRow(row).getCell(12);
                if (cell.getCellType() == org.apache.poi.ss.usermodel.CellType.NUMERIC) {
                    assertTrue(cell.getCellStyle().getDataFormatString().contains("AM/PM")); auditFound = true;
                }
            }
            assertTrue(auditFound);
        }
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> service.exportExcel(filter(1), 0, 10, "invalid", new java.io.ByteArrayOutputStream()));
    }

    @Test void threeModesGroupTheCorrectColumnsAndNeverMixTrucks() {
        var exact = service.list(filter(1), 0, 10); assertEquals(1, exact.totalGroups()); assertEquals(2, exact.totalRecords());
        var datedPrefix = service.list(filter(2), 0, 10); assertEquals(1, datedPrefix.totalGroups()); assertEquals(3, datedPrefix.totalRecords());
        assertEquals(day, datedPrefix.groups().get(0).date()); assertEquals(prefix, datedPrefix.groups().get(0).route());
        var anyDate = service.list(filter(3), 0, 10); assertEquals(1, anyDate.totalGroups()); assertEquals(4, anyDate.totalRecords());
        assertNull(anyDate.groups().get(0).date()); assertEquals(truck.getId(), anyDate.groups().get(0).truckId());
    }
    @Test void sameDateModeGroupsByTruckAndDateWhateverTheRoute() {
        var blank = record(truck, day, "");
        var sameDay = service.list(filter(4), 0, 10); assertEquals(1, sameDay.totalGroups()); assertEquals(5, sameDay.totalRecords());
        var group = sameDay.groups().get(0);
        assertEquals(day, group.date()); assertEquals("3H-0146", group.licensePlate()); assertNull(group.route());
        assertTrue(group.records().stream().anyMatch(row -> row.id().equals(blank.getId())));
        assertEquals(0, service.list(new DuplicateDataRepository.Filter(4, null, null, "", "PENDING", "ALL", "PENDING", "3D-0122"), 0, 10).totalGroups());
        for (var row : group.records().subList(1, group.records().size())) service.review(row.id(), 4, true, user);
        assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> service.review(group.records().get(0).id(), 4, true, user));
        assertEquals(0, service.list(filter(4), 0, 10).totalGroups());
    }
    @Test void paginationKeepsGroupsWholeAndPreservesFilterScope() {
        var another = truck("3A-0001"); record(another, day, "Other route"); record(another, day, "Other route");
        var first = service.list(filter(1), 0, 1); var second = service.list(filter(1), 1, 1);
        assertEquals(2, first.totalPages()); assertEquals(2, first.groups().get(0).records().size());
        assertNotEquals(first.groups().get(0).truckId(), second.groups().get(0).truckId());
        var search = new DuplicateDataRepository.Filter(2, day, day, "ការ៉ាស់ថ្មី - KHB - KRG7", "PENDING", "ALL", "PENDING", "");
        assertEquals(3, service.list(search, 0, 10).totalRecords());
        var oneDate = new DuplicateDataRepository.Filter(3, day.plusDays(1), null, "", "PENDING", "ALL", "PENDING", "");
        assertEquals(0, service.list(oneDate, 0, 10).totalGroups());
    }
    @Test void checkingAndClearingAreAuditedWithoutChangingFuelAndCannotClearLastMember() {
        var checked = service.review(a.getId(), 2, false, user); assertEquals("CHECKED", checked.checkStatus()); assertEquals("PENDING", checked.clearStatus());
        service.review(a.getId(), 2, true, user); service.review(b.getId(), 2, true, user);
        em.flush(); em.clear();
        var cleared = records.findById(a.getId()).orElseThrow();
        assertEquals(ClearSource.DUPLICATE_CHECKED, cleared.getClearSource()); assertEquals(CheckStatus.CHECKED, cleared.getCheckStatus());
        assertEquals(user.getId(), cleared.getCheckedBy().getId()); assertEquals(user.getId(), cleared.getClearedBy().getId());
        assertNotNull(cleared.getCheckedAt()); assertNotNull(cleared.getClearedAt());
        assertEquals(Status.PENDING, cleared.getStatus()); assertEquals(100D, cleared.getTotalOilsChange());
        assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> service.review(c.getId(), 2, true, user));
    }
    @Test void clearedHistoryIsAvailableAndValidationRejectsBadRequests() {
        service.review(a.getId(), 1, true, user);
        assertEquals(0, service.list(filter(1), 0, 10).totalGroups());
        var history = new DuplicateDataRepository.Filter(1, null, null, "", "ALL", "ALL", "ALL", "");
        assertEquals(2, service.list(history, 0, 10).totalRecords());
        var old = records.findById(a.getId()).orElseThrow(); var at = old.getClearedAt();
        service.review(a.getId(), 1, true, user); assertEquals(at, old.getClearedAt());
        assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> service.list(filter(5), 0, 10));
        assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> service.list(filter(1), -1, 10));
    }
}
