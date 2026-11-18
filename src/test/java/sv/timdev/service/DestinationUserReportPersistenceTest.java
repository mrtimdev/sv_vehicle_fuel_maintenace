package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.*;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.ContextConfiguration;
import sv.timdev.entity.*;
import sv.timdev.dto.Status;
import sv.timdev.repository.*;

@DataJpaTest(showSql=false,properties={"spring.datasource.url=jdbc:h2:mem:destination-user-report;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE","spring.datasource.driver-class-name=org.h2.Driver","spring.datasource.username=sa","spring.datasource.password=","spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect","spring.jpa.hibernate.ddl-auto=create-drop","spring.docker.compose.enabled=false","spring.jpa.properties.hibernate.generate_statistics=true","logging.level.org.hibernate.stat=OFF","logging.level.org.hibernate.engine.internal.StatisticalLoggingSessionEventListener=OFF","logging.level.root=WARN","debug=false"})
@AutoConfigureTestDatabase(replace=AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes=DestinationUserReportPersistenceTest.Config.class)
class DestinationUserReportPersistenceTest {
    @Configuration @EntityScan(basePackageClasses=Destination.class) @EnableJpaRepositories(basePackageClasses=DestinationRepository.class)
    @Import({DestinationUserReportRepository.class,DestinationUserReportService.class}) static class Config {}
    @org.springframework.boot.test.mock.mockito.MockBean AuditLogService audit;
    @org.junit.jupiter.api.BeforeEach void auditListener() { new sv.timdev.listener.AuditListener().init(audit); }
    @Autowired jakarta.persistence.EntityManager em;
    @Autowired DestinationUserReportService service;
    private Truck truck;
    private final LocalDate day=LocalDate.of(2026,10,20);
    private Destination record(String route,Status status,LocalDate date) {
        if(truck==null){truck=new Truck();truck.setLicensePlate("3A-0001");em.persist(truck);}
        var setting=new DestinationSetting();setting.setCode(route);setting.setName(route);setting.setDistance(120);em.persist(setting);
        var d=new Destination();d.setCode("old");d.setName("Old route");d.setDate(date);d.setDistance(10);d.setStatus(status);d.setSetting(setting);d.setTruck(truck);em.persist(d);
        var invoice=new DestinationInvoice();invoice.setDestination(d);invoice.setKhb(2);invoice.setEirOut(3);em.persist(invoice);d.setInvoice(invoice);em.flush();return d;
    }
    private DestinationUserReportRepository.Filter filter(String query) {return new DestinationUserReportRepository.Filter(query,null,null,"date","desc");}
    @Test void boundedProjectionPreservesScopeSettingsInvoicesSearchAndDateFiltering() {
        record("KHB",Status.PENDING,day);record("KHB2",Status.COMPLETED,day.minusDays(1));record("Hidden",Status.DEDUCTED,day);
        em.clear(); var statistics=em.getEntityManagerFactory().unwrap(org.hibernate.SessionFactory.class).getStatistics(); statistics.clear();
        var first=service.data(filter("KHB"),0,1);
        assertEquals(2,statistics.getQueryExecutionCount()); assertEquals(0,statistics.getEntityLoadCount());assertEquals(2,first.totalElements());assertEquals(2,first.totalPages());
        assertEquals("KHB",first.records().get(0).destination());assertEquals(120D,first.records().get(0).distance());assertEquals(5,first.records().get(0).total());assertNull(first.records().get(0).createdBy());
        var second=service.data(filter("KHB"),1,1);assertNotEquals(first.records().get(0).id(),second.records().get(0).id());
        assertEquals(2,service.data(filter("3A-0001"),0,20).totalElements());assertEquals(0,service.data(filter("%"),0,20).totalElements());
        assertEquals(1,service.data(new DestinationUserReportRepository.Filter("",day,day,"distance","asc"),0,20).totalElements());
    }
    @Test void excelPageAndAllExportKeepTheSameFiltersAndTypedValues() throws Exception {
        record("KHB",Status.PENDING,day);record("KHB2",Status.COMPLETED,day);record("Hidden",Status.DEDUCTED,day);
        var output=new java.io.ByteArrayOutputStream();service.export(filter("KHB"),0,1,"page",output);
        try(var book=new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(output.toByteArray()))) {assertEquals(1,book.getSheetAt(0).getLastRowNum());assertEquals(5D,book.getSheetAt(0).getRow(1).getCell(15).getNumericCellValue());}
        output.reset();service.export(filter("KHB"),0,1,"all",output);
        try(var book=new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(output.toByteArray()))) {assertEquals(2,book.getSheetAt(0).getLastRowNum());}
    }
    @Test void reportShowsCreatorNameWithoutLoadingUserEntities() throws Exception {
        var creator=new sv.timdev.entity.User();creator.setUsername("sambath");creator.setFirstName("Sun");creator.setLastName("Sambath");em.persist(creator);
        var d=record("KHB",Status.PENDING,day);d.setCreatedBy(creator);em.flush();em.clear();
        var statistics=em.getEntityManagerFactory().unwrap(org.hibernate.SessionFactory.class).getStatistics();statistics.clear();
        assertEquals("Sun Sambath",service.data(filter("KHB"),0,20).records().get(0).createdBy());assertEquals(0,statistics.getEntityLoadCount());
        var output=new java.io.ByteArrayOutputStream();service.export(filter("KHB"),0,20,"page",output);
        try(var book=new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(output.toByteArray()))) {var sheet=book.getSheetAt(0);assertEquals("Created by",sheet.getRow(0).getCell(18).getStringCellValue());assertEquals("Sun Sambath",sheet.getRow(1).getCell(18).getStringCellValue());}
    }
    @Test void rejectsInvalidSortPaginationAndReversedDates() {
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->service.data(filter(""),0,100000));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->service.data(new DestinationUserReportRepository.Filter("",null,null,"password","asc"),0,20));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->service.data(new DestinationUserReportRepository.Filter("",day,day.minusDays(1),"date","desc"),0,20));
    }
}
