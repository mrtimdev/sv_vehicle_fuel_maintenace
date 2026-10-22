package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.*;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.*;
import org.springframework.transaction.annotation.*;
import sv.timdev.dto.FuelShiftRequest;
import sv.timdev.entity.*;
import sv.timdev.enums.*;
import sv.timdev.repository.*;

@DataJpaTest(showSql=false, properties={
    "spring.datasource.url=jdbc:h2:mem:fuel-shifts;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE",
    "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=",
    "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
    "spring.jpa.hibernate.ddl-auto=create-drop", "spring.docker.compose.enabled=false", "logging.level.root=WARN"})
@AutoConfigureTestDatabase(replace=AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes=FuelShiftPersistenceTest.Config.class)
@ActiveProfiles("fuel-shift-test")
class FuelShiftPersistenceTest {
    @Configuration @Profile("fuel-shift-test") @EntityScan(basePackageClasses=FuelShift.class)
    @EnableJpaRepositories(basePackageClasses=FuelShiftRepository.class)
    @Import({FuelShiftService.class,ApplicationSettingService.class,FuelShiftPhotoService.class,FuelShiftSetupService.class,FuelCabinetService.class})
    static class Config {
        @Bean ObjectMapper mapper() { return new ObjectMapper(); }
        @Bean org.springframework.context.MessageSource messageSource() { return new sv.timdev.config.WebConfig().messageSource(); }
    }
    @Autowired FuelShiftService service;
    @Autowired CompanyTruckRepository companyTrucks;
    @Autowired CompanySmallTruckRepository smallTrucks;
    @Autowired TruckRepository trucks;
    @Autowired FuelShiftRepository shifts;
    @Autowired FuelShiftStationRepository stations;
    @Autowired UserRepository users;
    @Autowired ApplicationSettingRepository settings;
    @Autowired EntityManager entityManager;
    @MockBean AuditLogService audit;
    @MockBean DeliveryOrderAttachmentStorage storage;
    @Autowired FuelShiftCabinetLeaseRepository leases;
    @Autowired FuelShiftSetupService setupService;
    @Autowired FuelCabinetRepository cabinetRepository;
    @Autowired FuelCabinetService cabinetService;

    private User operator;
    @BeforeEach void setup() {
        new sv.timdev.listener.AuditListener().init(audit);
        if (!stations.existsById(1L)) stations.saveAndFlush(new FuelShiftStation());
        for(int i=1;i<=2;i++) if(!leases.existsById(i)){var lease=new FuelShiftCabinetLease();lease.setCabinetNo(i);leases.saveAndFlush(lease);}
        for(int i=1;i<=2;i++) if(!cabinetRepository.existsById(i)){var cabinet=new FuelCabinet();cabinet.setId(i);cabinet.setName("Cabinet "+i);cabinetRepository.saveAndFlush(cabinet);}
        operator=user(RoleType.USER);
    }
    private User user(RoleType role) {
        User user=new User(); user.setUsername("fuel-"+UUID.randomUUID()); user.setRole(role);user.setFuelCabinetNos(Set.of(1,2));user.setFuelShiftSetupConfirmed(true);
        if(role==RoleType.ADMIN || role==RoleType.MANAGER) {
            var permission=new Permission();permission.setName("FUEL_SHIFT_MANAGE");entityManager.persist(permission);user.setPermissions(Set.of(permission));
        }
        return users.saveAndFlush(user);
    }
    private FuelShiftRequest request(String... values) {
        var form=new FuelShiftRequest(); form.setReadings(Arrays.stream(values).map(BigDecimal::new).toList()); return form;
    }
    private FuelShift open() { return service.open(request("100000","200000","300000","400000"),operator); }
    private void close(FuelShift shift) { service.close(shift.getId(),request("100350","200220","300410","400120"),operator); }
    @Test void inheritedCabinetsDoNotGrantPageShiftOrHistoryAccessUntilAdminSavesSetup() throws Exception {
        operator.setFuelShiftSetupConfirmed(false);users.saveAndFlush(operator);
        ApplicationSetting setting=new ApplicationSetting();setting.setRequireFuelCabinetSetup(true);settings.saveAndFlush(setting);
        var stale=new User();stale.setId(operator.getId());stale.setRole(RoleType.USER);stale.setUsername(operator.getUsername());stale.setFuelCabinetNos(Set.of(1,2));stale.setFuelShiftSetupConfirmed(true);
        var registry=org.mockito.Mockito.mock(org.springframework.web.servlet.config.annotation.InterceptorRegistry.class);
        var registration=org.mockito.Mockito.mock(org.springframework.web.servlet.config.annotation.InterceptorRegistration.class);
        var capture=org.mockito.ArgumentCaptor.forClass(org.springframework.web.servlet.HandlerInterceptor.class);
        org.mockito.Mockito.when(registry.addInterceptor(capture.capture())).thenReturn(registration);
        new sv.timdev.config.FuelShiftAccessConfig(service,settingService).addInterceptors(registry);
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(new sv.timdev.dto.CustomUserDetails(stale),"",List.of()));
        try {
            assertTrue(service.assignedCabinets(stale).isEmpty());
            assertTrue(sv.timdev.dto.FuelShiftUserSelection.from(operator).cabinetNos().isEmpty());
            assertFalse(service.canViewHistory(stale));
            assertThrows(IllegalArgumentException.class,()->service.open(request("1","2","3","4"),stale));
            assertThrows(IllegalArgumentException.class,()->service.operationShift(stale));
            assertThrows(AccessDeniedException.class,()->service.history(stale,0));
            for(String route:List.of("/company-trucks/user-record","/company-small-trucks/user-record")) {
                var req=new org.springframework.mock.web.MockHttpServletRequest();req.setRequestURI(route);
                var res=new org.springframework.mock.web.MockHttpServletResponse();
                assertFalse(capture.getValue().preHandle(req,res,new Object()));
                assertTrue(res.getRedirectedUrl().startsWith("/fuel-shifts?setupRequired=true"));
            }
            setupService.update(operator.getId(),List.of(2),false,user(RoleType.ADMIN));entityManager.flush();entityManager.clear();
            assertEquals(List.of(2),service.assignedCabinets(stale));assertTrue(service.canViewHistory(stale));
            assertTrue(users.findById(operator.getId()).orElseThrow().isFuelShiftSetupConfirmed());
            assertEquals(List.of(2),service.open(request("10","20"),stale).getCabinetNos());
        } finally {org.springframework.security.core.context.SecurityContextHolder.clearContext();}
    }
    @Test void unconfirmedLegacyOperatorCannotViewOrCloseOldShiftButAdminCanReviewIt() {
        var shift=open();operator.setFuelShiftSetupConfirmed(false);users.saveAndFlush(operator);
        assertThrows(AccessDeniedException.class,()->service.details(shift.getId(),operator));
        assertThrows(AccessDeniedException.class,()->close(shift));
        assertEquals(shift.getId(),service.details(shift.getId(),user(RoleType.ADMIN)).getId());
    }
    @Test void initializerRestoresConfirmationOnlyFromExplicitSetupAudit() {
        operator.setFuelShiftSetupConfirmed(false);users.saveAndFlush(operator);
        var inherited=user(RoleType.USER);inherited.setFuelShiftSetupConfirmed(false);users.saveAndFlush(inherited);
        jdbc.update("INSERT INTO audit_logs (action,entity_name,entity_id,performed_by,timestamp) VALUES ('UPDATE','UserFuelShiftSetup',?,'admin',CURRENT_TIMESTAMP)",operator.getId());
        new sv.timdev.config.FuelShiftInitializer(stations,leases,shifts,jdbc,transactions,cabinetRepository).run(new org.springframework.boot.DefaultApplicationArguments(new String[0]));
        entityManager.flush();entityManager.clear();
        assertEquals(List.of(1,2),service.assignedCabinets(operator));assertTrue(service.assignedCabinets(inherited).isEmpty());
    }
    @Test void openingUsesSavedCabinetSetupAndRejectsUnassignedAccountsOrForgedCabinets() {
        var admin=user(RoleType.ADMIN);
        var stale=new User();stale.setId(operator.getId());stale.setUsername(operator.getUsername());stale.setRole(RoleType.USER);stale.setFuelCabinetNos(Set.of(1,2));
        setupService.update(operator.getId(),List.of(),false,admin);
        var forged=request("1","2","3","4");forged.setCabinetNos(List.of(1,2));
        assertThrows(IllegalArgumentException.class,()->service.open(forged,stale));
        setupService.update(admin.getId(),List.of(),false,admin);
        assertThrows(IllegalArgumentException.class,()->service.open(forged,admin));
        assertTrue(service.activeShifts().isEmpty());
        setupService.update(operator.getId(),List.of(2),false,admin);
        var form=request("10","20");form.setCabinetNos(List.of(1));
        assertThrows(IllegalArgumentException.class,()->service.open(form,stale));
        form.setCabinetNos(List.of(2));
        assertEquals(List.of(2),service.open(form,stale).getCabinetNos());
    }
    @Test void acceptanceCalculationAndVerifiedShiftCarryForward() {
        FuelShift first=open(); close(first);
        assertEquals(0,new BigDecimal("570").compareTo(first.getCabinet1Total()));
        assertEquals(0,new BigDecimal("530").compareTo(first.getCabinet2Total()));
        assertEquals(0,new BigDecimal("1100").compareTo(first.getGrandTotal()));
        service.verify(first.getId(),user(RoleType.ADMIN));
        entityManager.flush(); entityManager.clear();
        var next=service.open(request("100350","200220","300410","400120"),operator);
        assertEquals(first.getShiftNo(),next.getPreviousShiftNo());
        assertEquals(0,next.getMeters().get(0).getStartReading().compareTo(new BigDecimal("100350")));
        assertEquals(0,next.getMeters().get(3).getCarriedReading().compareTo(new BigDecimal("400120")));
        assertTrue(next.getShiftNo().matches("FS-\\d{8}-\\d{3,}"));
    }
    @Test void repeatedOpenAndCloseAreRejected() {
        FuelShift shift=open();
        assertThrows(IllegalArgumentException.class,this::open);
        close(shift);
        assertThrows(IllegalArgumentException.class,()->close(shift));
    }
    @Test void operatorCannotOverrideOrCloseAnotherOperatorsShift() {
        FuelShift shift=open();
        User other=user(RoleType.USER);
        assertThrows(AccessDeniedException.class,()->service.close(shift.getId(),request("100350","200220","300410","400120"),other));
        close(shift);
        assertThrows(AccessDeniedException.class,()->service.open(request("0","200220","300410","400120"),operator));
    }
    @Test void supervisorOverrideRequiresReasonAndRetainsOriginalValues() {
        FuelShift first=open(); close(first); User admin=user(RoleType.ADMIN);
        var form=request("100351","200220","300410","400120");
        assertThrows(IllegalArgumentException.class,()->service.open(form,admin));
        form.setOverrideReason("Meter maintenance correction");
        FuelShift next=service.open(form,admin);
        assertEquals(0,next.getMeters().get(0).getCarriedReading().compareTo(new BigDecimal("100350")));
        assertEquals(0,next.getMeters().get(0).getStartReading().compareTo(new BigDecimal("100351")));
        org.mockito.Mockito.verify(audit).log(org.mockito.ArgumentMatchers.eq("OVERRIDE"),org.mockito.ArgumentMatchers.eq("FuelShift"),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.eq(admin.getUsername()),org.mockito.ArgumentMatchers.isNull(),org.mockito.ArgumentMatchers.isNull(),org.mockito.ArgumentMatchers.eq("Meter maintenance correction"));
    }
    @Test void gateIsOptionalAndChecksOperatorWhenEnabled() {
        assertNull(service.operationShift(operator));
        ApplicationSetting setting=new ApplicationSetting(); setting.setRequireFuelShift(true); settings.saveAndFlush(setting);
        assertThrows(IllegalArgumentException.class,()->service.operationShift(operator));
        FuelShift active=open();
        assertEquals(active.getId(),service.operationShift(operator).getId());
        assertThrows(IllegalArgumentException.class,()->service.operationShift(user(RoleType.USER)));
        assertEquals(active.getId(),service.operationShift(user(RoleType.MANAGER)).getId());
    }
    @Test void invalidReadingsDoNotAllowClose() {
        FuelShift shift=open();
        assertThrows(IllegalArgumentException.class,()->service.close(shift.getId(),request("99999","200220","300410","400120"),operator));
        assertEquals(FuelShiftStatus.OPEN,shift.getStatus());
        assertThrows(IllegalArgumentException.class,()->service.close(shift.getId(),request("100350","200220"),operator));
        assertThrows(IllegalArgumentException.class,()->service.close(shift.getId(),request("100350.0001","200220","300410","400120"),operator));
    }
    @Test @Transactional(propagation=Propagation.NOT_SUPPORTED)
    void twoConcurrentOpensCreateOnlyOneActiveShift() throws Exception {
        var executor=Executors.newFixedThreadPool(2); var latch=new CountDownLatch(1);
        try {
            Callable<Boolean> task=()-> { latch.await(); try { open(); return true; } catch(IllegalArgumentException expected) { return false; } };
            Future<Boolean> a=executor.submit(task), b=executor.submit(task); latch.countDown();
            assertNotEquals(a.get(20,TimeUnit.SECONDS),b.get(20,TimeUnit.SECONDS));
            assertEquals(1,shifts.findAll().stream().filter(s->s.getStatus()==FuelShiftStatus.OPEN).count());
        } finally { executor.shutdownNow(); leases.deleteAll();shifts.deleteAll(); }
    }
    @Test @Transactional(propagation=Propagation.NOT_SUPPORTED)
    void failedCloseRollsBackAllMeterChanges() {
        FuelShift opened=open();
        try {
            assertThrows(IllegalArgumentException.class,()->service.close(opened.getId(),request("100350","200220","300410","399999"),operator));
            FuelShift unchanged=service.details(opened.getId(),operator);
            assertEquals(FuelShiftStatus.OPEN,unchanged.getStatus());
            assertNull(unchanged.getClosedAt()); assertNull(unchanged.getGrandTotal());
            assertTrue(unchanged.getMeters().stream().allMatch(m -> m.getCurrentReading()==null && m.getUsage()==null));
        } finally { leases.deleteAll();shifts.deleteAll(); }
    }
    @Test @Transactional(propagation=Propagation.NOT_SUPPORTED)
    void twoConcurrentClosesOnlyOneSucceeds() throws Exception {
        FuelShift opened=open(); var executor=Executors.newFixedThreadPool(2);var latch=new CountDownLatch(1);
        try {
            Callable<Boolean> task=()-> { latch.await(); try { close(opened); return true; } catch(IllegalArgumentException expected) { return false; } };
            var a=executor.submit(task);var b=executor.submit(task);latch.countDown();
            assertNotEquals(a.get(20,TimeUnit.SECONDS),b.get(20,TimeUnit.SECONDS));
            assertEquals(FuelShiftStatus.CLOSED,shifts.findById(opened.getId()).orElseThrow().getStatus());
        } finally { executor.shutdownNow();leases.deleteAll();shifts.deleteAll(); }
    }

    @Test void bothFuelRecordTypesRetainTheirShiftLinkAfterClose() {
        FuelShift shift=open();
        Truck truck=new Truck();truck.setLicensePlate("SHIFT-"+UUID.randomUUID());trucks.saveAndFlush(truck);
        CompanyTruck big=new CompanyTruck();big.setTruck(truck);big.setDate(java.time.LocalDate.now());big.setMeasurement(sv.timdev.dto.Measurement.MILD);
        CompanySmallTruck small=new CompanySmallTruck();small.setTruck(truck);small.setDate(java.time.LocalDate.now());
        big.setFuelShift(service.operationShift(operator));small.setFuelShift(service.operationShift(operator));
        companyTrucks.saveAndFlush(big);smallTrucks.saveAndFlush(small);
        Long bigId=big.getId(),smallId=small.getId();
        CompanyTruck unrelated=new CompanyTruck();unrelated.setTruck(truck);unrelated.setDate(java.time.LocalDate.now());unrelated.setMeasurement(sv.timdev.dto.Measurement.MILD);
        companyTrucks.saveAndFlush(unrelated);
        entityManager.flush();entityManager.clear();
        assertEquals(List.of(bigId),companyTrucks.findByFuelShift_IdOrderByIdAsc(shift.getId()).stream().map(CompanyTruck::getId).toList());
        assertEquals(List.of(smallId),smallTrucks.findByFuelShift_IdOrderByIdAsc(shift.getId()).stream().map(CompanySmallTruck::getId).toList());
        assertTrue(companyTrucks.findByFuelShift_IdOrderByIdAsc(-1L).isEmpty());
        assertTrue(smallTrucks.findByFuelShift_IdOrderByIdAsc(-1L).isEmpty());
        close(shift);service.delete(shift.getId(),user(RoleType.ADMIN));entityManager.flush();entityManager.clear();
        assertTrue(companyTrucks.findById(bigId).orElseThrow().getFuelShift().isDeleted());
        assertTrue(smallTrucks.findById(smallId).orElseThrow().getFuelShift().isDeleted());
        assertEquals(shift.getId(),companyTrucks.findById(bigId).orElseThrow().getFuelShift().getId());
        assertEquals(FuelShiftStatus.CLOSED,smallTrucks.findById(smallId).orElseThrow().getFuelShift().getStatus());
    }

    @Autowired ApplicationSettingService settingService;
    @Test void cabinetSetupSettingPersistsAndPreventsDirectDeductionsUntilAssignment() {
        var admin=user(RoleType.ADMIN);
        setupService.update(operator.getId(),List.of(),false,admin);
        settingService.updateFuelCabinetSetupRequirement(true,admin);
        entityManager.flush();entityManager.clear();
        assertTrue(settingService.getSetting().isRequireFuelCabinetSetup());
        assertFalse(settingService.getSetting().isRequireFuelShift());
        assertTrue(service.cabinetSetupRequired(operator));
        assertFalse(service.cabinetSetupRequired(admin));
        assertNull(service.operationShift(admin));
        assertThrows(IllegalArgumentException.class,()->service.operationShift(operator));
        setupService.update(operator.getId(),List.of(1),false,admin);
        assertFalse(service.cabinetSetupRequired(operator));
        assertNull(service.operationShift(operator));
        setupService.update(operator.getId(),List.of(),false,admin);
        settingService.updateFuelCabinetSetupRequirement(false,admin);
        assertNull(service.operationShift(operator));
    }
    @Test void explicitManagementPermissionCanDeleteAndDeletionRetainsHistory() {
        var shift=open();var admin=user(RoleType.ADMIN);
        assertThrows(AccessDeniedException.class,()->service.delete(shift.getId(),operator));
        var ungrantedAdmin=user(RoleType.ADMIN);ungrantedAdmin.setPermissions(Set.of());
        assertThrows(AccessDeniedException.class,()->service.delete(shift.getId(),ungrantedAdmin));
        service.delete(shift.getId(),admin);entityManager.flush();entityManager.clear();
        assertTrue(service.activeForUser(operator).isEmpty());assertTrue(service.activeShifts().isEmpty());assertTrue(service.active().isEmpty());
        assertTrue(service.report(null,null,null,null,0,20).isEmpty());
        assertTrue(service.history(operator,0).isEmpty());assertTrue(service.history(admin,0).isEmpty());
        var retained=service.details(shift.getId(),operator);
        assertTrue(retained.isDeleted());assertEquals(admin.getUsername(),retained.getDeletedBy());assertEquals(4,retained.getMeters().size());
        assertThrows(IllegalArgumentException.class,()->close(retained));
        assertThrows(IllegalArgumentException.class,()->service.verify(shift.getId(),admin));
        assertThrows(IllegalArgumentException.class,()->service.delete(shift.getId(),admin));
        assertNotEquals(shift.getId(),open().getId());
        org.mockito.Mockito.verify(audit).log(org.mockito.ArgumentMatchers.eq("DELETE"),org.mockito.ArgumentMatchers.eq("FuelShift"),org.mockito.ArgumentMatchers.eq(shift.getId()),org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.contains("deletedAt"),org.mockito.ArgumentMatchers.eq(admin.getUsername()),org.mockito.ArgumentMatchers.isNull(),org.mockito.ArgumentMatchers.isNull(),org.mockito.ArgumentMatchers.anyString());
    }
    @Test void deletingClosedShiftPreservesMeterCarryForwardAndDoesNotReleaseNewShift() {
        var first=open();close(first);var admin=user(RoleType.ADMIN);
        var second=service.open(request("100350","200220","300410","400120"),operator);
        service.delete(first.getId(),admin);entityManager.flush();entityManager.clear();
        assertEquals(second.getId(),leases.findById(1).orElseThrow().getActiveShift().getId());
        assertEquals(first.getShiftNo(),service.openingMeters(operator).get(0).previousShiftNo());
        assertEquals(new BigDecimal("100350.000"),service.openingMeters(operator).get(0).reading());
        assertEquals(List.of(second.getId()),service.report(null,null,null,null,0,20).stream().map(FuelShift::getId).toList());
    }

    @AfterEach void resetLocale() { org.springframework.context.i18n.LocaleContextHolder.resetLocaleContext(); }
    @Test void backendValidationUsesSelectedKhmerLocaleWithMeterIdentity() {
        org.springframework.context.i18n.LocaleContextHolder.setLocale(Locale.forLanguageTag("km"));
        FuelShift shift=open();
        var exception=assertThrows(IllegalArgumentException.class,()->service.close(shift.getId(),request("100350","199999","300410","400120"),operator));
        assertTrue(exception.getMessage().contains("ទូប្រេងទី 1"));
        assertTrue(exception.getMessage().contains("កុងទ័រមេកានិចទី 2"));
        assertFalse(exception.getMessage().contains("current reading"));
    }

    @Test void operatorsSeeOnlyTheirOwnShiftReportsAndSupervisorsSeeAll() {
        FuelShift first=open();close(first);
        User other=user(RoleType.USER);
        FuelShift second=service.open(request("100350","200220","300410","400120"),other);
        service.close(second.getId(),request("100351","200221","300411","400121"),other);
        assertEquals(List.of(first.getId()),service.history(operator,0).getContent().stream().map(FuelShift::getId).toList());
        assertEquals(List.of(second.getId()),service.history(other,0).getContent().stream().map(FuelShift::getId).toList());
        assertEquals(2,service.history(user(RoleType.ADMIN),0).getTotalElements());
        assertThrows(AccessDeniedException.class,()->service.details(first.getId(),other));
    }

    @Test void separateCabinetsOperateTogetherAndCarryTheirOwnLatestReadings() {
        operator.setFuelCabinetNos(Set.of(1));users.saveAndFlush(operator);
        User other=user(RoleType.USER);other.setFuelCabinetNos(Set.of(2));users.saveAndFlush(other);
        FuelShift first=service.open(request("100","200"),operator);
        FuelShift second=service.open(request("300","400"),other);
        assertEquals(2,service.activeShifts().size());
        assertEquals(first.getId(),service.operationShift(operator).getId());
        assertEquals(second.getId(),service.operationShift(other).getId());
        User conflict=user(RoleType.USER);conflict.setFuelCabinetNos(Set.of(1));users.saveAndFlush(conflict);
        assertThrows(IllegalArgumentException.class,()->service.open(request("100","200"),conflict));
        service.close(second.getId(),request("310","420"),other);
        service.close(first.getId(),request("105","207"),operator);
        assertEquals(0,new BigDecimal("30").compareTo(second.getCabinet2Total()));
        assertEquals(BigDecimal.ZERO,second.getCabinet1Total());
        var admin=user(RoleType.ADMIN);var starts=service.openingMeters(admin);
        assertEquals(List.of(new BigDecimal("105.000"),new BigDecimal("207.000"),new BigDecimal("310.000"),new BigDecimal("420.000")),starts.stream().map(s -> s.reading()).toList());
        assertEquals(first.getShiftNo(),starts.get(0).previousShiftNo());
        assertEquals(second.getShiftNo(),starts.get(3).previousShiftNo());
        assertEquals(2,service.report(null,null,java.time.LocalDate.now(),java.time.LocalDate.now(),0,20).getTotalElements());
        assertEquals(List.of(second.getId()),service.report(other.getId(),FuelShiftStatus.CLOSED,null,null,0,20).stream().map(FuelShift::getId).toList());
        assertEquals(0,service.report(null,FuelShiftStatus.OPEN,null,null,0,20).getTotalElements());
    }
    @Test void adminSetupSupportsZeroCabinetsAndProtectsActiveAssignments() {
        var admin=user(RoleType.ADMIN);
        ApplicationSetting setting=new ApplicationSetting();setting.setRequireFuelShift(true);settings.saveAndFlush(setting);
        setupService.update(operator.getId(),null,true,admin);
        entityManager.flush();entityManager.clear();
        assertTrue(service.assignedCabinets(operator).isEmpty());
        assertTrue(service.photosAllowed(operator));
        assertNull(service.operationShift(operator));
        assertThrows(IllegalArgumentException.class,()->service.open(request("1","2"),operator));
        setupService.update(operator.getId(),List.of(2),false,admin);
        var form=request("1","2");form.setCabinetNos(List.of(1));
        assertThrows(IllegalArgumentException.class,()->service.open(form,operator));
        form.setCabinetNos(List.of(2));var shift=service.open(form,operator);
        assertEquals(List.of(2),shift.getCabinetNos());
        assertFalse(service.photosAllowed(operator));
        assertThrows(IllegalArgumentException.class,()->setupService.update(operator.getId(),List.of(),true,admin));
        service.close(shift.getId(),request("2","4"),operator);
        setupService.update(operator.getId(),List.of(1,2),true,admin);
        assertEquals(List.of(1,2),service.assignedCabinets(operator));
        assertThrows(IllegalArgumentException.class,()->setupService.update(operator.getId(),Arrays.asList(1,null),true,admin));
    }

    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Autowired org.springframework.transaction.PlatformTransactionManager transactions;
    @Autowired PermissionRepository permissions;
    @Test void initializationPreservesExistingShiftWithoutGrantingLegacyCabinetAccess() {
        var permission=new Permission();permission.setName("COMPANY_TRUCK_VIEW");permissions.saveAndFlush(permission);
        User legacy=user(RoleType.USER);legacy.setFuelShiftSetupConfirmed(false);legacy.setFuelCabinetNos(Set.of(1,2));legacy.getPermissions().add(permission);users.saveAndFlush(legacy);
        var active=open();
        var initializer=new sv.timdev.config.FuelShiftInitializer(stations,leases,shifts,jdbc,transactions,cabinetRepository);
        initializer.run(new org.springframework.boot.DefaultApplicationArguments(new String[0]));
        entityManager.flush();entityManager.clear();
        assertTrue(service.assignedCabinets(legacy).isEmpty());
        assertFalse(users.findById(legacy.getId()).orElseThrow().isFuelShiftSetupConfirmed());
        assertEquals(active.getId(),leases.findById(1).orElseThrow().getActiveShift().getId());
        assertEquals(active.getId(),leases.findById(2).orElseThrow().getActiveShift().getId());
        assertEquals(FuelShiftStatus.OPEN,shifts.findById(active.getId()).orElseThrow().getStatus());
        setupService.update(legacy.getId(),List.of(),false,user(RoleType.ADMIN));
        initializer.run(new org.springframework.boot.DefaultApplicationArguments(new String[0]));
        entityManager.flush();entityManager.clear();
        assertTrue(service.assignedCabinets(legacy).isEmpty());
    }

    @Test void namedCabinetsBeyondTwoWorkForAssignmentsReadingsAndTotals() {
        var admin=user(RoleType.ADMIN);
        var north=cabinetService.save(null,"North yard",null,false,admin);
        var south=cabinetService.save(null,"South yard",null,false,admin);
        assertTrue(north.getId()>2);assertNotEquals(north.getId(),south.getId());
        setupService.update(operator.getId(),List.of(1,north.getId(),south.getId()),true,admin);
        var shift=service.open(request("10","20","30","40","50","60"),operator);
        assertEquals(6,shift.getMeters().size());assertEquals("North yard",shift.cabinetName(north.getId()));
        service.close(shift.getId(),request("11","22","33","44","55","66"),operator);
        assertEquals(0,new BigDecimal("21").compareTo(shift.getGrandTotal()));
        assertEquals(0,new BigDecimal("7").compareTo(shift.cabinetTotal(north.getId())));
        assertEquals(0,new BigDecimal("11").compareTo(shift.cabinetTotal(south.getId())));
        cabinetService.save(north.getId(),"Renamed North",null,false,admin);
        entityManager.flush();entityManager.clear();
        var historical=service.details(shift.getId(),operator);
        assertEquals("North yard",historical.cabinetName(north.getId()));
        assertEquals("Renamed North",service.cabinetCatalog().get(north.getId()).getName());
        assertEquals(0,new BigDecimal("33").compareTo(service.openingMeters(operator).get(2).reading()));
        assertThrows(IllegalArgumentException.class,()->cabinetService.save(null,"renamed north",null,false,admin));
        assertThrows(IllegalArgumentException.class,()->cabinetService.save(null," ",null,false,admin));
    }
    private sv.timdev.dto.FuelShiftSetupRequest.Row assignment(User user,List<Integer> cabinets,boolean photos) {
        var row=new sv.timdev.dto.FuelShiftSetupRequest.Row();row.setUserId(user.getId());row.setCabinetNos(cabinets);row.setAllowPhotos(photos);return row;
    }
    @Test void bulkSetupValidatesEveryUserBeforeChangingAnyAssignment() {
        var admin=user(RoleType.ADMIN);var other=user(RoleType.USER);open();
        var request=new sv.timdev.dto.FuelShiftSetupRequest();
        request.setRows(List.of(assignment(other,List.of(),true),assignment(operator,List.of(2),false)));
        assertThrows(IllegalArgumentException.class,()->setupService.updateAll(request,admin));
        assertEquals(List.of(1,2),service.assignedCabinets(other));assertFalse(service.photosAllowed(other));
        request.setRows(List.of(assignment(other,List.of(),true),assignment(operator,List.of(1,2),true)));
        setupService.updateAll(request,admin);entityManager.flush();entityManager.clear();
        assertTrue(service.assignedCabinets(other).isEmpty());assertTrue(service.photosAllowed(other));assertTrue(service.photosAllowed(operator));
        request.setRows(List.of(assignment(other,List.of(99999),true)));
        assertThrows(IllegalArgumentException.class,()->setupService.updateAll(request,admin));
        request.setRows(List.of(assignment(other,List.of(1),true),assignment(other,List.of(2),true)));
        assertThrows(IllegalArgumentException.class,()->setupService.updateAll(request,admin));
    }

}
