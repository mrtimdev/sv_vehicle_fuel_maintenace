package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.io.ByteArrayOutputStream;
import java.time.LocalDate;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Profile;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import sv.timdev.dto.Status;
import sv.timdev.entity.*;
import sv.timdev.listener.AuditListener;
import sv.timdev.repository.*;

@DataJpaTest(showSql = false, properties = {
        "spring.datasource.url=jdbc:h2:mem:company-import-validation;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE",
        "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.docker.compose.enabled=false",
        "logging.level.root=WARN", "logging.level.org.springframework=WARN", "debug=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes = CompanyTruckImportPersistenceTest.Config.class)
@ActiveProfiles("company-import-validation-test")
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CompanyTruckImportPersistenceTest {
    @Configuration @Profile("company-import-validation-test")
    @EntityScan(basePackageClasses = CompanyTruck.class)
    @EnableJpaRepositories(basePackageClasses = CompanyTruckRepository.class)
    @Import({CompanyTruckService.class,sv.timdev.listener.TruckActivityListener.class})
    static class Config { }

    @Autowired CompanyTruckService service;
    @Autowired org.springframework.jdbc.core.JdbcTemplate sql;
    private int imports() {
        return sql.queryForObject("select count(*) from truck_activity where source_type='BIG' and event_action='IMPORT' and truck_id=?",
                Integer.class,truck.getId());
    }
    @Autowired CompanyTruckRepository reports;
    @Autowired TruckRepository trucks;
    @Autowired UserRepository users;
    @Autowired DestinationSettingRepository settings;
    @Autowired DestinationRepository destinations;
    @MockBean AuditLogService audit;
    @MockBean FuelLoanService loans;
    @MockBean FuelDistanceSync distanceSync;
    @MockBean TemporaryCompanyTruckMatchingService temporaryMatching;
    @MockBean DeliveryOrderAttachmentStorage storage;
    private User user;
    private Truck truck;
    private DestinationSetting setting;

    @BeforeEach void setup() {
        new AuditListener().init(audit);
        reports.deleteAll(); destinations.deleteAll(); settings.deleteAll(); trucks.deleteAll(); users.deleteAll();
        user = new User(); user.setUsername("importer"); users.saveAndFlush(user);
        truck = new Truck(); truck.setLicensePlate("ABC-123"); trucks.saveAndFlush(truck);
        setting = new DestinationSetting(); setting.setCode("D-1"); setting.setName("Depot to Port"); settings.saveAndFlush(setting);
        for (int day : new int[] {10, 11}) {
            Destination destination = new Destination(); destination.setDate(LocalDate.of(2026, 9, day));
            destination.setTruck(truck); destination.setSetting(setting); destination.setCode(setting.getCode());
            destination.setName(setting.getName()); destinations.saveAndFlush(destination);
        }
    }

    @Test void importsBothCodeAndNameAndRejectsReuploadWithoutChangingExistingRecords() throws Exception {
        var file = upload(11, "Depot to Port");
        assertEquals(2, service.importExcel(file, user));
        assertEquals(2, reports.count());
        assertEquals(2, imports());
        assertTrue(destinations.findAll().stream().allMatch(d -> d.getStatus() == Status.COMPLETED));
        var ids = reports.findAll().stream().map(CompanyTruck::getId).toList();
        assertThrows(IllegalArgumentException.class, () -> service.importExcel(file, user));
        assertEquals(ids, reports.findAll().stream().map(CompanyTruck::getId).toList());
    }

    @Test void duplicateRowsRejectWholeFileAndLeaveDestinationsPending() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> service.importExcel(upload(10, "Depot to Port"), user));
        assertUnchanged();
    }

    @Test void invalidLaterRowLeavesEarlierDestinationPending() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> service.importExcel(upload(11, "UNKNOWN"), user));
        assertUnchanged();
    }

    @Test void failureAfterFirstSaveRollsBackAllReportsAndDestinationStatuses() throws Exception {
        doNothing().doThrow(new IllegalStateException("Fuel calculation failed"))
                .when(loans).calculateForTruck(anyLong(), anyString());
        assertThrows(IllegalStateException.class, () -> service.importExcel(upload(11, "Depot to Port"), user));
        verify(temporaryMatching, times(2)).synchronize(any());
        assertEquals(0, imports());
        assertUnchanged();
    }

    @Test void movingAndDeletingReportReleasesOnlyItsPreviousDestination() {
        var dto = request();
        Long id = service.createTruck(dto).getId();
        dto.setDate(LocalDate.of(2026, 9, 11)); dto.setDeductionDate(LocalDate.of(2026, 9, 11)); dto.setDestinationId(null);
        service.updateTruck(id, dto);
        assertEquals(Status.PENDING, destinations.findByDateAndTruckIdAndSettingId(
                LocalDate.of(2026, 9, 10), truck.getId(), setting.getId()).get(0).getStatus());
        assertEquals(Status.COMPLETED, destinations.findByDateAndTruckIdAndSettingId(
                LocalDate.of(2026, 9, 11), truck.getId(), setting.getId()).get(0).getStatus());
        service.deleteById(id);
        assertUnchanged();
    }

    @Test void deletingLegacyReportWithoutDestinationLinkStillReleasesDestination() {
        Long id = service.createTruck(request()).getId();
        var legacy = reports.findById(id).orElseThrow(); legacy.setDestination(null);
        reports.saveAndFlush(legacy);
        service.deleteById(id);
        assertUnchanged();
    }

    private sv.timdev.dto.CompanyTruckRequestDTO request() {
        var dto = new sv.timdev.dto.CompanyTruckRequestDTO();
        dto.setTruckId(truck.getId()); dto.setDate(LocalDate.of(2026, 9, 10)); dto.setDeductionDate(LocalDate.of(2026, 9, 10)); dto.setTotalDestination("D-1");
        dto.setCreatedBy(user.getId()); dto.setUpdatedBy(user.getId()); dto.setLitreQuantity(50.0);
        dto.setTotalOilsChange(50.0); dto.setMeasurement(sv.timdev.dto.Measurement.MODERATE);
        return dto;
    }

    private void assertUnchanged() {
        assertEquals(0, reports.count());
        assertTrue(destinations.findAll().stream().allMatch(d -> d.getStatus() == Status.PENDING));
    }

    private MockMultipartFile upload(int secondDay, String secondDestination) throws Exception {
        try (var workbook = new XSSFWorkbook(); var output = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet();
            for (int index = 5; index <= 6; index++) {
                var row = sheet.createRow(index);
                row.createCell(0).setCellValue(LocalDate.of(2026, 9, index == 5 ? 10 : secondDay).toString());
                row.createCell(1).setCellValue(truck.getLicensePlate());
                row.createCell(3).setCellValue(index == 5 ? " d-1 " : secondDestination);
                row.createCell(4).setCellValue(125); row.createCell(5).setCellValue(0.4);
                row.createCell(6).setCellValue("MODERATE"); row.createCell(7).setCellValue(50);
                row.createCell(9).setCellValue(50);
                row.createCell(10).setCellValue(LocalDate.of(2026, 9, index == 5 ? 10 : secondDay).toString());
            }
            workbook.write(output);
            return new MockMultipartFile("file", "trucks.xlsx", "application/octet-stream", output.toByteArray());
        }
    }
}
