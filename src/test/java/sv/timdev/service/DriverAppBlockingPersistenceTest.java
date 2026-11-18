package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.ContextConfiguration;
import sv.timdev.entity.Truck;
import sv.timdev.enums.DriverAppStatus;
import sv.timdev.repository.*;

@DataJpaTest(showSql=false, properties={
    "spring.datasource.url=jdbc:h2:mem:driver-blocking;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE",
    "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=",
    "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
    "spring.jpa.hibernate.ddl-auto=create-drop", "spring.docker.compose.enabled=false", "logging.level.root=ERROR", "debug=false"
})
@AutoConfigureTestDatabase(replace=AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes=DriverAppBlockingPersistenceTest.Config.class)
class DriverAppBlockingPersistenceTest {
    @Configuration @EntityScan(basePackageClasses=Truck.class)
    @EnableJpaRepositories(basePackageClasses=DriverAppBlockingRepository.class)
    @Import(DriverAppBlockingService.class)
    static class Config {}
    @Autowired DriverAppBlockingService service;
    @Autowired DriverAppBlockingRepository records;
    @Autowired DriverAppStatusHistoryRepository history;
    @Autowired TruckRepository trucks;
    @Autowired jakarta.persistence.EntityManager em;

    @Test void savesVersionedTransitionsAndOrderedAuditTrail() {
        new sv.timdev.listener.AuditListener().init(org.mockito.Mockito.mock(AuditLogService.class));
        var truck=new Truck();truck.setLicensePlate("DRIVER-TEST");trucks.saveAndFlush(truck);
        var record=service.create(LocalDate.of(2026,11,18),truck.getId(),"Initial block","creator");
        Long id=record.getId();Long initialVersion=record.getVersion();
        service.changeStatus(id,initialVersion,DriverAppStatus.OPENED,"Documents approved","reviewer");
        records.flush();em.clear();
        var updated=records.findById(id).orElseThrow();
        assertEquals(DriverAppStatus.OPENED,updated.getDriverAppStatus());assertTrue(updated.getVersion()>initialVersion);
        service.changeStatus(id,updated.getVersion(),DriverAppStatus.BLOCKED,"Documents expired","operator");
        records.flush();em.clear();
        assertEquals(DriverAppStatus.BLOCKED,records.findById(id).orElseThrow().getDriverAppStatus());
        var events=history.findByBlockingIdOrderByIdDesc(id,PageRequest.of(0,25));
        assertEquals(3,events.getTotalElements());
        assertEquals("Documents expired",events.getContent().get(0).getReason());
        assertEquals(DriverAppStatus.OPENED,events.getContent().get(0).getFromStatus());
        assertEquals("reviewer",events.getContent().get(1).getChangedBy());
        assertNull(events.getContent().get(2).getFromStatus());
        assertTrue(records.existsByTruckId(truck.getId()));
        var current = records.findById(id).orElseThrow();
        service.edit(id, current.getVersion(), LocalDate.of(2026,11,19), "Corrected date");
        records.flush();em.clear();
        current = records.findById(id).orElseThrow();
        assertEquals(LocalDate.of(2026,11,19), current.getDate());
        assertEquals(3, history.findByBlockingIdOrderByIdDesc(id,PageRequest.of(0,25)).getTotalElements());
        service.delete(id, current.getVersion());
        records.flush();em.clear();
        assertFalse(records.existsById(id));
        assertEquals(0, history.findByBlockingIdOrderByIdDesc(id,PageRequest.of(0,25)).getTotalElements());
        assertTrue(trucks.existsById(truck.getId()));
    }
}
