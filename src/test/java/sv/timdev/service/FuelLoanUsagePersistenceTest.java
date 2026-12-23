package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import sv.timdev.dto.FuelLoanRequest;
import sv.timdev.dto.CompanyTruckRequestDTO;
import sv.timdev.dto.Measurement;
import sv.timdev.dto.Status;
import sv.timdev.entity.CompanyTruck;
import sv.timdev.entity.CompanySmallTruck;
import sv.timdev.entity.FuelLoan;
import sv.timdev.entity.Truck;
import sv.timdev.entity.User;
import sv.timdev.entity.Destination;
import sv.timdev.entity.DestinationSetting;
import sv.timdev.enums.FuelLoanStatus;
import sv.timdev.listener.AuditListener;
import sv.timdev.repository.*;

@DataJpaTest(showSql = false, properties = {
        "spring.datasource.url=jdbc:h2:mem:fuel-loan-usage-test;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.docker.compose.enabled=false",
        "logging.level.root=WARN", "logging.level.org.springframework=WARN", "debug=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@org.springframework.test.context.ContextConfiguration(classes = FuelLoanUsagePersistenceTest.PersistenceConfig.class)
@org.springframework.test.context.ActiveProfiles("fuel-loan-usage-test")
class FuelLoanUsagePersistenceTest {
    @org.springframework.context.annotation.Configuration
    @org.springframework.context.annotation.Profile("fuel-loan-usage-test")
    @org.springframework.boot.autoconfigure.domain.EntityScan(basePackageClasses = FuelLoan.class)
    @org.springframework.data.jpa.repository.config.EnableJpaRepositories(basePackageClasses = FuelLoanRepository.class)
    @org.springframework.context.annotation.Import({CompanyTruckService.class, FuelLoanService.class,
            TemporaryCompanyTruckMatchingService.class})
    static class PersistenceConfig {
        @org.springframework.context.annotation.Bean
        ObjectMapper objectMapper() { return new ObjectMapper(); }
    }

    @MockBean FuelDistanceSync distanceSync;
    @Autowired CompanySmallTruckRepository smallTrucks;
    @Autowired SmallTruckFuelLoanUsageRepository smallUsages;
    @Autowired FuelLoanRepository loans;
    @Autowired CompanyTruckRepository companyTrucks;
    @Autowired TruckRepository trucks;
    @Autowired FuelLoanUsageRepository usages;
    @Autowired EntityManager entityManager;
    @Autowired CompanyTruckService companyTruckService;
    @Autowired UserRepository users;
    @Autowired DestinationRepository destinations;
    @Autowired DestinationSettingRepository destinationSettings;
    @MockBean AuditLogService audit;
    @MockBean DeliveryOrderAttachmentStorage deliveryOrderStorage;
    @Autowired FuelLoanService service;

    @BeforeEach void setup() {
        new AuditListener().init(audit);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void clearedAllocationMovesToNextRecordExactlyAsRequested(boolean small) {
        Truck truck = truck(small ? "3B-6180" : "3A-1167");
        Long firstId, nextId;
        if (small) {
            firstId = smallRecord(truck, 277).getId();
            nextId = smallRecord(truck, 327).getId();
        } else {
            firstId = record(truck, 277, Status.PENDING).getId();
            nextId = record(truck, 327, Status.PENDING).getId();
        }
        FuelLoan loan = service.create(request(truck.getId(), "250.00"), "admin");
        assertEquals(FuelLoanStatus.COMPLETED, loan.getStatus());
        if (small) {
            var cleared = smallTrucks.findById(firstId).orElseThrow();
            cleared.setClearStatus(sv.timdev.enums.ClearStatus.CLEARED);
            smallTrucks.saveAndFlush(cleared);
        } else {
            var cleared = companyTrucks.findById(firstId).orElseThrow();
            cleared.setClearStatus(sv.timdev.enums.ClearStatus.CLEARED);
            companyTrucks.saveAndFlush(cleared);
        }
        assertTrue(service.trucksWithClearedLoanAllocations().contains(truck.getId()));
        service.calculateForTruck(truck.getId(), "admin");
        entityManager.flush(); entityManager.clear();
        var balances = small
                ? service.companySmallTruckBalances(smallTrucks.findAllById(List.of(firstId, nextId)))
                : service.companyTruckBalances(companyTrucks.findAllById(List.of(firstId, nextId)));
        assertEquals("0 L", balances.get(firstId).getLoanQuantityFormat());
        assertEquals("277 L", balances.get(firstId).getRemainingQuantityFormat());
        assertEquals("250 L", balances.get(nextId).getLoanQuantityFormat());
        assertEquals("77 L", balances.get(nextId).getRemainingQuantityFormat());
        assertEquals(FuelLoanStatus.COMPLETED, loans.findById(loan.getId()).orElseThrow().getStatus());
        assertFalse(service.trucksWithClearedLoanAllocations().contains(truck.getId()));
        service.calculateForTruck(truck.getId(), "admin");
        assertEquals(1, small ? smallUsages.findByFuelLoan_Id(loan.getId()).size() : usages.findByFuelLoan_Id(loan.getId()).size());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void clearedAllocationReopensCompletedLoanWhenNoEligibleRecordRemains(boolean small) {
        Truck truck = truck(small ? "SM-CLEAR-ONLY" : "BIG-CLEAR-ONLY");
        var bigRecord = small ? null : record(truck, 277, Status.PENDING);
        var smallRecord = small ? smallRecord(truck, 277) : null;
        var loan = service.create(request(truck.getId(), "250.00"), "admin");
        if (small) {
            smallRecord.setClearStatus(sv.timdev.enums.ClearStatus.CLEARED);
            smallTrucks.saveAndFlush(smallRecord);
        } else {
            bigRecord.setClearStatus(sv.timdev.enums.ClearStatus.CLEARED);
            companyTrucks.saveAndFlush(bigRecord);
        }
        service.calculateForTruck(truck.getId(), "admin");
        entityManager.flush(); entityManager.clear();
        var reloaded = loans.findById(loan.getId()).orElseThrow();
        assertEquals(FuelLoanStatus.PENDING, reloaded.getStatus());
        assertEquals(new BigDecimal("250.00"), reloaded.getBalance());
        assertTrue(small ? smallUsages.findByFuelLoan_Id(loan.getId()).isEmpty() : usages.findByFuelLoan_Id(loan.getId()).isEmpty());
    }

    private sv.timdev.entity.CompanySmallTruck smallRecord(Truck truck, double fuel) {
        var record = new sv.timdev.entity.CompanySmallTruck();
        record.setTruck(truck); record.setDate(LocalDate.of(2026, 9, 26));
        record.setStatus(Status.PENDING); record.setTotalOilsChange(fuel);
        return smallTrucks.saveAndFlush(record);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans={false,true})
    void syncStatusFiltersDeductionsBeforePagination(boolean small) {
        var truck = truck("SYNC-TEST");
        var ids = new java.util.ArrayList<Long>();
        for (var status : List.of(Status.DEDUCTED, Status.DEDUCTED, Status.DEDUCTED, Status.PENDING)) {
            if (small) {
                var row = smallRecord(truck, 20);
                row.setStatus(status);
                ids.add(row.getId());
            } else {
                ids.add(record(truck, 20, status).getId());
            }
        }
        String prefix = small ? "SMALL-" : "BIG-";
        entityManager.persist(new sv.timdev.entity.FuelDistanceDelivery(prefix + ids.get(0), "SYNC-TEST", LocalDate.now(), 10, 123L));
        entityManager.persist(new sv.timdev.entity.FuelDistanceDelivery(prefix + ids.get(1), "SYNC-TEST", LocalDate.now(), 10, null));
        entityManager.persist(new sv.timdev.entity.FuelDistanceDelivery((small ? "BIG-" : "SMALL-") + ids.get(2), "SYNC-TEST", LocalDate.now(), 10, 456L));
        entityManager.flush();
        var page = org.springframework.data.domain.PageRequest.of(0, 1);
        var states = List.of("SYNCED", "FAILED", "NONE", "NOT_SYNCED");
        for (int i = 0; i < states.size(); i++) {
            var matches = small
                    ? smallTrucks.findIndexFiltered(null, null, "SYNC-TEST", page, null, null, null, states.get(i)).map(CompanySmallTruck::getId)
                    : companyTrucks.findIndexFiltered(null, null, null, "SYNC-TEST", page, null, null, null, states.get(i)).map(CompanyTruck::getId);
            assertEquals(1, matches.getTotalElements());
            assertEquals(List.of(ids.get(i)), matches.getContent());
        }
        entityManager.createQuery("update FuelDistanceDelivery d set d.lastAttemptAt = null").executeUpdate();
        var legacy = small
                ? smallTrucks.findIndexFiltered(null, null, "SYNC-TEST", page, Status.DEDUCTED, null, null, "NONE")
                : companyTrucks.findIndexFiltered(null, null, null, "SYNC-TEST", page, Status.DEDUCTED, null, null, "NONE");
        assertEquals(3, legacy.getTotalElements());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans={false,true})
    void indexFiltersCombineStatusesAndPaginatePendingRecords(boolean small) {
        var truck = truck(small ? "SM-FILTER" : "BIG-FILTER");
        Long clearedId;
        if (small) {
            var cleared=smallRecord(truck,20); cleared.setClearStatus(sv.timdev.enums.ClearStatus.CLEARED); cleared.setReviseStatus(sv.timdev.enums.ReviseStatus.REVISED); smallTrucks.saveAndFlush(cleared); clearedId=cleared.getId();
            smallRecord(truck,20);
            var legacy=smallRecord(truck,20); smallTrucks.saveAndFlush(legacy);
        } else {
            var cleared=record(truck,20,Status.PENDING); cleared.setClearStatus(sv.timdev.enums.ClearStatus.CLEARED); cleared.setReviseStatus(sv.timdev.enums.ReviseStatus.REVISED); companyTrucks.saveAndFlush(cleared); clearedId=cleared.getId();
            record(truck,20,Status.PENDING);
            var legacy=record(truck,20,Status.PENDING); companyTrucks.saveAndFlush(legacy);
        }
        var pageable=org.springframework.data.domain.PageRequest.of(0,1);
        var cleared = small
                ? smallTrucks.findIndexFiltered(null,null,truck.getLicensePlate(),pageable,Status.PENDING,sv.timdev.enums.ReviseStatus.REVISED,sv.timdev.enums.ClearStatus.CLEARED,null)
                : companyTrucks.findIndexFiltered(null,null,null,truck.getLicensePlate(),pageable,Status.PENDING,sv.timdev.enums.ReviseStatus.REVISED,sv.timdev.enums.ClearStatus.CLEARED,null);
        assertEquals(1,cleared.getTotalElements());
        assertEquals(clearedId,small ? ((sv.timdev.entity.CompanySmallTruck)cleared.getContent().get(0)).getId() : ((CompanyTruck)cleared.getContent().get(0)).getId());
        var pending = small
                ? smallTrucks.findIndexFiltered(null,null,truck.getLicensePlate(),pageable,null,sv.timdev.enums.ReviseStatus.PENDING,sv.timdev.enums.ClearStatus.PENDING,null)
                : companyTrucks.findIndexFiltered(null,null,null,truck.getLicensePlate(),pageable,null,sv.timdev.enums.ReviseStatus.PENDING,sv.timdev.enums.ClearStatus.PENDING,null);
        assertEquals(2,pending.getTotalElements());
        assertEquals(1,pending.getNumberOfElements());
    }

    @Test void smallTruckUsageSurvivesReloadAndBlocksDeletionAfterDeduction() {
        Truck truck = truck("SMALL-FUEL-01");
        var small = new sv.timdev.entity.CompanySmallTruck();
        small.setTruck(truck); small.setDate(LocalDate.of(2026, 10, 5));
        small.setTotalOilsChange(40.0); small.setStatus(Status.PENDING);
        smallTrucks.saveAndFlush(small);
        FuelLoan loan = service.create(request(truck.getId(), "25.00"), "admin");
        Long loanId = loan.getId(), recordId = small.getId();
        entityManager.flush(); entityManager.clear();
        service.calculateForTruck(truck.getId(), "admin");
        assertEquals(1, smallUsages.findByFuelLoan_Id(loanId).size());
        var details = service.usageDetails(loanId);
        assertEquals(new BigDecimal("25.00"), details.totalUsed());
        assertEquals(FuelLoanStatus.COMPLETED, details.status());
        small = smallTrucks.findById(recordId).orElseThrow();
        assertEquals("15 L", service.companySmallTruckBalances(List.of(small)).get(recordId).getRemainingQuantityFormat());
        small.setStatus(Status.DEDUCTED); smallTrucks.saveAndFlush(small);
        assertTrue(service.deletionBlockedLoanIds(List.of(loanId)).contains(loanId));
        assertThrows(IllegalArgumentException.class, () -> service.delete(loanId, "admin"));
    }

    @Test void splitLoanDisplaysOnlyTheQuantityUsedByEachCompanyTruckRecord() {
        Truck truck = truck("3C-7985");
        CompanyTruck first = record(truck, 5, Status.PENDING);
        first.setDate(LocalDate.of(2026, 9, 13));
        CompanyTruck second = record(truck, 419, Status.PENDING);
        second.setDate(LocalDate.of(2026, 9, 18));
        FuelLoan loan = service.create(request(truck.getId(), "10.00"), "admin");
        Long loanId = loan.getId();
        Long firstId = first.getId();
        Long secondId = second.getId();
        entityManager.flush();
        entityManager.clear();

        var details = service.usageDetails(loanId);
        assertEquals(new BigDecimal("10.00"), details.quantity());
        assertEquals(new BigDecimal("10.00"), details.totalUsed());
        assertEquals(FuelLoanStatus.COMPLETED, details.status());
        assertEquals(2, details.usages().size());
        assertTrue(details.usages().stream().allMatch(usage -> usage.quantity().compareTo(new BigDecimal("5")) == 0));

        // Descending display order and pagination must not change each row's deduction.
        var balances = service.companyTruckBalances(List.of(
                companyTrucks.findById(secondId).orElseThrow(), companyTrucks.findById(firstId).orElseThrow()));
        assertEquals("5 L", balances.get(firstId).getLoanQuantityFormat());
        assertEquals("0 L", balances.get(firstId).getRemainingQuantityFormat());
        assertTrue(balances.get(firstId).isDepleted());
        assertEquals("5 L", balances.get(secondId).getLoanQuantityFormat());
        assertEquals("414 L", balances.get(secondId).getRemainingQuantityFormat());
        assertFalse(balances.get(secondId).isDepleted());
        assertEquals(balances.get(secondId), service.companyTruckBalances(
                List.of(companyTrucks.findById(secondId).orElseThrow())).get(secondId));
    }

    @Test void savesLinksAndReleasesThemOnEditAndDeleteWithActualForeignKeys() {
        Truck truck = truck("TEST-LOAN-1");
        CompanyTruck first = record(truck, 30, Status.PENDING);
        CompanyTruck second = record(truck, 20, Status.PENDING);
        record(truck, 100, Status.DEDUCTED);
        record(truck("TEST-OTHER"), 100, Status.PENDING);
        FuelLoan loan = service.create(request(truck.getId(), "60.00"), "admin");
        Long loanId = loan.getId();
        entityManager.flush();
        entityManager.clear();

        FuelLoan saved = loans.findById(loanId).orElseThrow();
        assertEquals(FuelLoanStatus.PARTIAL, saved.getStatus());
        assertEquals(new BigDecimal("10.00"), saved.getBalance());
        var links = usages.findByFuelLoan_Id(loanId);
        assertEquals(2, links.size());
        assertEquals(new BigDecimal("50.00"), links.stream().map(u -> u.getQuantity()).reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(List.of(first.getId(), second.getId()), links.stream()
                .map(u -> u.getCompanyTruck().getId()).sorted().toList());
        var initialBalances = service.companyTruckBalances(companyTrucks.findAllById(List.of(first.getId(), second.getId())));
        assertEquals("30 L", initialBalances.get(first.getId()).getLoanQuantityFormat());
        assertEquals("20 L", initialBalances.get(second.getId()).getLoanQuantityFormat());
        assertEquals("0 L", initialBalances.get(first.getId()).getRemainingQuantityFormat());

        service.calculateBalance(loanId, "admin");
        assertEquals(2, usages.count());
        service.update(loanId, request(truck.getId(), "20.00"), "editor");
        entityManager.flush();
        entityManager.clear();
        assertEquals(FuelLoanStatus.COMPLETED, loans.findById(loanId).orElseThrow().getStatus());
        assertEquals(1, usages.count());
        assertEquals(new BigDecimal("20.00"), usages.findByFuelLoan_Id(loanId).get(0).getQuantity());
        var editedBalances = service.companyTruckBalances(companyTrucks.findAllById(List.of(first.getId(), second.getId())));
        assertEquals("20 L", editedBalances.get(first.getId()).getLoanQuantityFormat());
        assertEquals("10 L", editedBalances.get(first.getId()).getRemainingQuantityFormat());
        assertEquals("0 L", editedBalances.get(second.getId()).getLoanQuantityFormat());

        service.delete(loanId, "admin");
        entityManager.flush();
        entityManager.clear();
        assertFalse(loans.existsById(loanId));
        assertEquals(0, usages.count());
        var balances = service.companyTruckBalances(companyTrucks.findAllById(List.of(first.getId(), second.getId())));
        assertEquals("30 L", balances.get(first.getId()).getRemainingQuantityFormat());
    }

    @Test void deletingOneLoanPreservesOtherLoanUsageOnTheSameRecord() {
        Truck truck = truck("TEST-LOAN-2");
        FuelLoan first = service.create(request(truck.getId(), "30.00"), "admin");
        FuelLoan next = service.create(request(truck.getId(), "20.00"), "admin");
        CompanyTruck record = record(truck, 50, Status.PENDING);
        service.calculateForTruck(truck.getId(), "admin");
        assertEquals(FuelLoanStatus.COMPLETED, first.getStatus());
        assertEquals(FuelLoanStatus.COMPLETED, next.getStatus());
        assertEquals(2, usages.count());
        Long retainedUsageId = usages.findByFuelLoan_Id(next.getId()).get(0).getId();
        service.delete(first.getId(), "admin");
        entityManager.flush();
        entityManager.clear();
        assertEquals(FuelLoanStatus.COMPLETED, loans.findById(next.getId()).orElseThrow().getStatus());
        assertTrue(usages.existsById(retainedUsageId));
        var total = usages.sumByCompanyTruckIds(List.of(record.getId())).get(0);
        assertEquals(new BigDecimal("20.00"), total.getQuantity());
    }

    @Test void companyTruckSaveAndEditAutomaticallyCompletePartialLoanUsingUnusedRecords() {
        Truck truck = truck("TEST-AUTO-SAVE");
        User user = user("auto-editor");
        FuelLoan loan = service.create(request(truck.getId(), "60.00"), user.getUsername());
        assertEquals(FuelLoanStatus.PENDING, loan.getStatus());
        CompanyTruck used = companyTruckService.createTruck(companyRequest(truck, user, 50));
        assertEquals(FuelLoanStatus.PARTIAL, loan.getStatus());
        assertEquals(new BigDecimal("10.00"), loan.getBalance());

        // Re-running calculation alone must not spend an already used record again.
        service.calculateForTruck(truck.getId(), user.getUsername());
        assertEquals(new BigDecimal("10.00"), loan.getBalance());
        assertEquals(1, usages.findByFuelLoan_Id(loan.getId()).size());

        CompanyTruck unused = companyTruckService.createTruck(companyRequest(truck, user, 0, 11));
        companyTruckService.updateTruck(unused.getId(), companyRequest(truck, user, 10, 11));
        entityManager.flush();
        entityManager.clear();
        FuelLoan saved = loans.findById(loan.getId()).orElseThrow();
        assertEquals(FuelLoanStatus.COMPLETED, saved.getStatus());
        assertEquals(new BigDecimal("0.00"), saved.getBalance());
        var links = usages.findByFuelLoan_Id(loan.getId());
        assertEquals(2, links.size());
        assertTrue(links.stream().allMatch(u -> u.getCreatedBy().equals("auto-editor")));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
            "100, 0.00, COMPLETED, 60.00", "20, 40.00, PARTIAL, 20.00", "0, 60.00, PENDING, 0.00"
    })
    void editingUsedCompanyTruckSynchronizesUsageAndBalance(double oil, String balance,
            FuelLoanStatus status, String usedQuantity) {
        Truck truck = truck("TEST-EDIT-USED");
        User user = user("edit-used");
        FuelLoan loan = service.create(request(truck.getId(), "60.00"), user.getUsername());
        CompanyTruck source = companyTruckService.createTruck(companyRequest(truck, user, 50));
        assertEquals(new BigDecimal("10.00"), loan.getBalance());

        companyTruckService.updateTruck(source.getId(), companyRequest(truck, user, oil));
        entityManager.flush(); entityManager.clear();

        FuelLoan saved = loans.findById(loan.getId()).orElseThrow();
        assertEquals(new BigDecimal(balance), saved.getBalance());
        assertEquals(status, saved.getStatus());
        assertEquals(new BigDecimal("60.00"), saved.getQuantity());
        var details = service.usageDetails(loan.getId());
        assertEquals(0, new BigDecimal(usedQuantity).compareTo(details.totalUsed()));
        assertEquals(oil > 0 ? 1 : 0, details.usages().size());
        var sourceBalance = service.companyTruckBalances(companyTrucks.findAllById(List.of(source.getId())))
                .get(source.getId());
        assertEquals(oil == 100 ? "40 L" : "0 L", sourceBalance.getRemainingQuantityFormat());

        // Repeated saves/calculations must replace usage, never double-count it.
        companyTruckService.updateTruck(source.getId(), companyRequest(truck, user, oil));
        service.calculateBalance(loan.getId(), user.getUsername());
        entityManager.flush(); entityManager.clear();
        assertEquals(new BigDecimal(balance), loans.findById(loan.getId()).orElseThrow().getBalance());
        assertEquals(oil > 0 ? 1 : 0, usages.count());
    }

    @Test void editingCompanyTruckLinkedToCompletedLoanPreservesSavedUsageAndBalance() {
        Truck truck = truck("TEST-REOPEN");
        User user = user("reopen-editor");
        FuelLoan loan = service.create(request(truck.getId(), "60.00"), user.getUsername());
        CompanyTruck first = companyTruckService.createTruck(companyRequest(truck, user, 50));
        CompanyTruck second = companyTruckService.createTruck(companyRequest(truck, user, 10, 11));
        assertEquals(FuelLoanStatus.COMPLETED, loan.getStatus());
        second.setStatus(Status.DEDUCTED);
        Long retainedUsageId = usages.findByFuelLoan_Id(loan.getId()).stream()
                .filter(usage -> usage.getCompanyTruck().getId().equals(second.getId())).findFirst().orElseThrow().getId();
        FuelLoan next = service.create(request(truck.getId(), "20.00"), user.getUsername());

        companyTruckService.updateTruck(first.getId(), companyRequest(truck, user, 20));
        entityManager.flush(); entityManager.clear();

        FuelLoan saved = loans.findById(loan.getId()).orElseThrow();
        assertEquals(new BigDecimal("0.00"), saved.getBalance());
        assertEquals(FuelLoanStatus.COMPLETED, saved.getStatus());
        assertEquals(new BigDecimal("60.00"), service.usageDetails(loan.getId()).totalUsed());
        assertEquals(new BigDecimal("10.00"), usages.findById(retainedUsageId).orElseThrow().getQuantity());
        assertEquals(FuelLoanStatus.PENDING, loans.findById(next.getId()).orElseThrow().getStatus());
        assertEquals(2, usages.count());
    }

    @Test void movingUsedCompanyTruckRestoresOldTruckLoanAndCalculatesNewTruckLoan() {
        Truck oldTruck = truck("TEST-MOVE-OLD");
        Truck newTruck = truck("TEST-MOVE-NEW");
        User user = user("move-editor");
        FuelLoan oldLoan = service.create(request(oldTruck.getId(), "60.00"), user.getUsername());
        FuelLoan newLoan = service.create(request(newTruck.getId(), "30.00"), user.getUsername());
        CompanyTruck source = companyTruckService.createTruck(companyRequest(oldTruck, user, 50));

        companyTruckService.updateTruck(source.getId(), companyRequest(newTruck, user, 40));
        entityManager.flush(); entityManager.clear();

        assertEquals(new BigDecimal("60.00"), loans.findById(oldLoan.getId()).orElseThrow().getBalance());
        assertEquals(FuelLoanStatus.PENDING, loans.findById(oldLoan.getId()).orElseThrow().getStatus());
        assertTrue(usages.findByFuelLoan_Id(oldLoan.getId()).isEmpty());
        assertEquals(new BigDecimal("0.00"), loans.findById(newLoan.getId()).orElseThrow().getBalance());
        assertEquals(FuelLoanStatus.COMPLETED, loans.findById(newLoan.getId()).orElseThrow().getStatus());
        var links = usages.findByFuelLoan_Id(newLoan.getId());
        assertEquals(1, links.size());
        assertEquals(source.getId(), links.get(0).getCompanyTruck().getId());
        assertEquals(new BigDecimal("30.00"), links.get(0).getQuantity());
    }

    @Test void editingDeductedCompanyTruckKeepsItsSavedUsage() {
        Truck truck = truck("TEST-EDIT-DEDUCTED");
        User user = user("deducted-editor");
        FuelLoan loan = service.create(request(truck.getId(), "60.00"), user.getUsername());
        CompanyTruck source = companyTruckService.createTruck(companyRequest(truck, user, 50));
        source.setStatus(Status.DEDUCTED);
        Long usageId = usages.findByFuelLoan_Id(loan.getId()).get(0).getId();
        var edit = companyRequest(truck, user, 50);
        edit.setNote("Updated note");
        companyTruckService.updateTruck(source.getId(), edit);
        entityManager.flush(); entityManager.clear();

        assertTrue(usages.existsById(usageId));
        assertEquals(new BigDecimal("10.00"), loans.findById(loan.getId()).orElseThrow().getBalance());
        assertTrue(service.usageDetails(loan.getId()).deleteBlocked());
    }

    @Test void companyTruckExcelImportAutomaticallyContinuesPartialLoan() {
        Truck truck = truck("TEST-AUTO-IMPORT");
        User user = user("auto-importer");
        FuelLoan loan = service.create(request(truck.getId(), "60.00"), user.getUsername());
        companyTruckService.createTruck(companyRequest(truck, user, 50));
        assertEquals(new BigDecimal("10.00"), loan.getBalance());
        companyTruckService.saveTruckFromExcel(companyRequest(truck, user, 10, 11), user);
        entityManager.flush();
        entityManager.clear();
        assertEquals(FuelLoanStatus.COMPLETED, loans.findById(loan.getId()).orElseThrow().getStatus());
        assertEquals(new BigDecimal("0.00"), loans.findById(loan.getId()).orElseThrow().getBalance());
        assertEquals(2, usages.findByFuelLoan_Id(loan.getId()).size());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"SAVE", "EDIT", "IMPORT"})
    void companyTruckAppliesMultipleLoansAndSumsUsedQuantities(String action) {
        Truck truck = truck("TEST-MULTIPLE-" + action);
        User user = user("multiple-editor");
        FuelLoan completed = service.create(request(truck.getId(), "5.00"), user.getUsername());
        companyTruckService.createTruck(companyRequest(truck, user, 5));
        FuelLoan partial = service.create(request(truck.getId(), "60.00"), user.getUsername());
        companyTruckService.createTruck(companyRequest(truck, user, 50, 11));
        FuelLoan pending = service.create(request(truck.getId(), "60.00"), user.getUsername());
        assertEquals(FuelLoanStatus.PARTIAL, partial.getStatus());
        assertEquals(new BigDecimal("10.00"), partial.getBalance());
        assertEquals(FuelLoanStatus.PENDING, pending.getStatus());

        CompanyTruck source;
        if (action.equals("SAVE")) {
            source = companyTruckService.createTruck(companyRequest(truck, user, 50, 12));
        } else if (action.equals("EDIT")) {
            source = companyTruckService.createTruck(companyRequest(truck, user, 0, 12));
            companyTruckService.updateTruck(source.getId(), companyRequest(truck, user, 50, 12));
        } else {
            companyTruckService.saveTruckFromExcel(companyRequest(truck, user, 50, 12), user);
            var records = companyTrucks.findByTruck_IdAndStatusOrderByIdAsc(truck.getId(), Status.PENDING);
            source = records.get(records.size() - 1);
        }
        Long sourceId = source.getId();
        entityManager.flush(); entityManager.clear();

        var links = usages.findByCompanyTruck_IdOrderByFuelLoan_IdAsc(sourceId);
        assertEquals(2, links.size());
        assertEquals(List.of(partial.getId(), pending.getId()), links.stream().map(u -> u.getFuelLoan().getId()).toList());
        assertEquals(List.of(new BigDecimal("10.00"), new BigDecimal("40.00")),
                links.stream().map(u -> u.getQuantity()).toList());
        assertEquals(FuelLoanStatus.COMPLETED, loans.findById(partial.getId()).orElseThrow().getStatus());
        assertEquals(new BigDecimal("20.00"), loans.findById(pending.getId()).orElseThrow().getBalance());
        assertEquals(FuelLoanStatus.PARTIAL, loans.findById(pending.getId()).orElseThrow().getStatus());
        assertEquals(FuelLoanStatus.COMPLETED, loans.findById(completed.getId()).orElseThrow().getStatus());
        assertEquals(1, usages.findByFuelLoan_Id(completed.getId()).size());
        var balance = service.companyTruckBalances(companyTrucks.findAllById(List.of(sourceId))).get(sourceId);
        // Sum the 10 L and 40 L applied here, even though both original loans are 60 L.
        assertEquals("50 L", balance.getLoanQuantityFormat());
        assertEquals("0 L", balance.getRemainingQuantityFormat());

        var usageIds = links.stream().map(u -> u.getId()).sorted().toList();
        service.calculateForTruck(truck.getId(), user.getUsername());
        assertEquals(usageIds, usages.findByCompanyTruck_IdOrderByFuelLoan_IdAsc(sourceId).stream()
                .map(u -> u.getId()).sorted().toList());

        // When oil increases, pending loan can use the additional oil even if another linked loan is completed
        companyTruckService.updateTruck(sourceId, companyRequest(truck, user, 100, 12));
        entityManager.flush(); entityManager.clear();
        assertEquals(new BigDecimal("0.00"), loans.findById(pending.getId()).orElseThrow().getBalance());
        assertEquals(FuelLoanStatus.COMPLETED, loans.findById(pending.getId()).orElseThrow().getStatus());
        balance = service.companyTruckBalances(companyTrucks.findAllById(List.of(sourceId))).get(sourceId);
        assertEquals("70 L", balance.getLoanQuantityFormat());
        assertEquals("30 L", balance.getRemainingQuantityFormat());

        companyTruckService.updateTruck(sourceId, companyRequest(truck, user, 5, 12));
        entityManager.flush(); entityManager.clear();
        assertEquals(new BigDecimal("0.00"), loans.findById(partial.getId()).orElseThrow().getBalance());
        assertEquals(FuelLoanStatus.COMPLETED, loans.findById(partial.getId()).orElseThrow().getStatus());
        assertEquals(new BigDecimal("0.00"), loans.findById(pending.getId()).orElseThrow().getBalance());
        assertEquals(FuelLoanStatus.COMPLETED, loans.findById(pending.getId()).orElseThrow().getStatus());
    }

    @Test
    void bigTruckCalculatesMultipleLoansOnSameCompanyTruckRecord() {
        Truck truck = truck("3D-0122");
        User user = user("loan-user");
        FuelLoan loan1 = service.create(request(truck.getId(), "150.00"), user.getUsername());
        CompanyTruck record = companyTruckService.createTruck(companyRequest(truck, user, 272));
        entityManager.flush();
        entityManager.clear();

        assertEquals(FuelLoanStatus.COMPLETED, loans.findById(loan1.getId()).orElseThrow().getStatus());
        assertEquals(new BigDecimal("0.00"), loans.findById(loan1.getId()).orElseThrow().getBalance());

        var balance1 = service.companyTruckBalances(List.of(companyTrucks.findById(record.getId()).orElseThrow()))
                .get(record.getId());
        assertEquals("150 L", balance1.getLoanQuantityFormat());
        assertEquals("122 L", balance1.getRemainingQuantityFormat());

        FuelLoan loan2 = service.create(request(truck.getId(), "90.00"), user.getUsername());
        entityManager.flush();
        entityManager.clear();

        assertEquals(FuelLoanStatus.COMPLETED, loans.findById(loan2.getId()).orElseThrow().getStatus());
        assertEquals(new BigDecimal("0.00"), loans.findById(loan2.getId()).orElseThrow().getBalance());

        var balance2 = service.companyTruckBalances(List.of(companyTrucks.findById(record.getId()).orElseThrow()))
                .get(record.getId());
        assertEquals("240 L", balance2.getLoanQuantityFormat());
        assertEquals("32 L", balance2.getRemainingQuantityFormat());
    }

    @Test
    void smallTruckCalculatesMultipleLoansOnSameRecord() {
        Truck truck = truck("SMALL-3D-0122");
        User user = user("small-loan-user");
        FuelLoan loan1 = service.create(request(truck.getId(), "150.00"), user.getUsername());
        CompanySmallTruck record = smallRecord(truck, 272);
        service.calculateForTruck(truck.getId(), user.getUsername());
        entityManager.flush();
        entityManager.clear();

        assertEquals(FuelLoanStatus.COMPLETED, loans.findById(loan1.getId()).orElseThrow().getStatus());
        assertEquals(new BigDecimal("0.00"), loans.findById(loan1.getId()).orElseThrow().getBalance());

        var balance1 = service.companySmallTruckBalances(List.of(smallTrucks.findById(record.getId()).orElseThrow()))
                .get(record.getId());
        assertEquals("150 L", balance1.getLoanQuantityFormat());
        assertEquals("122 L", balance1.getRemainingQuantityFormat());

        FuelLoan loan2 = service.create(request(truck.getId(), "90.00"), user.getUsername());
        entityManager.flush();
        entityManager.clear();

        assertEquals(FuelLoanStatus.COMPLETED, loans.findById(loan2.getId()).orElseThrow().getStatus());
        assertEquals(new BigDecimal("0.00"), loans.findById(loan2.getId()).orElseThrow().getBalance());

        var balance2 = service.companySmallTruckBalances(List.of(smallTrucks.findById(record.getId()).orElseThrow()))
                .get(record.getId());
        assertEquals("240 L", balance2.getLoanQuantityFormat());
        assertEquals("32 L", balance2.getRemainingQuantityFormat());
    }

    private User user(String username) {
        User user = new User(); user.setUsername(username); return users.saveAndFlush(user);
    }

    @Test void deductedUsagePreventsDeletingOnlyTheLinkedLoan() {
        Truck truck = truck("TEST-DEDUCTED");
        CompanyTruck record = record(truck, 50, Status.PENDING);
        FuelLoan linked = service.create(request(truck.getId(), "30.00"), "admin");
        record.setStatus(Status.DEDUCTED);
        FuelLoan unrelated = service.create(request(truck.getId(), "20.00"), "admin");
        entityManager.flush(); entityManager.clear();
        assertEquals(java.util.Set.of(linked.getId()), service.deletionBlockedLoanIds(List.of(linked.getId(), unrelated.getId())));
        var details = service.usageDetails(linked.getId());
        assertTrue(details.deleteBlocked());
        assertEquals(new BigDecimal("30.00"), details.totalUsed());
        assertEquals(Status.DEDUCTED, details.usages().get(0).companyTruckStatus());
        assertEquals(record.getId(), details.usages().get(0).companyTruckId());

        service.delete(unrelated.getId(), "admin");
        assertFalse(loans.existsById(unrelated.getId()));
        var error = assertThrows(IllegalArgumentException.class, () -> service.delete(linked.getId(), "admin"));
        assertTrue(error.getMessage().contains("DEDUCTED"));
        assertTrue(loans.existsById(linked.getId()));
        assertEquals(1, usages.findByFuelLoan_Id(linked.getId()).size());
    }

    private CompanyTruckRequestDTO companyRequest(Truck truck, User user, double oil) {
        return companyRequest(truck, user, oil, 10);
    }

    private CompanyTruckRequestDTO companyRequest(Truck truck, User user, double oil, int day) {
        DestinationSetting setting = destinationSettings.findByCode("AUTO");
        if (setting == null) {
            setting = new DestinationSetting(); setting.setCode("AUTO"); setting.setName("AUTO");
            destinationSettings.saveAndFlush(setting);
        }
        LocalDate date = LocalDate.of(2026, 9, day);
        if (!destinations.existsByDateAndTruckIdAndSettingId(date, truck.getId(), setting.getId())) {
            Destination destination = new Destination(); destination.setDate(date); destination.setTruck(truck);
            destination.setSetting(setting); destination.setCode(setting.getCode()); destination.setName(setting.getName());
            destinations.saveAndFlush(destination);
        }
        CompanyTruckRequestDTO dto = new CompanyTruckRequestDTO();
        dto.setTruckId(truck.getId()); dto.setLicensePlate(truck.getLicensePlate());
        dto.setDate(date); dto.setDeductionDate(date); dto.setTotalDestination("AUTO");
        dto.setMeasurement(Measurement.MILD); dto.setTotalKm(100.0); dto.setAverage(10.0);
        dto.setLitreQuantity(oil); dto.setTotalOilsChange(oil); dto.setCreatedBy(user.getId()); dto.setUpdatedBy(user.getId());
        return dto;
    }

    private Truck truck(String plate) {
        Truck truck = new Truck(); truck.setLicensePlate(plate);
        return trucks.saveAndFlush(truck);
    }

    private CompanyTruck record(Truck truck, double oil, Status status) {
        CompanyTruck record = new CompanyTruck();
        record.setTruck(truck); record.setDate(LocalDate.of(2026, 9, 10));
        record.setMeasurement(Measurement.values()[0]); record.setTotalOilsChange(oil); record.setStatus(status);
        return companyTrucks.saveAndFlush(record);
    }

    private FuelLoanRequest request(Long truckId, String quantity) {
        FuelLoanRequest request = new FuelLoanRequest();
        request.setTruckId(truckId); request.setDate(LocalDate.of(2026, 9, 10)); request.setQuantity(new BigDecimal(quantity));
        return request;
    }
}
