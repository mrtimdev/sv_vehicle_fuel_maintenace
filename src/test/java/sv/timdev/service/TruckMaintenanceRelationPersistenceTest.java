package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.ContextConfiguration;
import sv.timdev.entity.*;
import sv.timdev.repository.TruckMaintenanceRepository;

@DataJpaTest(showSql=false,properties={
    "spring.datasource.url=jdbc:h2:mem:maintenance-relation;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE",
    "spring.datasource.driver-class-name=org.h2.Driver","spring.datasource.username=sa","spring.datasource.password=",
    "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
    "spring.jpa.hibernate.ddl-auto=create-drop","spring.docker.compose.enabled=false","logging.level.root=ERROR","debug=false"
})
@AutoConfigureTestDatabase(replace=AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes=TruckMaintenanceRelationPersistenceTest.Config.class)
class TruckMaintenanceRelationPersistenceTest {
    @Configuration @EntityScan(basePackageClasses=TruckMaintenance.class)
    @EnableJpaRepositories(basePackageClasses=TruckMaintenanceRepository.class)
    static class Config {}
    @Autowired jakarta.persistence.EntityManager em;
    @Autowired TruckMaintenanceRepository records;
    @Autowired sv.timdev.repository.TruckMaintenanceHistoryRepository histories;
    @Autowired sv.timdev.repository.TruckRepository trucks;
    @Autowired sv.timdev.repository.UserRepository users;
    @Autowired sv.timdev.repository.ApplicationSettingRepository applicationSettings;
    @Autowired sv.timdev.repository.CompanyTruckRepository companyTrucks;
    @Autowired sv.timdev.repository.CompanySmallTruckRepository companySmallTrucks;
    private TruckMaintenanceService historyService(){return new TruckMaintenanceService(records,trucks,org.mockito.Mockito.mock(org.springframework.context.ApplicationEventPublisher.class),users,histories,org.mockito.Mockito.mock(ApplicationSettingService.class));}
    @org.junit.jupiter.params.ParameterizedTest @org.junit.jupiter.params.provider.ValueSource(booleans={false,true})
    void garageArrivalPersistsOnlyOnTheSelectedCompanyRecord(boolean small){
        new sv.timdev.listener.AuditListener().init(org.mockito.Mockito.mock(AuditLogService.class));var truck=truck("COMPANY-GARAGE");var big=new CompanyTruck();big.setTruck(truck);big.setDate(LocalDate.now());big.setMeasurement(sv.timdev.dto.Measurement.MODERATE);companyTrucks.saveAndFlush(big);var little=new CompanySmallTruck();little.setTruck(truck);little.setDate(LocalDate.now());companySmallTrucks.saveAndFlush(little);
        var notifications=org.mockito.Mockito.mock(TruckMaintenanceGarageNotificationService.class);var arrival=java.time.LocalDateTime.of(2026,10,8,13,29);org.mockito.Mockito.when(notifications.notifyArrival(truck.getId())).thenReturn(new TruckMaintenanceGarageNotificationService.Notice(arrival,false));var service=new CompanyTruckGarageArrivalService(companyTrucks,companySmallTrucks,histories,records,notifications);
        if(small)service.notifySmallArrival(little.getId());else service.notifyBigArrival(big.getId());em.clear();assertEquals(small?null:arrival,companyTrucks.findById(big.getId()).orElseThrow().getGarageArrivedAt());assertEquals(small?arrival:null,companySmallTrucks.findById(little.getId()).orElseThrow().getGarageArrivedAt());
        if(small)service.notifySmallArrival(little.getId());else service.notifyBigArrival(big.getId());org.mockito.Mockito.verify(notifications,org.mockito.Mockito.times(1)).notifyArrival(truck.getId());
    }
    @Test void selectedFieldsPersistAndMatchDatabaseAcrossTrucksAndExcludeSelf(){
        var settings=new ApplicationSettingService(applicationSettings);
        var selected=java.util.EnumSet.of(sv.timdev.enums.TruckMaintenanceDuplicateField.REQUEST_DATE,sv.timdev.enums.TruckMaintenanceDuplicateField.DEPARTMENT,sv.timdev.enums.TruckMaintenanceDuplicateField.LAST_CHANGE_DATE);
        settings.updateSettings(false,false,false,false,selected,null);em.clear();assertEquals(selected,settings.getSetting().getDuplicateFields());
        var user=new User();user.setUsername("fields-admin");users.saveAndFlush(user);
        var firstTruck=truck("FIELDS-1");var secondTruck=truck("FIELDS-2");
        var service=new TruckMaintenanceService(records,trucks,org.mockito.Mockito.mock(org.springframework.context.ApplicationEventPublisher.class),users,histories,settings);
        var first=service.save(null,record(firstTruck),"fields-admin");records.flush();
        assertThrows(IllegalArgumentException.class,()->service.save(null,record(secondTruck),"fields-admin"));
        assertEquals(first.getId(),service.save(first.getId(),record(firstTruck),"fields-admin").getId());
        settings.updateSettings(false,false,false,false,java.util.EnumSet.of(sv.timdev.enums.TruckMaintenanceDuplicateField.REQUEST_DATE,sv.timdev.enums.TruckMaintenanceDuplicateField.TRUCK),null);
        assertNotNull(service.save(null,record(secondTruck),"fields-admin").getId());
        settings.updateSettings(false,false,false,false,java.util.Set.of(),null);assertTrue(settings.maintenanceDuplicateFields().isEmpty());
    }
    @Test void allSettingTogglesPersistOffAndOnWhenLoadedReadOnly(){
        var setting=new ApplicationSetting();setting.setAllowTruckMaintenanceStatus(true);setting.setRequireFuelCabinetSetup(true);setting.setRequireFuelShift(true);applicationSettings.saveAndFlush(setting);var service=new ApplicationSettingService(applicationSettings);em.unwrap(org.hibernate.Session.class).setReadOnly(setting,true);
        service.updateSettings(false,false,false,false,false,null);em.clear();var saved=service.getSetting();assertFalse(saved.isCheckTruckMaintenanceDuplicates());assertFalse(saved.isShowFatsAndOilMaintenance());assertFalse(saved.isAllowTruckMaintenanceStatus());assertFalse(saved.isRequireFuelCabinetSetup());assertFalse(saved.isRequireFuelShift());assertNotNull(saved.getUpdatedAt());
        em.unwrap(org.hibernate.Session.class).setReadOnly(saved,true);service.updateSettings(true,true,true,true,true,null);em.clear();saved=service.getSetting();assertTrue(saved.isCheckTruckMaintenanceDuplicates());assertTrue(saved.isShowFatsAndOilMaintenance());assertTrue(saved.isAllowTruckMaintenanceStatus());assertTrue(saved.isRequireFuelCabinetSetup());assertTrue(saved.isRequireFuelShift());
        var admin=new User();admin.setUsername("settings-admin");users.saveAndFlush(admin);org.springframework.test.util.ReflectionTestUtils.setField(service,"auditLogService",org.mockito.Mockito.mock(AuditLogService.class));
        em.unwrap(org.hibernate.Session.class).setReadOnly(saved,true);service.updateFuelCabinetSetupRequirement(false,admin);em.clear();assertFalse(service.getSetting().isRequireFuelCabinetSetup());assertTrue(service.getSetting().isRequireFuelShift());
        em.unwrap(org.hibernate.Session.class).setReadOnly(service.getSetting(),true);service.updateFuelShiftRequirement(false,admin);em.clear();assertFalse(service.getSetting().isRequireFuelShift());assertTrue(service.getSetting().isAllowTruckMaintenanceStatus());
    }
    @Test void maintenanceVisibilityPersistsEvenWhenSettingWasLoadedReadOnly(){
        var setting=new ApplicationSetting();setting.setRequireFuelShift(true);setting.setAllowTruckMaintenanceStatus(true);applicationSettings.saveAndFlush(setting);var service=new ApplicationSettingService(applicationSettings);assertTrue(service.showFatsAndOilMaintenance());
        em.unwrap(org.hibernate.Session.class).setReadOnly(setting,true);var saved=service.updateShowFatsAndOilMaintenance(false,null);em.clear();assertFalse(applicationSettings.findById(saved.getId()).orElseThrow().isShowFatsAndOilMaintenance());assertFalse(service.showFatsAndOilMaintenance());assertTrue(service.getSetting().isRequireFuelShift());assertTrue(service.getSetting().isAllowTruckMaintenanceStatus());
        var current=service.getSetting();em.unwrap(org.hibernate.Session.class).setReadOnly(current,true);service.updateTruckMaintenanceStatus(false,null);em.clear();assertFalse(service.getSetting().isAllowTruckMaintenanceStatus());assertFalse(service.showFatsAndOilMaintenance());
        applicationSettings.updateMaintenanceVisibility(saved.getId(),true,null,java.time.LocalDateTime.now());assertTrue(service.showFatsAndOilMaintenance());
    }
    @Test void garageArrivalPersistsAndIsNotResentUntilANewMaintenanceCycle(){
        var user=new User();user.setUsername("arrival-admin");users.saveAndFlush(user);var truck=truck("ARRIVAL-1");var service=historyService();var first=service.save(null,record(truck),"arrival-admin");var setting=new ApplicationSetting();setting.setAllowTruckMaintenanceStatus(true);applicationSettings.saveAndFlush(setting);
        var targets=org.mockito.Mockito.mock(sv.timdev.repository.TelegramSettingRepository.class);var target=new TelegramSetting();target.setNotificationType(sv.timdev.enums.TelegramNotificationType.TRUCK_MAINTENANCE);target.setChatId("1");target.setBotToken("test");org.mockito.Mockito.when(targets.findByIsActiveTrue()).thenReturn(java.util.List.of(target));var rest=org.mockito.Mockito.mock(org.springframework.web.client.RestTemplate.class);org.mockito.Mockito.when(rest.postForObject(org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.eq(java.util.Map.class))).thenReturn(java.util.Map.of("ok",true));
        var settings=new ApplicationSettingService(applicationSettings);var notifications=new TruckMaintenanceGarageNotificationService(settings,histories,targets,rest,records);var firstNotice=notifications.notifyArrival(truck.getId());em.clear();assertNotNull(histories.findByTruckMaintenanceId(first.getId()).orElseThrow().getGarageArrivedAt());
        var repeated=notifications.notifyArrival(truck.getId());assertEquals(firstNotice.arrivedAt().withNano(0),repeated.arrivedAt().withNano(0));org.mockito.Mockito.verify(rest,org.mockito.Mockito.times(1)).postForObject(org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.eq(java.util.Map.class));
        var gate=new TruckMaintenanceOperationGate(settings,histories,trucks,new sv.timdev.config.WebConfig().messageSource());assertTrue(gate.statuses(java.util.List.of(truck.getId())).get(truck.getId()).notified());
        service.changeStatus(first.getId(),sv.timdev.enums.TruckMaintenanceStatus.OPENED,"Finished",LocalDate.now(),"arrival-admin",false);var second=service.save(null,record(truck),"arrival-admin");assertNull(histories.findByTruckMaintenanceId(second.getId()).orElseThrow().getGarageArrivedAt());assertFalse(gate.statuses(java.util.List.of(truck.getId())).get(truck.getId()).notified());notifications.notifyArrival(truck.getId());org.mockito.Mockito.verify(rest,org.mockito.Mockito.times(2)).postForObject(org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.eq(java.util.Map.class));assertNotNull(histories.findByTruckMaintenanceId(first.getId()).orElseThrow().getGarageArrivedAt());
    }
    @Test void operationGateChecksBothCurrentTypesAndIgnoresInactiveHistory(){
        var user=new User();user.setUsername("gate-admin");users.saveAndFlush(user);var truck=truck("GATE-TRUCK");var service=historyService();var grease=service.save(null,record(truck),"gate-admin");var input=record(truck);input.setMaintenanceType(sv.timdev.enums.TruckMaintenanceType.ENGINE_OIL_CHANGE);var oil=service.save(null,input,"gate-admin");
        var settings=org.mockito.Mockito.mock(ApplicationSettingService.class);org.mockito.Mockito.when(settings.allowTruckMaintenanceStatus()).thenReturn(true);var gate=new TruckMaintenanceOperationGate(settings,histories,trucks,new sv.timdev.config.WebConfig().messageSource());
        assertTrue(gate.statuses(java.util.List.of(truck.getId())).get(truck.getId()).blocked());assertThrows(org.springframework.web.server.ResponseStatusException.class,()->gate.requireAvailable(truck.getId()));
        service.changeStatus(grease.getId(),sv.timdev.enums.TruckMaintenanceStatus.OPENED,"Done",LocalDate.now(),"gate-admin",false);assertTrue(gate.blockedForOperation(truck.getId()));assertEquals(2,gate.statuses(java.util.List.of(truck.getId())).get(truck.getId()).types().size());
        service.changeStatus(oil.getId(),sv.timdev.enums.TruckMaintenanceStatus.OPENED,"Done",LocalDate.now(),"gate-admin",false);assertFalse(gate.blockedForOperation(truck.getId()));
        var old=record(truck);old.setRequestDate(old.getRequestDate().minusDays(1));records.saveAndFlush(old);var history=new TruckMaintenanceHistory();history.setTruckMaintenance(old);history.setTruck(truck);history.setMaintenanceType(old.getMaintenanceType());history.setActive(false);histories.saveAndFlush(history);assertFalse(gate.statuses(java.util.List.of(truck.getId())).get(truck.getId()).blocked());assertFalse(gate.blockedForOperation(truck.getId()));
        org.mockito.Mockito.when(settings.allowTruckMaintenanceStatus()).thenReturn(false);assertTrue(gate.statuses(java.util.List.of(truck.getId())).isEmpty());assertFalse(gate.blockedForOperation(truck.getId()));
    }
    @Test void oneCurrentRecordPerTruckAndTypeAndOpeningReleasesItsSlot(){
        var user=new User();user.setUsername("history-admin");users.saveAndFlush(user);var truck=truck("HISTORY-1");var service=historyService();
        var first=service.save(null,record(truck),"history-admin");var next=record(truck);next.setRequestDate(first.getRequestDate().plusDays(1));assertThrows(IllegalArgumentException.class,()->service.save(null,next,"history-admin"));
        var oil=record(truck);oil.setMaintenanceType(sv.timdev.enums.TruckMaintenanceType.ENGINE_OIL_CHANGE);service.save(null,oil,"history-admin");assertEquals(2,histories.count());
        service.changeStatus(first.getId(),sv.timdev.enums.TruckMaintenanceStatus.OPENED,"Completed",LocalDate.now(),"history-admin",false);assertFalse(histories.findByTruckMaintenanceId(first.getId()).orElseThrow().isActive());
        var current=service.save(null,next,"history-admin");assertTrue(histories.findByTruckMaintenanceId(current.getId()).orElseThrow().isActive());assertEquals(3,histories.count());
        assertThrows(IllegalArgumentException.class,()->service.changeStatus(first.getId(),sv.timdev.enums.TruckMaintenanceStatus.CLOSED,"",null,"history-admin",true));assertEquals(sv.timdev.enums.TruckMaintenanceStatus.OPENED,first.getStatus());
        next.setRequestDate(next.getRequestDate().plusDays(1));service.save(current.getId(),next,"history-admin");assertEquals(3,histories.count());
    }
    @Test void deletingCurrentEntryRemovesItsHistoryAndFreesTheSlot(){
        var user=new User();user.setUsername("history-delete");users.saveAndFlush(user);var truck=truck("HISTORY-DELETE");var service=historyService();var first=service.save(null,record(truck),"history-delete");
        service.deleteSelected(java.util.List.of(first.getId()));records.flush();assertEquals(0,histories.count());assertEquals(0,records.count());service.save(null,record(truck),"history-delete");assertEquals(1,histories.count());
    }
    @Test void identicalDataCanBeEnteredAfterThePreviousRecordIsOpened(){
        var user=new User();user.setUsername("repeat-admin");users.saveAndFlush(user);var truck=truck("REPEAT-1");var service=historyService();var first=service.save(null,record(truck),"repeat-admin");
        service.changeStatus(first.getId(),sv.timdev.enums.TruckMaintenanceStatus.OPENED,"Finished",LocalDate.now(),"repeat-admin",false);
        var second=service.save(null,record(truck),"repeat-admin");records.flush();assertNotEquals(first.getId(),second.getId());assertEquals(first.getDuplicateKey(),second.getDuplicateKey());assertEquals(2,records.count());assertFalse(histories.findByTruckMaintenanceId(first.getId()).orElseThrow().isActive());assertTrue(histories.findByTruckMaintenanceId(second.getId()).orElseThrow().isActive());assertThrows(IllegalArgumentException.class,()->service.save(null,record(truck),"repeat-admin"));
    }
    @Test @org.junit.jupiter.api.condition.EnabledIfSystemProperty(named="maintenance.repeat.template",matches=".+")
    void attachedTemplateCanBeReimportedAfterOpeningButNotWhileActive() throws Exception {
        var user=new User();user.setUsername("attached-admin");users.saveAndFlush(user);truck("3H-0300");var service=historyService();var path=java.nio.file.Path.of(System.getProperty("maintenance.repeat.template"));
        try(var input=java.nio.file.Files.newInputStream(path)){assertEquals(1,service.importWorkbookWithResult(input,"attached-admin").inserted());}
        var first=records.findAll().get(0);assertEquals(sv.timdev.enums.TruckMaintenanceType.ENGINE_OIL_CHANGE,first.getMaintenanceType());service.changeStatus(first.getId(),sv.timdev.enums.TruckMaintenanceStatus.OPENED,"Finished",LocalDate.now(),"attached-admin",false);
        try(var input=java.nio.file.Files.newInputStream(path)){assertEquals(1,service.importWorkbookWithResult(input,"attached-admin").inserted());}
        records.flush();assertEquals(2,records.count());assertEquals(2,histories.count());assertFalse(histories.findByTruckMaintenanceId(first.getId()).orElseThrow().isActive());
        try(var input=java.nio.file.Files.newInputStream(path)){var error=assertThrows(IllegalArgumentException.class,()->service.importWorkbookWithResult(input,"attached-admin"));assertTrue(error.getMessage().contains("Row 2"));assertTrue(error.getMessage().contains("active ENGINE OIL CHANGE"));}
        assertEquals(2,records.count());assertEquals(2,histories.count());
    }
    @Test void databaseBlocksTwoActiveHistoriesForSameTruckAndType(){
        var truck=truck("HISTORY-UNIQUE");var first=record(truck);records.saveAndFlush(first);var second=record(truck);second.setRequestDate(first.getRequestDate().plusDays(1));records.saveAndFlush(second);
        var h1=new TruckMaintenanceHistory();h1.setTruckMaintenance(first);h1.setTruck(truck);h1.setMaintenanceType(first.getMaintenanceType());histories.saveAndFlush(h1);
        var h2=new TruckMaintenanceHistory();h2.setTruckMaintenance(second);h2.setTruck(truck);h2.setMaintenanceType(second.getMaintenanceType());assertThrows(org.springframework.dao.DataIntegrityViolationException.class,()->histories.saveAndFlush(h2));
    }
    @Test void importWithTwoSameTruckTypeEntriesSavesNothing() throws Exception {
        var truck=truck("HISTORY-IMPORT");var first=record(truck);var second=record(truck);second.setRequestDate(first.getRequestDate().plusDays(1));var workbook=new TruckMaintenanceExcelService().export(java.util.List.of(first,second));
        assertThrows(IllegalArgumentException.class,()->historyService().importWorkbookWithResult(new java.io.ByteArrayInputStream(workbook)));assertEquals(0,records.count());assertEquals(0,histories.count());
    }

    @Test void relationPersistsAndPlateChangesComeFromTruckAndSearchUsesRelation() {
        var truck=truck("REL-001");
        var record=record(truck);records.saveAndFlush(record);Long id=record.getId();em.clear();
        var loaded=records.findById(id).orElseThrow();assertEquals(truck.getId(),loaded.getTruck().getId());
        em.createNativeQuery("UPDATE trucks SET license_plate='REL-002' WHERE id=:id").setParameter("id",truck.getId()).executeUpdate();em.clear();
        assertEquals("REL-002",records.findById(id).orElseThrow().getTruck().getLicensePlate());
        assertEquals(1,records.findAll((r,q,c)->c.equal(r.get("truck").get("licensePlate"),"REL-002")).size());
        Number plateColumns=(Number)em.createNativeQuery("SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_NAME='TRUCK_MAINTENANCE' AND COLUMN_NAME='LICENSE_PLATE'").getSingleResult();
        assertEquals(0,plateColumns.intValue());
    }

    @Test void openingUserPersistsAsForeignKeyAndReflectsUpdatedProfile(){
        var user=new User();user.setUsername("opening-actor");user.setFirstName("Original");user.setLastName("Name");em.persist(user);
        var maintenance=record(truck("REL-ACTOR"));maintenance.setOpenedBy(user);maintenance.setCreatedBy(user);records.saveAndFlush(maintenance);var createdAt=maintenance.getCreatedAt();assertNotNull(createdAt);var id=maintenance.getId();em.clear();
        assertEquals(user.getId(),records.findById(id).orElseThrow().getOpenedBy().getId());
        var loaded=records.findById(id).orElseThrow();assertEquals(user.getId(),loaded.getCreatedBy().getId());loaded.setCreatedBy(null);loaded.setCreatedAt(java.time.LocalDateTime.MIN);records.saveAndFlush(loaded);em.clear();assertEquals(user.getId(),records.findById(id).orElseThrow().getCreatedBy().getId());assertEquals(createdAt.withNano(0),records.findById(id).orElseThrow().getCreatedAt().withNano(0));
        em.createNativeQuery("UPDATE users SET first_name='Updated' WHERE id=:id").setParameter("id",user.getId()).executeUpdate();em.clear();assertEquals("Updated Name",records.findById(id).orElseThrow().getOpenedBy().fullName());
        Number stringColumns=(Number)em.createNativeQuery("SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_NAME='TRUCK_MAINTENANCE' AND COLUMN_NAME='OPENED_BY'").getSingleResult();assertEquals(0,stringColumns.intValue());
    }
    @Test void deletingReferencedTruckIsBlockedByForeignKey() {
        var truck=truck("REL-DELETE");records.saveAndFlush(record(truck));
        assertThrows(jakarta.persistence.PersistenceException.class,()->em.createNativeQuery("DELETE FROM trucks WHERE id=:id").setParameter("id",truck.getId()).executeUpdate());
    }

    @Test void truckModelAndYearAreNullableAndPersistWhenSelected() {
        var truck=truck("REL-MODEL");assertNull(truck.getModel());assertNull(truck.getYear());
        var model=new TruckModel();model.setName("MODEL-TEST");em.persist(model);em.flush();
        em.createNativeQuery("UPDATE trucks SET model_id=:model,vehicle_year=1999 WHERE id=:id").setParameter("model",model.getId()).setParameter("id",truck.getId()).executeUpdate();em.clear();
        var loaded=em.find(Truck.class,truck.getId());assertEquals(model.getId(),loaded.getModel().getId());assertEquals(1999,loaded.getYear());
    }
    @Test void historicalRecordsMayShareBusinessData() {
        var truck=truck("REL-DUPLICATE");var first=record(truck);records.saveAndFlush(first);
        var duplicate=record(truck);duplicate.setModel("Different model");duplicate.setYear(2001);duplicate.setStatus(sv.timdev.enums.TruckMaintenanceStatus.OPENED);
        records.saveAndFlush(duplicate);assertEquals(first.getDuplicateKey(),duplicate.getDuplicateKey());assertEquals(2,records.count());
    }
    @Test void ajaxFiltersCombineTypeDepartmentModelDatesAndStatus() {
        var truck=truck("REL-FILTER");
        var first=record(truck);first.setModel("HYUNDAI");first.setDepartment("Department A");records.saveAndFlush(first);
        var second=record(truck);second.setModel("HINO");second.setDepartment("Department B");second.setRequestDate(first.getRequestDate().plusDays(1));second.setMaintenanceType(sv.timdev.enums.TruckMaintenanceType.ENGINE_OIL_CHANGE);second.setStatus(sv.timdev.enums.TruckMaintenanceStatus.OPENED);records.saveAndFlush(second);
        var third=record(truck);third.setModel("HYUNDAI");third.setDepartment("Department A");third.setRequestDate(first.getRequestDate().plusDays(2));records.saveAndFlush(third);
        var controller=new sv.timdev.controller.TruckMaintenanceController(records,org.mockito.Mockito.mock(TruckMaintenanceService.class),org.mockito.Mockito.mock(sv.timdev.repository.TruckRepository.class),new TruckMaintenanceExcelService());
        var filter=new sv.timdev.dto.TruckMaintenanceFilter();filter.setQ("REL-FILTER");filter.setModel("hyundai");filter.setDepartment("Department A");filter.setType(sv.timdev.enums.TruckMaintenanceType.GREASING);filter.setStatus(sv.timdev.enums.TruckMaintenanceStatus.CLOSED);filter.setStartDate(first.getRequestDate().plusDays(1));filter.setEndDate(first.getRequestDate().plusDays(3));filter.setSize("all");
        var model=new org.springframework.ui.ExtendedModelMap();var auth=new org.springframework.security.authentication.UsernamePasswordAuthenticationToken("admin","",java.util.List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_ADMIN")));
        controller.ajax(filter,false,false,model,auth);var result=(org.springframework.data.domain.Page<?>)model.get("records");assertEquals(1,result.getTotalElements());assertEquals(third.getId(),((TruckMaintenance)result.getContent().get(0)).getId());assertTrue(result.getPageable().isUnpaged());
        var openedFilter=new sv.timdev.dto.TruckMaintenanceFilter();openedFilter.setStatus(sv.timdev.enums.TruckMaintenanceStatus.CLOSED);openedFilter.setSize("all");controller.ajax(openedFilter,false,true,model,auth);var openedResult=(org.springframework.data.domain.Page<?>)model.get("records");assertEquals(1,openedResult.getTotalElements());assertEquals(second.getId(),((TruckMaintenance)openedResult.getContent().get(0)).getId());
    }
    private Truck truck(String plate) {
        // Seed the truck catalog without invoking unrelated audit-service infrastructure.
        em.createNativeQuery("INSERT INTO trucks(license_plate) VALUES (:plate)").setParameter("plate",plate).executeUpdate();
        Long id=((Number)em.createNativeQuery("SELECT id FROM trucks WHERE license_plate=:plate").setParameter("plate",plate).getSingleResult()).longValue();
        return em.find(Truck.class,id);
    }
    private TruckMaintenance record(Truck truck) {
        var r=new TruckMaintenance();r.setTruck(truck);r.setRequestDate(LocalDate.of(2026,10,7));
        r.setIntervalKm(new BigDecimal("4000"));r.setCurrentKm(BigDecimal.ZERO);r.setLastChangeKm(BigDecimal.ZERO);r.setNextRange(new BigDecimal("4000"));return r;
    }
}
