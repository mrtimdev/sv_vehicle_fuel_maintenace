package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.*;
import org.springframework.data.domain.AuditorAware;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import sv.timdev.dto.Measurement;
import sv.timdev.dto.Status;
import sv.timdev.entity.*;
import sv.timdev.listener.AuditListener;
import sv.timdev.repository.*;

@DataJpaTest(showSql=false,properties={
        "fuel.public-url=http://localhost:8084/",
        "spring.datasource.url=jdbc:h2:mem:fueltrip;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE",
        "spring.datasource.driver-class-name=org.h2.Driver","spring.datasource.username=sa","spring.datasource.password=",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect","spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.docker.compose.enabled=false","logging.level.root=WARN"})
@AutoConfigureTestDatabase(replace=AutoConfigureTestDatabase.Replace.NONE)
@org.springframework.test.context.ContextConfiguration(classes=FuelTripSyncTest.Config.class)
@org.springframework.test.context.ActiveProfiles("fuel-trip-test")
@org.springframework.transaction.annotation.Transactional(propagation=org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
class FuelTripSyncTest {
    @Configuration @Profile("fuel-trip-test")
    @org.springframework.boot.autoconfigure.domain.EntityScan(basePackageClasses=Truck.class)
    @org.springframework.data.jpa.repository.config.EnableJpaRepositories(basePackageClasses=TruckRepository.class)
    @org.springframework.data.jpa.repository.config.EnableJpaAuditing
    @Import({FuelTripSync.class, ApplicationSettingService.class, sv.timdev.listener.TruckActivityListener.class})
    static class Config {
        @Bean AuditorAware<User> auditor() { return Optional::empty; }
        @Bean FuelDistanceSync sync(FuelDistanceDeliveryRepository repo, ApplicationSettingService settings,
                                    DistanceNotifications notices) {
            return new FuelDistanceSync(repo, settings, notices, true, "test", "http://localhost") {
                @Override Receipt postTrip(Trip trip, boolean remove) {
                    requests.add((remove ? "remove " : "save ") + trip.recordKey());
                    if (offline) throw new org.springframework.web.client.RestClientException("offline");
                    return new Receipt(trip.recordKey(), remove ? null : 7L, !remove, null, null, null);
                }
                @Override Receipt post(Trip trip) {
                    fail("Deduction posted a second time");
                    return null;
                }
            };
        }
    }
    static final List<String> requests = new ArrayList<>();
    static boolean offline;
    @Autowired FuelDistanceSync sync;
    @Autowired FuelTripSync trips;
    @Autowired TruckRepository trucks;
    @Autowired CompanyTruckRepository big;
    @Autowired CompanySmallTruckRepository small;
    @Autowired FuelDistanceDeliveryRepository deliveries;
    @Autowired ApplicationSettingService settings;
    @Autowired org.springframework.transaction.support.TransactionTemplate tx;
    @MockitoBean AuditLogService audit;
    @MockitoBean FuelLoanService loans;
    @MockitoBean DistanceNotifications notices;

    @BeforeEach void setup() {
        new AuditListener().init(audit);
        requests.clear();
        offline = false;
        settings.updateSettings(false,false,false,false,Set.of(),true,false,false,5,null);
    }

    private Truck truck() {
        var truck = new Truck();
        truck.setLicensePlate(UUID.randomUUID().toString().substring(0,8));
        return trucks.saveAndFlush(truck);
    }

    @Test void committedWritesOnlyAndDeductionSharesTheReceipt() {
        var a = truck();
        var b = truck();
        var r = new CompanyTruck();
        r.setMeasurement(Measurement.MILD);
        r.setTruck(a);
        r.setDate(LocalDate.now());
        r.setTotalKm(100d);
        big.saveAndFlush(r);
        assertTrue(requests.isEmpty());
        settings.updateSettings(false,false,false,false,Set.of(),true,true,false,5,null);
        assertTrue(requests.isEmpty());
        tx.executeWithoutResult(t -> {
            var edit = big.findById(r.getId()).orElseThrow();
            edit.setTotalKm(120d);
            big.flush();
            assertTrue(requests.isEmpty());
            t.setRollbackOnly();
        });
        assertTrue(requests.isEmpty());
        r.setTotalKm(110d);
        big.saveAndFlush(r);
        var key = "BIG-" + r.getId();
        assertEquals(List.of("save " + key),requests);
        r.setStatus(Status.DEDUCTED);
        big.saveAndFlush(r);
        assertEquals(FuelDistanceSync.Result.ALREADY_SYNCED,sync.syncDeduction(r));
        r.setTotalDestination("Label only");
        big.saveAndFlush(r);
        assertEquals(1,requests.size());
        r.setTruck(b);
        big.saveAndFlush(r);
        assertEquals(b.getLicensePlate(),deliveries.findById(key).orElseThrow().getPlate());
        r.setClearStatus(sv.timdev.enums.ClearStatus.CLEARED);
        big.saveAndFlush(r);
        assertFalse(deliveries.existsById(key));
        assertEquals(List.of("save " + key, "save " + key, "remove " + key),requests);
    }

    @Test void importedSmallTruckRevisionFailureRetryAndDeletion() {
        settings.updateSettings(false,false,false,false,Set.of(),false,true,false,5,null);
        var r = new CompanySmallTruck();
        r.setTruck(truck());
        r.setDate(LocalDate.now());
        r.setTotalKm(45d);
        r.markImported();
        small.saveAndFlush(r);
        var key = "SMALL-" + r.getId();
        assertEquals(List.of("save " + key), requests);
        assertEquals(FuelDistanceSync.Result.DISABLED,sync.syncDeduction(r,null));
        offline = true;
        r.setTotalKm(55d);
        r.setReviseStatus(sv.timdev.enums.ReviseStatus.REVISED);
        small.saveAndFlush(r);
        assertTrue(sync.failed(key));
        offline = false;
        assertEquals(FuelDistanceSync.Result.SYNCED,trips.retry(new FuelTripSync.Change(true,r.getId())));
        assertEquals(55d, deliveries.findById(key).orElseThrow().getKm());
        offline = true;
        small.deleteById(r.getId());
        assertTrue(deliveries.failedDeletions().stream().anyMatch(d -> key.equals(d.getRecordKey())));
        offline = false;
        assertEquals(FuelDistanceSync.Result.SYNCED,trips.retryDeletion(new FuelTripSync.Change(true,r.getId())));
        assertFalse(deliveries.existsById(key));
        assertEquals(List.of("save " + key,"save " + key,"save " + key,"remove " + key,"remove " + key),requests);
    }

    private CompanyTruck importedBig(Truck truck, String route, double km) {
        var r = new CompanyTruck();
        r.setTruck(truck);
        r.setDate(LocalDate.now());
        r.setMeasurement(Measurement.MILD);
        r.setTotalDestination(route);
        r.setTotalKm(km);
        r.markImported();
        return big.saveAndFlush(r);
    }

    private CompanySmallTruck importedSmall(Truck truck, String route, Double km) {
        var r = new CompanySmallTruck();
        r.setTruck(truck);
        r.setDate(LocalDate.now());
        r.setTotalDestination(route);
        r.setTotalKm(km);
        r.markImported();
        return small.saveAndFlush(r);
    }

    @Test void bigImportsKeepBothRowsAndPromoteOnlyOneCopyAfterClearingOriginal() {
        settings.updateSettings(false,false,false,false,Set.of(),true,true,false,5,null);
        var t = truck();
        var first = importedBig(t, "Depot", 10);
        var second = importedBig(t, " depot ", 10);
        var third = importedBig(t, "Depot", 10);
        String owner = "BIG-" + first.getId();
        String copy = "BIG-" + second.getId();
        assertEquals(List.of("save " + owner), requests);
        assertEquals(owner, deliveries.findById(copy).orElseThrow().getDuplicateOf());
        assertEquals(FuelDistanceSync.Result.ALREADY_SYNCED, sync.syncDeduction(second));
        third.setClearStatus(sv.timdev.enums.ClearStatus.CLEARED);
        big.saveAndFlush(third);
        assertEquals(List.of("save " + owner), requests);
        first.setClearStatus(sv.timdev.enums.ClearStatus.CLEARED);
        big.saveAndFlush(first);
        assertEquals(List.of("save " + owner, "remove " + owner, "save " + copy), requests);
        assertTrue(big.existsById(first.getId()) && big.existsById(second.getId()));
        assertEquals(10d,deliveries.findById(copy).orElseThrow().getKm());
        assertFalse(deliveries.existsById(owner));
    }

    @Test void smallCopiesRetainMileageOnDeleteAndSeparateOnRevision() {
        settings.updateSettings(false,false,false,false,Set.of(),false,true,false,5,null);
        var t = truck();
        var first = importedSmall(t, "A", 5d);
        var second = importedSmall(t, "A", 5d);
        String owner = "SMALL-" + first.getId();
        String copy = "SMALL-" + second.getId();
        assertEquals(List.of("save " + owner), requests);
        second.setTotalKm(8d);
        small.saveAndFlush(second);
        assertEquals(List.of("save " + owner, "save " + copy), requests);
        second.setTotalKm(5d);
        small.saveAndFlush(second);
        assertEquals(owner,deliveries.findById(copy).orElseThrow().getDuplicateOf());
        small.deleteById(first.getId());
        assertEquals(List.of("save " + owner, "save " + copy, "remove " + copy, "remove " + owner, "save " + copy),requests);
    }

    @Test void sameMileageDifferentDestinationsTrucksAndFleetsRemainIndependent() {
        settings.updateSettings(false,false,false,false,Set.of(),false,true,false,5,null);
        var t = truck();
        importedBig(t, "A", 5);
        importedBig(t, "B", 5);
        importedSmall(t, "A", 5d);
        importedSmall(truck(), "A", 5d);
        assertEquals(4,requests.size());
    }
}
