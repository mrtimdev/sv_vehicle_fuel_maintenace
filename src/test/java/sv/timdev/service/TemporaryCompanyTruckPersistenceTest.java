package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doThrow;

import java.time.LocalDate;
import java.util.List;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.web.server.ResponseStatusException;

import sv.timdev.dto.Measurement;
import sv.timdev.dto.CompanyTruckRequestDTO;
import sv.timdev.dto.Status;
import sv.timdev.dto.TemporaryCompanyTruckRequestDTO;
import sv.timdev.entity.Average;
import sv.timdev.entity.Destination;
import sv.timdev.entity.DestinationSetting;
import sv.timdev.entity.TemporaryCompanyTruck;
import sv.timdev.entity.Truck;
import sv.timdev.entity.User;
import sv.timdev.listener.AuditListener;
import sv.timdev.repository.*;

@DataJpaTest(showSql = false, properties = {
        "spring.datasource.url=jdbc:h2:mem:temporary-trucks;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE",
        "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.docker.compose.enabled=false",
        "logging.level.root=WARN", "logging.level.org.springframework=WARN", "debug=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes = TemporaryCompanyTruckPersistenceTest.PersistenceConfig.class)
@ActiveProfiles("temporary-trucks-test")
class TemporaryCompanyTruckPersistenceTest {
    @Configuration
    @Profile("temporary-trucks-test")
    @EntityScan(basePackageClasses = TemporaryCompanyTruck.class)
    @EnableJpaRepositories(basePackageClasses = TemporaryCompanyTruckRepository.class)
    @Import({TemporaryCompanyTruckService.class, CompanyTruckService.class, TemporaryCompanyTruckMatchingService.class})
    static class PersistenceConfig {
    }

    @Autowired TemporaryCompanyTruckService service;
    @Autowired CompanyTruckService originalService;
    @Autowired TemporaryCompanyTruckRepository repository;
    @Autowired TruckRepository trucks;
    @Autowired UserRepository users;
    @Autowired DestinationSettingRepository settings;
    @Autowired MeasurementRepository measurements;
    @Autowired AverageRepository averages;
    @Autowired DestinationRepository destinations;
    @Autowired CompanyTruckRepository companyTrucks;
    @Autowired EntityManager entityManager;
    @Autowired org.springframework.transaction.PlatformTransactionManager transactionManager;
    @MockBean AuditLogService audit;
    @MockBean FuelLoanService fuelLoans;
    @MockBean DeliveryOrderAttachmentStorage deliveryOrderStorage;

    private Truck truck;
    private User user;
    private DestinationSetting setting;
    private Long measurementId;

    @BeforeEach
    void setUp() {
        new AuditListener().init(audit);
        truck = new Truck(); truck.setLicensePlate("00123"); trucks.saveAndFlush(truck);
        user = new User(); user.setUsername("temporary-author"); users.saveAndFlush(user);
        setting = new DestinationSetting(); setting.setCode("D-1"); setting.setName("Depot to Port");
        setting.setDistance(125.5); settings.saveAndFlush(setting);
        var measurement = new sv.timdev.entity.Measurement("MODERATE", "មធ្យម");
        measurements.saveAndFlush(measurement); measurementId = measurement.getId();
        Average average = new Average(0.4, measurement); average.setTruck(truck); averages.saveAndFlush(average);
    }

    @Test
    void createsAndEditsUsingSettingsWithoutAnyDatedDestination() {
        var dto = dto();
        dto.setTotalDestination(setting.getName());
        dto.setTotalKm(999.0); dto.setAverage(999.0); dto.setTotalOilsChange(999.0);
        dto.setOtherOils("-10");
        TemporaryCompanyTruck created = service.saveForm(dto, user);
        Long id = created.getId();
        entityManager.flush(); entityManager.clear();

        var saved = repository.findById(id).orElseThrow();
        assertEquals(125.5, saved.getTotalKm());
        assertEquals(0.4, saved.getAverage());
        assertEquals(50.2, saved.getLitreQuantity(), 0.0001);
        assertEquals(40.2, saved.getTotalOilsChange(), 0.0001);
        assertEquals(user.getId(), saved.getCreatedBy().getId());
        assertNotNull(saved.getCreatedAt());
        assertEquals(Status.PENDING, saved.getStatus());

        User editor = new User(); editor.setUsername("temporary-editor"); users.saveAndFlush(editor);
        var edit = service.getForm(id);
        assertEquals(measurementId, edit.getMeasurementId());
        assertEquals(setting.getName(), edit.getTotalDestination());
        edit.setDate(LocalDate.of(2026, 9, 12)); edit.setOtherOils("5"); edit.setNote("Edited");
        edit.setStatus(Status.DEDUCTED);
        service.saveForm(edit, editor);
        entityManager.flush(); entityManager.clear();
        saved = repository.findById(id).orElseThrow();
        assertEquals("Edited", saved.getNote());
        assertEquals(Status.DEDUCTED, saved.getStatus());
        assertEquals(Status.DEDUCTED, service.getForm(id).getStatus());
        assertEquals(55.2, saved.getTotalOilsChange(), 0.0001);
        assertEquals(user.getId(), saved.getCreatedBy().getId());
        assertEquals(editor.getId(), saved.getUpdatedBy().getId());
        assertEquals(1, repository.count());
        assertEquals(0, destinations.count());
        assertEquals(0, companyTrucks.count());
    }

    @Test
    void importsRepeatedRecordsBySettingCodeAndPreservesHistoricalFigures() {
        var dto = dto();
        dto.setTotalDestination(" D-1 "); dto.setOtherOils("Additional fuel");
        dto.setStatus(Status.COMPLETED);
        service.saveImport(dto, user);
        service.saveImport(dto, user);
        entityManager.clear();
        assertEquals(2, repository.count());
        var saved = repository.findAll().get(0);
        assertEquals(Status.PENDING, saved.getStatus());
        assertEquals(setting.getName(), saved.getTotalDestination());
        assertEquals(100.0, saved.getTotalKm());
        assertEquals(40.25, saved.getLitreQuantity());
        assertEquals(45.75, saved.getTotalOilsChange());
        assertEquals("Additional fuel", saved.getOtherOils());
        var edit = service.getForm(saved.getId());
        edit.setNote("Edited imported entry");
        service.saveForm(edit, user);
        entityManager.flush(); entityManager.clear();
        assertEquals("Additional fuel", repository.findById(saved.getId()).orElseThrow().getOtherOils());
        assertEquals(0, destinations.count());
        assertEquals(0, companyTrucks.count());
    }

    @Test
    void rejectsUnknownSettings() {
        var dto = dto(); dto.setTotalDestination("missing");
        assertTrue(assertThrows(IllegalArgumentException.class, () -> service.saveImport(dto, user))
                .getMessage().contains("Destination setting not found"));
        assertEquals(0, repository.count());
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(Status.class)
    void deletesOnlyTheSelectedTemporaryRecordInEveryStatus(Status status) {
        Long deletedId = service.saveImport(dto(), user).getId();
        repository.findById(deletedId).orElseThrow().setStatus(status);
        Long retainedId = service.saveImport(dto(), user).getId();
        var original = new sv.timdev.entity.CompanyTruck();
        original.setTruck(truck); original.setDate(LocalDate.of(2026, 9, 10)); original.setDeductionDate(LocalDate.of(2026, 9, 10));
        original.setMeasurement(Measurement.MODERATE);
        Long originalId = companyTrucks.saveAndFlush(original).getId();

        service.delete(deletedId);
        entityManager.flush(); entityManager.clear();

        assertFalse(repository.existsById(deletedId));
        assertTrue(repository.existsById(retainedId));
        assertTrue(companyTrucks.existsById(originalId));
        assertTrue(trucks.existsById(truck.getId()));
        assertTrue(settings.existsById(setting.getId()));
        assertThrows(ResponseStatusException.class, () -> service.delete(deletedId));
    }

    @Test
    void importsMissingOptionalNumbersLikeCompanyTrucksWithoutInventingValues() {
        var dto = dto();
        dto.setAverage(null); dto.setTotalKm(null); dto.setTotalOilsChange(null);
        Long id = service.saveImport(dto, user).getId();
        entityManager.clear();
        var saved = repository.findById(id).orElseThrow();
        assertNull(saved.getAverage());
        assertNull(saved.getTotalKm());
        assertNull(saved.getTotalOilsChange());
        assertEquals(40.25, saved.getLitreQuantity());
        assertEquals(setting.getName(), saved.getTotalDestination());
        assertEquals(0, destinations.count());
        assertEquals(0, companyTrucks.count());
    }

    @Test
    void rejectsMeasurementNotConfiguredForTruck() {
        var dto = dto(); dto.setMeasurementId(Long.MAX_VALUE);
        assertTrue(assertThrows(IllegalArgumentException.class, () -> service.saveForm(dto, user))
                .getMessage().contains("configured for this truck"));
        assertEquals(0, repository.count());
    }

    @Test
    void rejectsInvalidNumbersAndMissingEdits() {
        var dto = dto(); dto.setTotalKm(Double.NaN);
        assertThrows(IllegalArgumentException.class, () -> service.saveImport(dto, user));
        assertThrows(ResponseStatusException.class, () -> service.getForm(Long.MAX_VALUE));
        assertEquals(0, repository.count());
    }

    @Test
    void filtersAndPaginatesOnlyTemporaryEntries() {
        var dto = dto();
        service.saveImport(dto, user);
        dto.setDate(LocalDate.of(2026, 8, 1)); dto.setDeductionDate(LocalDate.of(2026, 8, 1)); service.saveImport(dto, user);
        var page = service.search(LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 30), "port",
                PageRequest.of(0, 1, Sort.by(Sort.Direction.DESC, "id")));
        assertEquals(1, page.getTotalElements());
        assertEquals(LocalDate.of(2026, 9, 10), page.getContent().get(0).getDate());
        assertEquals(2, service.search(null, null, "00123", PageRequest.of(0, 1)).getTotalPages());
        assertTrue(service.search(null, null, "missing", PageRequest.of(0, 20)).isEmpty());
    }

    @Test
    void schemaHasNoneOfTheExcludedColumns() {
        @SuppressWarnings("unchecked")
        List<String> columns = entityManager.createNativeQuery("""
                SELECT LOWER(COLUMN_NAME) FROM INFORMATION_SCHEMA.COLUMNS
                WHERE TABLE_NAME = 'TEMPORARY_COMPANY_TRUCKS'
                """).getResultList();
        assertTrue(columns.containsAll(List.of("truck_id", "total_destination", "created_by", "updated_by")));
        for (String excluded : List.of("destination_id", "duplicate_status", "revise_status", "rejected_by",
                "requested_by", "pending_by", "approved_by", "pending_at", "rejected_at", "request_status",
                "requested_at", "approved_at")) {
            assertFalse(columns.contains(excluded), excluded);
        }
    }

    @Test
    void companyFormSaveMatchesAllFieldsAndLinksBothDirections() {
        destination();
        Long temporaryId = service.saveImport(dto(), user).getId();
        var request = companyDto();
        request.setMeasurement(Measurement.MILD); // The form's measurement ID resolves to MODERATE.
        request.setNote("Notes are not part of the match");
        Long companyId = originalService.createTruck(request).getId();
        entityManager.flush(); entityManager.clear();
        var linked = repository.findById(temporaryId).orElseThrow();
        assertEquals(Status.DEDUCTED, linked.getStatus());
        assertEquals(companyId, linked.getCompanyTruck().getId());
        assertEquals(temporaryId, companyTrucks.findById(companyId).orElseThrow().getTemporaryCompanyTruck().getId());
        assertEquals(Status.DEDUCTED, companyTrucks.findById(companyId).orElseThrow().getStatus());
    }

    @Test
    void companyExcelImportKeepsDestinationHandlingAndDeductsOneMatchingTemporary() {
        Long firstId = service.saveImport(dto(), user).getId();
        Long secondId = service.saveImport(dto(), user).getId();
        Destination destination = destination();
        originalService.saveTruckFromExcel(companyDto(), user);
        entityManager.flush(); entityManager.clear();
        assertEquals(Status.COMPLETED, destinations.findById(destination.getId()).orElseThrow().getStatus());
        var first = repository.findById(firstId).orElseThrow();
        assertEquals(Status.DEDUCTED, first.getStatus());
        assertNotNull(first.getCompanyTruck());
        assertEquals(Status.DEDUCTED, first.getCompanyTruck().getStatus());
        assertEquals(Status.PENDING, repository.findById(secondId).orElseThrow().getStatus());

        var error = assertThrows(RuntimeException.class, () -> originalService.saveTruckFromExcel(companyDto(), user));
        assertTrue(error.getMessage().contains("Duplicate company truck report") || error.getMessage().contains("already COMPLETED"));
        assertEquals(Status.PENDING, repository.findById(secondId).orElseThrow().getStatus());
        assertNull(repository.findById(secondId).orElseThrow().getCompanyTruck());
        assertEquals(1, companyTrucks.count());
    }

    @Test
    void duplicateCompanyFormSaveLeavesSecondTemporaryRecordUntouched() {
        destination();
        Long firstId = service.saveImport(dto(), user).getId();
        Long secondId = service.saveImport(dto(), user).getId();
        Long firstCompanyId = originalService.createTruck(companyDto()).getId();
        assertThrows(IllegalArgumentException.class, () -> originalService.createTruck(companyDto()));
        entityManager.flush(); entityManager.clear();
        assertEquals(firstCompanyId, repository.findById(firstId).orElseThrow().getCompanyTruck().getId());
        assertEquals(Status.PENDING, repository.findById(secondId).orElseThrow().getStatus());
        assertNull(repository.findById(secondId).orElseThrow().getCompanyTruck());
        assertEquals(1, companyTrucks.count());
    }

    @Test
    void importWithoutRequiredDestinationDoesNotDeductOrLinkTemporary() {
        Long id = service.saveImport(dto(), user).getId();
        assertThrows(RuntimeException.class, () -> originalService.saveTruckFromExcel(companyDto(), user));
        assertEquals(Status.PENDING, repository.findById(id).orElseThrow().getStatus());
        assertNull(repository.findById(id).orElseThrow().getCompanyTruck());
        assertEquals(0, companyTrucks.count());
    }

    @ParameterizedTest
    @ValueSource(strings = {"date", "licensePlate", "destination", "km", "average", "measurement", "litres", "otherOils", "totalFuel"})
    void differingMatchFieldDoesNotDeductTemporary(String field) {
        Long temporaryId = service.saveImport(dto(), user).getId();
        var request = companyDto();
        switch (field) {
            case "date" -> request.setDate(request.getDate().plusDays(1));
            case "licensePlate" -> {
                Truck other = new Truck(); other.setLicensePlate("OTHER-123"); trucks.saveAndFlush(other);
                request.setTruckId(other.getId());
            }
            case "destination" -> {
                setting = new DestinationSetting(); setting.setCode("OTHER"); setting.setName("Different route");
                settings.saveAndFlush(setting);
                request.setTotalDestination(setting.getName());
            }
            case "km" -> request.setTotalKm(101.0);
            case "average" -> request.setAverage(0.41);
            case "measurement" -> { request.setMeasurementId(null); request.setMeasurement(Measurement.MILD); }
            case "litres" -> request.setLitreQuantity(41.26);
            case "otherOils" -> request.setOtherOils("5");
            case "totalFuel" -> request.setTotalOilsChange(46.76);
        }
        Destination assigned = destination();
        assigned.setDate(request.getDate());
        assigned.setTruck(trucks.findById(request.getTruckId()).orElseThrow());
        destinations.saveAndFlush(assigned);
        Long companyId = originalService.createTruck(request).getId();
        entityManager.flush(); entityManager.clear();
        var temporary = repository.findById(temporaryId).orElseThrow();
        assertEquals(Status.PENDING, temporary.getStatus());
        assertNull(temporary.getCompanyTruck());
        assertNull(companyTrucks.findById(companyId).orElseThrow().getTemporaryCompanyTruck());
        assertEquals(Status.PENDING, companyTrucks.findById(companyId).orElseThrow().getStatus());
    }

    @Test
    void unchangedEditsKeepTheLinkAndChangedEditsReleaseAndRematch() {
        destination();
        Long firstId = service.saveImport(dto(), user).getId();
        var next = dto(); next.setOtherOils("5"); next.setTotalOilsChange(50.75);
        Long secondId = service.saveImport(next, user).getId();
        Long companyId = originalService.createTruck(companyDto()).getId();
        originalService.updateTruck(companyId, companyDto());
        entityManager.flush(); entityManager.clear();
        assertEquals(firstId, companyTrucks.findById(companyId).orElseThrow().getTemporaryCompanyTruck().getId());
        assertEquals(Status.DEDUCTED, companyTrucks.findById(companyId).orElseThrow().getStatus());

        var edit = companyDto(); edit.setOtherOils("5"); edit.setTotalOilsChange(50.75);
        originalService.updateTruck(companyId, edit);
        entityManager.flush(); entityManager.clear();
        assertEquals(Status.PENDING, repository.findById(firstId).orElseThrow().getStatus());
        assertNull(repository.findById(firstId).orElseThrow().getCompanyTruck());
        assertEquals(secondId, companyTrucks.findById(companyId).orElseThrow().getTemporaryCompanyTruck().getId());
        assertEquals(Status.DEDUCTED, companyTrucks.findById(companyId).orElseThrow().getStatus());
        assertEquals(Status.DEDUCTED, repository.findById(secondId).orElseThrow().getStatus());
    }

    @Test
    void nullableFieldsMatchWithoutReplacingMissingValuesWithZero() {
        destination();
        var temporary = dto(); temporary.setTotalKm(null); temporary.setAverage(null); temporary.setTotalOilsChange(null);
        Long temporaryId = service.saveImport(temporary, user).getId();
        var request = companyDto(); request.setTotalKm(null); request.setAverage(null);
        request.setTotalOilsChange(null); request.setOtherOils(null);
        Long companyId = originalService.createTruck(request).getId();
        entityManager.flush(); entityManager.clear();
        assertEquals(temporaryId, companyTrucks.findById(companyId).orElseThrow().getTemporaryCompanyTruck().getId());
        request.setAverage(0.0);
        originalService.updateTruck(companyId, request);
        entityManager.flush(); entityManager.clear();
        assertEquals(Status.PENDING, repository.findById(temporaryId).orElseThrow().getStatus());
        assertNull(repository.findById(temporaryId).orElseThrow().getCompanyTruck());
    }

    @Test
    void deletingEitherSidePreservesTheOtherRecordAndReleasesTheLink() {
        destination();
        Long temporaryId = service.saveImport(dto(), user).getId();
        Long companyId = originalService.createTruck(companyDto()).getId();
        originalService.deleteById(companyId);
        entityManager.flush(); entityManager.clear();
        assertFalse(companyTrucks.existsById(companyId));
        assertEquals(Status.PENDING, repository.findById(temporaryId).orElseThrow().getStatus());
        assertNull(repository.findById(temporaryId).orElseThrow().getCompanyTruck());

        companyId = originalService.createTruck(companyDto()).getId();
        service.delete(temporaryId);
        entityManager.flush(); entityManager.clear();
        assertTrue(companyTrucks.existsById(companyId));
        assertNull(companyTrucks.findById(companyId).orElseThrow().getTemporaryCompanyTruck());
        assertFalse(repository.existsById(temporaryId));
    }

    @Test
    void databaseEnforcesOneTemporaryRecordPerCompanyRecord() {
        destination();
        service.saveImport(dto(), user);
        var company = originalService.createTruck(companyDto());
        var duplicateLink = service.saveImport(dto(), user);
        duplicateLink.setCompanyTruck(company);
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () -> repository.saveAndFlush(duplicateLink));
    }

    @Test
    void editingMatchedTemporaryValuesReleasesTheCompanyLink() {
        destination();
        Long temporaryId = service.saveImport(dto(), user).getId();
        Long companyId = originalService.createTruck(companyDto()).getId();
        var edit = service.getForm(temporaryId);
        assertEquals(Status.DEDUCTED, edit.getStatus());
        edit.setOtherOils("8");
        service.saveForm(edit, user);
        entityManager.flush(); entityManager.clear();
        assertEquals(Status.PENDING, repository.findById(temporaryId).orElseThrow().getStatus());
        assertNull(repository.findById(temporaryId).orElseThrow().getCompanyTruck());
        assertNull(companyTrucks.findById(companyId).orElseThrow().getTemporaryCompanyTruck());
    }

    @Test
    @org.springframework.transaction.annotation.Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    @org.springframework.test.annotation.DirtiesContext(methodMode = org.springframework.test.annotation.DirtiesContext.MethodMode.AFTER_METHOD)
    void failedCompanySaveRollsBackTheTemporaryStatusAndLink() {
        destination();
        Long temporaryId = service.saveImport(dto(), user).getId();
        doThrow(new IllegalStateException("Fuel calculation failed")).when(fuelLoans).calculateForTruck(anyLong(), anyString());
        assertThrows(IllegalStateException.class, () -> originalService.createTruck(companyDto()));
        var temporary = repository.findById(temporaryId).orElseThrow();
        assertEquals(Status.PENDING, temporary.getStatus());
        assertNull(temporary.getCompanyTruck());
        assertEquals(0, companyTrucks.count());
    }

    @ParameterizedTest
    @ValueSource(strings = {"form", "import"})
    void temporaryCreateAndImportFindExistingCompanyRecord(String flow) {
        destination();
        var request = companyDto(); request.setDeductionDate(LocalDate.of(2026, 10, 16));
        if (flow.equals("form")) {
            request.setTotalKm(125.5); request.setLitreQuantity(50.2); request.setTotalOilsChange(50.2);
        }
        Long companyId = originalService.createTruck(request).getId();
        entityManager.flush(); entityManager.clear();
        var input = dto(); input.setDate(request.getDate()); input.setDeductionDate(LocalDate.of(2026, 12, 7));
        var temporary = flow.equals("form") ? service.saveForm(input, user) : service.saveImport(input, user);
        Long temporaryId = temporary.getId();
        entityManager.flush(); entityManager.clear();
        assertPair(companyId, temporaryId);
        assertEquals(user.getId(), companyTrucks.findById(companyId).orElseThrow().getDeductedBy().getId());
        assertEquals(input.getDeductionDate(), companyTrucks.findById(companyId).orElseThrow().getDeductedAt().toLocalDate());

        // Another matching temporary must not steal the existing one-to-one link.
        var duplicate = flow.equals("form") ? service.saveForm(input, user) : service.saveImport(input, user);
        assertNull(duplicate.getCompanyTruck());
        assertEquals(Status.PENDING, duplicate.getStatus());
        entityManager.flush(); entityManager.clear();
        assertPair(companyId, temporaryId);
    }

    @Test
    void temporaryEditFindsAndThenReplacesItsCompanyMatch() {
        destination();
        var request = companyDto();
        request.setTotalKm(125.5); request.setLitreQuantity(50.2); request.setTotalOilsChange(50.2);
        Long firstCompanyId = originalService.createTruck(request).getId();
        var tomorrowDestination = destination();
        tomorrowDestination.setDate(request.getDate().plusDays(1)); destinations.saveAndFlush(tomorrowDestination);
        request.setDate(request.getDate().plusDays(1)); request.setDeductionDate(request.getDeductionDate().plusDays(1));
        request.setDestinationId(tomorrowDestination.getId());
        Long nextCompanyId = originalService.createTruck(request).getId();
        var temporary = dto(); temporary.setOtherOils("10");
        Long temporaryId = service.saveForm(temporary, user).getId();
        assertNull(repository.findById(temporaryId).orElseThrow().getCompanyTruck());

        var edit = service.getForm(temporaryId); edit.setOtherOils(null);
        service.saveForm(edit, user);
        entityManager.flush(); entityManager.clear();
        assertPair(firstCompanyId, temporaryId);
        edit = service.getForm(temporaryId); edit.setDate(request.getDate()); edit.setDeductionDate(request.getDeductionDate());
        service.saveForm(edit, user);
        entityManager.flush(); entityManager.clear();
        assertPair(nextCompanyId, temporaryId);
        assertNull(companyTrucks.findById(firstCompanyId).orElseThrow().getTemporaryCompanyTruck());
    }

    @Test
    @org.springframework.transaction.annotation.Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    @org.springframework.test.annotation.DirtiesContext(methodMode = org.springframework.test.annotation.DirtiesContext.MethodMode.AFTER_METHOD)
    void reverseMatchingRollsBackBothRecordsOnFailure() {
        destination();
        Long companyId = originalService.createTruck(companyDto()).getId();
        var transaction = new org.springframework.transaction.support.TransactionTemplate(
                transactionManager);
        assertThrows(IllegalStateException.class, () -> transaction.executeWithoutResult(status -> {
            service.saveImport(dto(), user);
            entityManager.flush();
            throw new IllegalStateException("Abort temporary import");
        }));
        assertEquals(0, repository.count());
        assertEquals(Status.PENDING, companyTrucks.findById(companyId).orElseThrow().getStatus());
        assertNull(companyTrucks.findById(companyId).orElseThrow().getTemporaryCompanyTruck());
    }

    private void assertPair(Long companyId, Long temporaryId) {
        var company = companyTrucks.findById(companyId).orElseThrow();
        var temporary = repository.findById(temporaryId).orElseThrow();
        assertEquals(Status.DEDUCTED, company.getStatus());
        assertEquals(Status.DEDUCTED, temporary.getStatus());
        assertEquals(companyId, temporary.getCompanyTruck().getId());
        assertEquals(temporaryId, company.getTemporaryCompanyTruck().getId());
    }

    private Destination destination() {
        var destination = new Destination();
        destination.setTruck(truck); destination.setDate(LocalDate.of(2026, 9, 10)); destination.setSetting(setting);
        destination.setCode(setting.getCode()); destination.setName(setting.getName());
        destination.setDistance(setting.getDistance());
        return destinations.saveAndFlush(destination);
    }

    @ParameterizedTest
    @ValueSource(strings = {"form", "import", "main-import"})
    void nullableDeductionDatesPersistAndMatchingUsesRecordDate(String flow) {
        destination();
        var temporary = dto(); temporary.setDeductionDate(null);
        Long tempId = (flow.equals("form") ? service.saveForm(temporary, user) : service.saveImport(temporary, user)).getId();
        var main = companyDto(); main.setDeductionDate(null);
        if (flow.equals("form")) { main.setTotalKm(125.5); main.setLitreQuantity(50.2); main.setTotalOilsChange(50.2); }
        var before = java.time.LocalDateTime.now();
        Long mainId;
        if (flow.equals("main-import")) {
            originalService.saveTruckFromExcel(main, user);
            mainId = companyTrucks.findAll().get(0).getId();
        } else mainId = originalService.createTruck(main).getId();
        var after = java.time.LocalDateTime.now();
        entityManager.flush(); entityManager.clear();
        assertPair(mainId, tempId);
        var saved = companyTrucks.findById(mainId).orElseThrow();
        assertNull(saved.getDeductionDate()); assertNull(repository.findById(tempId).orElseThrow().getDeductionDate());
        assertEquals(temporary.getDate(), saved.getDeductedAt().toLocalDate());
        assertFalse(saved.getDeductedAt().toLocalTime().isBefore(before.toLocalTime().minusSeconds(1)));
        assertFalse(saved.getDeductedAt().toLocalTime().isAfter(after.toLocalTime().plusSeconds(1)));
        // The main record's optional field cannot override the temporary date.
        main.setDeductionDate(java.time.LocalDate.of(2026, 11, 1));
        originalService.updateTruck(mainId, main);
        entityManager.flush(); entityManager.clear();
        assertPair(mainId, tempId);
        assertEquals(temporary.getDate(), companyTrucks.findById(mainId).orElseThrow().getDeductedAt().toLocalDate());
        main.setDeductionDate(null);
        originalService.updateTruck(mainId, main);
        entityManager.flush(); entityManager.clear();
        assertPair(mainId, tempId);
        assertNull(companyTrucks.findById(mainId).orElseThrow().getDeductionDate());

    }

    private CompanyTruckRequestDTO companyDto() {
        var dto = new CompanyTruckRequestDTO();
        dto.setDate(LocalDate.of(2026, 9, 10)); dto.setDeductionDate(LocalDate.of(2026, 9, 10)); dto.setTruckId(truck.getId()); dto.setLicensePlate(truck.getLicensePlate());
        dto.setTotalDestination(setting.getName()); dto.setTotalKm(100.0); dto.setAverage(0.4);
        dto.setMeasurement(Measurement.MODERATE); dto.setMeasurementId(measurementId);
        dto.setLitreQuantity(40.25); dto.setTotalOilsChange(45.75);
        dto.setCreatedBy(user.getId()); dto.setUpdatedBy(user.getId());
        return dto;
    }

    private TemporaryCompanyTruckRequestDTO dto() {
        var dto = new TemporaryCompanyTruckRequestDTO();
        dto.setDate(LocalDate.of(2026, 9, 10)); dto.setDeductionDate(LocalDate.of(2026, 9, 10)); dto.setTruckId(truck.getId()); dto.setLicensePlate("00123");
        dto.setTotalDestination("D-1"); dto.setTotalKm(100.0); dto.setAverage(0.4);
        dto.setMeasurement(Measurement.MODERATE); dto.setMeasurementId(measurementId);
        dto.setLitreQuantity(40.25); dto.setTotalOilsChange(45.75);
        return dto;
    }
}
