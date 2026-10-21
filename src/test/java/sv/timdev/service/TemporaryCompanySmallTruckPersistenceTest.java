package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;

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
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;

import sv.timdev.dto.CompanySmallTruckRequestDTO;
import sv.timdev.dto.Status;
import sv.timdev.dto.TemporaryCompanySmallTruckRequestDTO;
import sv.timdev.entity.TemporaryCompanySmallTruck;
import sv.timdev.entity.Truck;
import sv.timdev.entity.User;
import sv.timdev.listener.AuditListener;
import sv.timdev.repository.*;

@DataJpaTest(showSql = false, properties = {
        "spring.datasource.url=jdbc:h2:mem:temporary-small-trucks;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE",
        "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.docker.compose.enabled=false",
        "logging.level.root=WARN", "logging.level.org.springframework=WARN", "debug=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes = TemporaryCompanySmallTruckPersistenceTest.PersistenceConfig.class)
@ActiveProfiles("temporary-small-trucks-test")
class TemporaryCompanySmallTruckPersistenceTest {
    @Configuration
    @Profile("temporary-small-trucks-test")
    @EntityScan(basePackageClasses = TemporaryCompanySmallTruck.class)
    @EnableJpaRepositories(basePackageClasses = TemporaryCompanySmallTruckRepository.class)
    @Import({TemporaryCompanySmallTruckService.class, CompanySmallTruckService.class, TemporaryCompanySmallTruckMatchingService.class})
    static class PersistenceConfig {
    }

    @Autowired TemporaryCompanySmallTruckService service;
    @Autowired CompanySmallTruckService originalService;
    @Autowired TemporaryCompanySmallTruckRepository repository;
    @Autowired CompanySmallTruckRepository originals;
    @Autowired TruckRepository trucks;
    @Autowired UserRepository users;
    @Autowired DestinationRepository destinations;
    @Autowired DestinationSettingRepository settings;
    @Autowired EntityManager entityManager;
    @Autowired org.springframework.transaction.PlatformTransactionManager transactionManager;
    @MockBean FuelLoanService fuelLoanService;
    @MockBean AuditLogService audit;
    @MockBean DeliveryOrderAttachmentStorage deliveryOrderStorage;

    private Truck truck;
    private User user;

    @BeforeEach
    void setUp() {
        new AuditListener().init(audit);
        truck = new Truck(); truck.setLicensePlate("00123"); trucks.saveAndFlush(truck);
        user = new User(); user.setUsername("temporary-small-author"); users.saveAndFlush(user);
    }

    @Test
    void createsEditsAndDeletesWithFreeTextWithoutDestinationTables() {
        Long id = service.saveForm(dto(), user).getId();
        entityManager.flush(); entityManager.clear();
        var saved = repository.findById(id).orElseThrow();
        assertEquals(Status.PENDING, saved.getStatus());
        assertEquals(40.25, saved.getLitreQuantity());
        assertEquals("Per trip", saved.getMeasurement());
        assertEquals(user.getId(), saved.getCreatedBy().getId());
        assertNotNull(saved.getCreatedAt());
        var edit = service.getForm(id);
        edit.setMeasurement("Delivery"); edit.setTotalKm(null); edit.setNote("Edited");
        service.saveForm(edit, user);
        entityManager.flush(); entityManager.clear();
        saved = repository.findById(id).orElseThrow();
        assertEquals("Delivery", saved.getMeasurement());
        assertEquals("Edited", saved.getNote());
        assertNull(saved.getTotalKm());
        assertEquals(user.getId(), saved.getUpdatedBy().getId());
        assertEquals(0, destinations.count());
        assertEquals(0, settings.count());
        assertEquals(0, originals.count());
        service.delete(id); entityManager.flush();
        assertFalse(repository.existsById(id));
    }

    @Test
    void importsDefaultToPendingAndPreserveRepeatedHistoricalRecords() {
        var dto = dto(); dto.setStatus(Status.COMPLETED); dto.setTotalKm(null);
        dto.setMeasurement(null); dto.setLitreQuantity(null);
        service.saveImport(dto, user); service.saveImport(dto, user);
        entityManager.clear();
        assertEquals(2, repository.count());
        var saved = repository.findAll().get(0);
        assertEquals(Status.PENDING, saved.getStatus());
        assertNull(saved.getTotalKm()); assertNull(saved.getMeasurement()); assertNull(saved.getLitreQuantity());
        assertEquals(45.75, saved.getTotalOilsChange());
    }

    @ParameterizedTest
    @ValueSource(strings = {"date", "truck", "destination", "km", "fuel", "totalFuel", "note", "status"})
    void rejectsInvalidTemporaryFormData(String field) {
        var dto = dto();
        switch (field) {
            case "date" -> dto.setDate(null);
            case "truck" -> dto.setTruckId(Long.MAX_VALUE);
            case "destination" -> dto.setTotalDestination(" ");
            case "km" -> dto.setTotalKm(Double.NaN);
            case "fuel" -> dto.setLitreQuantity(-1.0);
            case "totalFuel" -> dto.setTotalOilsChange(null);
            case "note" -> dto.setNote("x".repeat(501));
            case "status" -> dto.setStatus(null);
        }
        assertThrows(IllegalArgumentException.class, () -> service.saveForm(dto, user));
        assertEquals(0, repository.count());
    }

    @Test
    void originalFormSaveAndEditDeductBothAndPersistOneToOneLink() {
        Long tempId = service.saveImport(dto(), user).getId();
        var request = companyDto(); request.setNote("Ignored when matching"); request.setAverage(99.0);
        Long mainId = originalService.createTruck(request).getId();
        entityManager.flush(); entityManager.clear();
        assertPair(mainId, tempId);
        originalService.updateTruck(mainId, companyDto());
        entityManager.flush(); entityManager.clear();
        assertPair(mainId, tempId);
    }

    @Test
    void originalImportConsumesOnlyOneUnlinkedMatchingTemporaryAtATime() {
        Long firstId = service.saveImport(dto(), user).getId();
        Long secondId = service.saveImport(dto(), user).getId();
        originalService.saveTruckFromExcel(companyDto(), user);
        entityManager.flush(); entityManager.clear();
        var first = repository.findById(firstId).orElseThrow();
        Long firstMainId = first.getCompanySmallTruck().getId();
        assertPair(firstMainId, firstId);
        assertEquals(Status.PENDING, repository.findById(secondId).orElseThrow().getStatus());
        originalService.saveTruckFromExcel(companyDto(), user);
        entityManager.flush(); entityManager.clear();
        Long secondMainId = repository.findById(secondId).orElseThrow().getCompanySmallTruck().getId();
        assertPair(secondMainId, secondId);
        assertNotEquals(firstMainId, secondMainId);
        assertEquals(2, originals.count());
        assertEquals(0, destinations.count());
    }

    @ParameterizedTest
    @ValueSource(strings = {"date", "plate", "destination", "km", "measurement", "fuel", "totalFuel"})
    void differingMatchFieldOrTruckLeavesBothUnlinked(String field) {
        var temp = dto();
        Long tempId = service.saveForm(temp, user).getId();
        var request = companyDto();
        switch (field) {
            case "date" -> request.setDate(request.getDate().plusDays(1));
            case "plate" -> {
                var other = new Truck(); other.setLicensePlate("OTHER-123"); trucks.saveAndFlush(other);
                request.setTruckId(other.getId());
            }
            case "destination" -> request.setTotalDestination("Other route");
            case "km" -> request.setTotalKm(101.0);
            case "measurement" -> request.setMeasurement("Different measurement");
            case "fuel" -> request.setLitreQuantity(41.25);
            case "totalFuel" -> request.setTotalOilsChange(46.75);
        }
        Long mainId = originalService.createTruck(request).getId();
        entityManager.flush(); entityManager.clear();
        assertEquals(temp.getStatus(), repository.findById(tempId).orElseThrow().getStatus());
        assertNull(repository.findById(tempId).orElseThrow().getCompanySmallTruck());
        assertEquals(Status.PENDING, originals.findById(mainId).orElseThrow().getStatus());
        assertNull(originals.findById(mainId).orElseThrow().getTemporaryCompanySmallTruck());
    }

    @Test
    void editCanFindANewMatchAndChangingMatchedValuesReleasesTheLink() {
        Long tempId = service.saveImport(dto(), user).getId();
        var request = companyDto(); request.setTotalOilsChange(99.0);
        Long mainId = originalService.createTruck(request).getId();
        originalService.updateTruck(mainId, companyDto());
        entityManager.flush(); entityManager.clear();
        assertPair(mainId, tempId);
        originalService.updateTruck(mainId, request);
        entityManager.flush(); entityManager.clear();
        assertEquals(Status.PENDING, repository.findById(tempId).orElseThrow().getStatus());
        assertNull(repository.findById(tempId).orElseThrow().getCompanySmallTruck());
        assertNull(originals.findById(mainId).orElseThrow().getTemporaryCompanySmallTruck());
    }

    @Test
    void nullableValuesAndWhitespaceMatchButMissingNumbersDifferFromZero() {
        var temp = dto(); temp.setTotalKm(null); temp.setLitreQuantity(null); temp.setMeasurement(null);
        Long tempId = service.saveImport(temp, user).getId();
        var main = companyDto(); main.setTotalKm(null); main.setLitreQuantity(null); main.setMeasurement("  ");
        main.setTotalDestination("  Depot   to Port  ");
        Long mainId = originalService.createTruck(main).getId();
        entityManager.flush(); entityManager.clear();
        assertPair(mainId, tempId);
        main.setTotalKm(0.0); originalService.updateTruck(mainId, main);
        entityManager.flush(); entityManager.clear();
        assertNull(originals.findById(mainId).orElseThrow().getTemporaryCompanySmallTruck());
    }

    @Test
    void deletingEitherSidePreservesTheOtherAndReleasesItsLink() {
        Long tempId = service.saveImport(dto(), user).getId();
        Long mainId = originalService.createTruck(companyDto()).getId();
        originalService.deleteById(mainId);
        entityManager.flush(); entityManager.clear();
        assertFalse(originals.existsById(mainId));
        assertEquals(Status.PENDING, repository.findById(tempId).orElseThrow().getStatus());
        assertNull(repository.findById(tempId).orElseThrow().getCompanySmallTruck());
        mainId = originalService.createTruck(companyDto()).getId();
        service.delete(tempId);
        entityManager.flush(); entityManager.clear();
        assertFalse(repository.existsById(tempId));
        assertTrue(originals.existsById(mainId));
        assertNull(originals.findById(mainId).orElseThrow().getTemporaryCompanySmallTruck());
    }

    @Test
    void schemaExcludesWorkflowColumnsAndEnforcesOneToOne() {
        @SuppressWarnings("unchecked")
        List<String> columns = entityManager.createNativeQuery("""
                SELECT LOWER(COLUMN_NAME) FROM INFORMATION_SCHEMA.COLUMNS
                WHERE TABLE_NAME = 'TEMPORARY_COMPANY_SMALL_TRUCKS'
                """).getResultList();
        for (String excluded : List.of("destination_id", "duplicate_status", "revise_status", "rejected_by",
                "requested_by", "pending_by", "approved_by", "pending_at", "rejected_at", "request_status",
                "requested_at", "approved_at")) assertFalse(columns.contains(excluded), excluded);
        assertTrue(columns.contains("company_small_truck_id"));
        service.saveImport(dto(), user);
        var company = originalService.createTruck(companyDto());
        var duplicate = service.saveImport(dto(), user);
        duplicate.setCompanySmallTruck(company);
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () -> repository.saveAndFlush(duplicate));
    }

    @Test
    void filtersAndPaginatesTemporaryEntries() {
        service.saveImport(dto(), user);
        var older = dto(); older.setDate(LocalDate.of(2026, 8, 1)); service.saveImport(older, user);
        var result = service.search(LocalDate.of(2026, 9, 1), null, "port", PageRequest.of(0, 1));
        assertEquals(1, result.getTotalElements());
        assertEquals(2, service.search(null, null, "00123", PageRequest.of(0, 1)).getTotalPages());
        assertTrue(service.search(null, null, "missing", PageRequest.of(0, 20)).isEmpty());
    }

    @Test
    @org.springframework.transaction.annotation.Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    @org.springframework.test.annotation.DirtiesContext(methodMode = org.springframework.test.annotation.DirtiesContext.MethodMode.AFTER_METHOD)
    void failedTransactionRollsBackTheOriginalAndTemporaryDeductionTogether() {
        Long tempId = service.saveImport(dto(), user).getId();
        var transaction = new org.springframework.transaction.support.TransactionTemplate(transactionManager);
        assertThrows(IllegalStateException.class, () -> transaction.executeWithoutResult(status -> {
            originalService.createTruck(companyDto());
            entityManager.flush();
            throw new IllegalStateException("Abort save");
        }));
        var saved = repository.findById(tempId).orElseThrow();
        assertEquals(Status.PENDING, saved.getStatus());
        assertNull(saved.getCompanySmallTruck());
        assertEquals(0, originals.count());
    }

    @ParameterizedTest
    @ValueSource(strings = {"form", "import"})
    void temporaryCreateAndImportFindExistingCompanyRecord(String flow) {
        Long mainId = originalService.createTruck(companyDto()).getId();
        entityManager.flush(); entityManager.clear();
        var input = dto(); input.setDeductionDate(LocalDate.of(2026, 12, 7));
        var temporary = flow.equals("form") ? service.saveForm(input, user) : service.saveImport(input, user);
        Long tempId = temporary.getId();
        entityManager.flush(); entityManager.clear();
        assertPair(mainId, tempId);
        assertEquals(input.getDeductionDate(), originals.findById(mainId).orElseThrow().getDeductedAt().toLocalDate());
        assertEquals(user.getId(), originals.findById(mainId).orElseThrow().getDeductedBy().getId());
        var duplicate = flow.equals("form") ? service.saveForm(dto(), user) : service.saveImport(dto(), user);
        assertNull(duplicate.getCompanySmallTruck());
        assertEquals(Status.PENDING, duplicate.getStatus());
        entityManager.flush(); entityManager.clear();
        assertPair(mainId, tempId);
    }

    @Test
    void temporaryEditFindsAndThenReplacesItsCompanyMatch() {
        Long firstMainId = originalService.createTruck(companyDto()).getId();
        var next = companyDto(); next.setDate(next.getDate().plusDays(1)); next.setDeductionDate(next.getDeductionDate().plusDays(1));
        Long nextMainId = originalService.createTruck(next).getId();
        var temporary = dto(); temporary.setLitreQuantity(99.0);
        Long tempId = service.saveForm(temporary, user).getId();
        assertNull(repository.findById(tempId).orElseThrow().getCompanySmallTruck());
        var edit = service.getForm(tempId); edit.setLitreQuantity(40.25);
        service.saveForm(edit, user);
        entityManager.flush(); entityManager.clear();
        assertPair(firstMainId, tempId);
        edit = service.getForm(tempId); edit.setDate(next.getDate()); edit.setDeductionDate(next.getDeductionDate());
        service.saveForm(edit, user);
        entityManager.flush(); entityManager.clear();
        assertPair(nextMainId, tempId);
        assertNull(originals.findById(firstMainId).orElseThrow().getTemporaryCompanySmallTruck());
    }

    @Test
    void statusIsNotAMatchFieldAndFuelQuantitiesAreRounded() {
        var temporary = dto(); temporary.setStatus(Status.COMPLETED);
        Long tempId = service.saveForm(temporary, user).getId();
        var request = companyDto(); request.setLitreQuantity(40.26); request.setTotalOilsChange(45.76);
        Long mainId = originalService.createTruck(request).getId();
        entityManager.flush(); entityManager.clear();
        assertPair(mainId, tempId);
    }

    private void assertPair(Long mainId, Long tempId) {
        var main = originals.findById(mainId).orElseThrow();
        var temp = repository.findById(tempId).orElseThrow();
        assertEquals(Status.DEDUCTED, main.getStatus());
        assertEquals(Status.DEDUCTED, temp.getStatus());
        assertEquals(tempId, main.getTemporaryCompanySmallTruck().getId());
        assertEquals(mainId, temp.getCompanySmallTruck().getId());
    }

    @ParameterizedTest
    @ValueSource(strings = {"form", "import"})
    void smallInvoiceDetailsPersistAndQuantityChangesClearOnlyTheirVerification(String flow) {
        var request = companyDto(); request.setDeductionDate(LocalDate.of(2026, 10, 14));
        request.setKhb(1); request.setCoke(2); request.setFsmcg(3); request.setOther(4);
        Long id;
        if (flow.equals("form")) id = originalService.createTruck(request).getId();
        else {
            originalService.saveTruckFromExcel(request, user);
            id = originals.findAll().get(0).getId();
        }
        entityManager.flush(); entityManager.clear();
        var saved = originals.findById(id).orElseThrow();
        assertEquals(request.getDeductionDate(), saved.getDeductionDate());
        var invoice = saved.getSmallTruckInvoice();
        assertEquals(10, invoice.getTotal()); assertEquals(2, invoice.getCoke());
        var verification = new sv.timdev.entity.SmallTruckInvoicesVerify();
        verification.setInvoice(invoice); verification.setKhbVerified(true); verification.setCokeVerified(true);
        invoice.setVerify(verification);
        entityManager.persist(verification); entityManager.flush(); entityManager.clear();
        var edit = originalService.convertToDto(originals.findById(id).orElseThrow());
        assertEquals(3, edit.getFsmcg()); edit.setKhb(5); edit.setUpdatedBy(user.getId());
        originalService.updateTruck(id, edit); entityManager.flush(); entityManager.clear();
        saved = originals.findById(id).orElseThrow();
        assertEquals(14, saved.getSmallTruckInvoice().getTotal());
        assertNull(saved.getSmallTruckInvoice().getVerify().getKhbVerified());
        assertTrue(saved.getSmallTruckInvoice().getVerify().getCokeVerified());
        originalService.deleteTruck(id); entityManager.flush();
        assertEquals(0L, entityManager.createQuery("select count(i) from SmallTruckInvoice i", Long.class).getSingleResult());
        assertEquals(0L, entityManager.createQuery("select count(v) from SmallTruckInvoicesVerify v", Long.class).getSingleResult());
    }

    @Autowired CompanyTruckRepository bigTruckRecords;

    @Test
    void clearedRecordsPersistAuditAndAreExcludedFromBothPendingListQueries() {
        var smallRecord = originalService.createTruck(companyDto());
        var bigRecord = new sv.timdev.entity.CompanyTruck();
        bigRecord.setMeasurement(sv.timdev.dto.Measurement.MILD);
        bigRecord.setTruck(truck); bigRecord.setDate(LocalDate.of(2026, 10, 15)); bigRecord.setTotalDestination("Depot");
        bigTruckRecords.save(bigRecord);
        smallRecord.setClearStatus(sv.timdev.enums.ClearStatus.CLEARED); smallRecord.setClearedBy(user); smallRecord.setClearedAt(java.time.LocalDateTime.now());
        bigRecord.setClearStatus(sv.timdev.enums.ClearStatus.CLEARED); bigRecord.setClearedBy(user); bigRecord.setClearedAt(java.time.LocalDateTime.now());
        entityManager.flush(); entityManager.clear();
        var saved = originals.findById(smallRecord.getId()).orElseThrow();
        assertEquals(sv.timdev.enums.ClearStatus.CLEARED, saved.getClearStatus());
        assertEquals(user.getId(), saved.getClearedBy().getId()); assertNotNull(saved.getClearedAt());
        var savedBig = bigTruckRecords.findById(bigRecord.getId()).orElseThrow();
        assertEquals(user.getId(), savedBig.getClearedBy().getId()); assertNotNull(savedBig.getClearedAt());
        var sort = org.springframework.data.domain.Sort.by("id");
        assertTrue(originals.findByFilterQueriesListAndSortAndStatus(null, null, null, sort, Status.PENDING).isEmpty());
        assertTrue(originals.findByFilterQueriesPageAndStatus(null, null, null, PageRequest.of(0, 20), Status.PENDING).isEmpty());
        assertTrue(bigTruckRecords.findByFilterQueriesListAndSortAndStatus(null, null, null, sort, Status.PENDING).isEmpty());
        assertTrue(bigTruckRecords.findByFilterQueriesPageAndStatus(null, null, null, PageRequest.of(0, 20), Status.PENDING).isEmpty());
        assertTrue(originals.existsById(saved.getId())); assertTrue(bigTruckRecords.existsById(savedBig.getId()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"form", "import"})
    void recordDateMatchesAcrossDifferentDeductionDatesAndInvoicesRoundTrip(String flow) {
        var main = companyDto(); main.setDate(LocalDate.of(2026, 8, 1));
        main.setDeductionDate(LocalDate.of(2026, 10, 15));
        Long mainId = originalService.createTruck(main).getId();
        var request = dto(); request.setDate(main.getDate()); request.setDeductionDate(null);
        request.setKhb(1); request.setCoke(2); request.setFsmcg(3); request.setOther(4);
        Long tempId = (flow.equals("form") ? service.saveForm(request, user) : service.saveImport(request, user)).getId();
        entityManager.flush(); entityManager.clear();
        assertPair(mainId, tempId);
        assertEquals(request.getDate(), originals.findById(mainId).orElseThrow().getDeductedAt().toLocalDate());
        var saved = repository.findById(tempId).orElseThrow();
        assertEquals(request.getDeductionDate(), saved.getDeductionDate());
        assertEquals(10, saved.getInvoice().getTotal()); assertEquals(2, saved.getInvoice().getCoke());
        var edit = service.getForm(tempId); assertEquals(3, edit.getFsmcg()); assertEquals(4, edit.getOther());
        edit.setCoke(5); service.saveForm(edit, user); entityManager.flush(); entityManager.clear();
        assertEquals(5, repository.findById(tempId).orElseThrow().getInvoice().getCoke());
        service.delete(tempId); entityManager.flush();
        assertEquals(0L, entityManager.createQuery("select count(i) from TemporarySmallTruckInvoice i", Long.class).getSingleResult());
        assertTrue(originals.existsById(mainId));
    }

    @Test
    void previewAndConfirmedSyncUseDateAndRecheckChangedPairs() {
        var request = dto(); request.setDeductionDate(LocalDate.of(2026, 10, 15));
        Long tempId = service.saveImport(request, user).getId();
        var main = companyDto(); main.setDate(main.getDate().plusDays(5)); main.setDeductionDate(request.getDeductionDate().plusDays(1));
        Long mainId = originalService.createTruck(main).getId();
        assertTrue(service.previewPendingSync().matches().isEmpty());
        var company = originals.findById(mainId).orElseThrow(); company.setDate(request.getDate());
        entityManager.flush(); entityManager.clear();
        var preview = service.previewPendingSync(); assertEquals(1, preview.matches().size());
        assertEquals("Date", preview.matches().get(0).fields().get(0).label());
        assertEquals(request.getDate(), preview.matches().get(0).date());
        company = originals.findById(mainId).orElseThrow(); company.setDate(request.getDate().plusDays(1));
        entityManager.flush();
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> service.deductPendingMatch(tempId, mainId, user));
    }

    @ParameterizedTest
    @ValueSource(strings = {"form", "import", "main-import"})
    void nullableDeductionDatesPersistAndMatchingUsesRecordDate(String flow) {
        var temporary = dto(); temporary.setDeductionDate(null);
        Long tempId = (flow.equals("form") ? service.saveForm(temporary, user) : service.saveImport(temporary, user)).getId();
        var main = companyDto(); main.setDeductionDate(null);
        var before = java.time.LocalDateTime.now();
        Long mainId;
        if (flow.equals("main-import")) {
            originalService.saveTruckFromExcel(main, user);
            mainId = originals.findAll().get(0).getId();
        } else mainId = originalService.createTruck(main).getId();
        var after = java.time.LocalDateTime.now();
        entityManager.flush(); entityManager.clear();
        assertPair(mainId, tempId);
        var saved = originals.findById(mainId).orElseThrow();
        assertNull(saved.getDeductionDate()); assertNull(repository.findById(tempId).orElseThrow().getDeductionDate());
        assertEquals(temporary.getDate(), saved.getDeductedAt().toLocalDate());
        assertFalse(saved.getDeductedAt().toLocalTime().isBefore(before.toLocalTime().minusSeconds(1)));
        assertFalse(saved.getDeductedAt().toLocalTime().isAfter(after.toLocalTime().plusSeconds(1)));
        // The main record's optional field cannot override the temporary date.
        main.setDeductionDate(java.time.LocalDate.of(2026, 11, 1));
        originalService.updateTruck(mainId, main);
        entityManager.flush(); entityManager.clear();
        assertPair(mainId, tempId);
        assertEquals(temporary.getDate(), originals.findById(mainId).orElseThrow().getDeductedAt().toLocalDate());
        main.setDeductionDate(null);
        originalService.updateTruck(mainId, main);
        entityManager.flush(); entityManager.clear();
        assertPair(mainId, tempId);
        assertNull(originals.findById(mainId).orElseThrow().getDeductionDate());

    }

    private CompanySmallTruckRequestDTO companyDto() {
        var dto = new CompanySmallTruckRequestDTO();
        dto.setDate(LocalDate.of(2026, 9, 10)); dto.setDeductionDate(LocalDate.of(2026, 9, 10)); dto.setTruckId(truck.getId()); dto.setLicensePlate("00123");
        dto.setTotalDestination("Depot to Port"); dto.setTotalKm(100.0); dto.setMeasurement("Per trip");
        dto.setLitreQuantity(40.25); dto.setTotalOilsChange(45.75);
        dto.setCreatedBy(user.getId()); dto.setUpdatedBy(user.getId());
        return dto;
    }

    private TemporaryCompanySmallTruckRequestDTO dto() {
        var dto = new TemporaryCompanySmallTruckRequestDTO();
        dto.setDate(LocalDate.of(2026, 9, 10)); dto.setDeductionDate(LocalDate.of(2026, 9, 10)); dto.setTruckId(truck.getId()); dto.setLicensePlate("00123");
        dto.setTotalDestination("Depot to Port"); dto.setTotalKm(100.0); dto.setMeasurement("Per trip");
        dto.setLitreQuantity(40.25); dto.setTotalOilsChange(45.75);
        return dto;
    }
}
