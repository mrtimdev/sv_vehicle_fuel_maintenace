package sv.timdev.controller;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.*;
import java.time.LocalDate;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;
import sv.timdev.repository.TruckMaintenanceRepository;
import sv.timdev.service.TruckMaintenanceService;
import sv.timdev.enums.TruckMaintenanceStatus;
class TruckMaintenanceSecurityTest {
 @Configuration @EnableMethodSecurity static class Config {
  @Bean TruckMaintenanceRepository records(){var repository=mock(TruckMaintenanceRepository.class);when(repository.findAll(any(org.springframework.data.jpa.domain.Specification.class),any(org.springframework.data.domain.Pageable.class))).thenReturn(org.springframework.data.domain.Page.empty());return repository;}
  @Bean TruckMaintenanceService service(){return mock(TruckMaintenanceService.class);}
  @Bean TruckMaintenanceController controller(){return new TruckMaintenanceController(records(),service(),mock(sv.timdev.repository.TruckRepository.class),new sv.timdev.service.TruckMaintenanceExcelService());}
 }
 AnnotationConfigApplicationContext context;
 @BeforeEach void setup(){context=new AnnotationConfigApplicationContext(Config.class);}
 @AfterEach void cleanup(){context.close();SecurityContextHolder.clearContext();}
 void auth(String... grants){SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("user","",Arrays.stream(grants).map(SimpleGrantedAuthority::new).toList()));}
 org.springframework.security.core.Authentication authentication(){return SecurityContextHolder.getContext().getAuthentication();}
 @Test void userCannotCreateEditDeleteImportOrSaveEvenWithModuleAccess(){
  auth("ROLE_USER","TRUCK_MAINTENANCE_ACCESS","TRUCK_MAINTENANCE_CHANGE_STATUS");var c=context.getBean(TruckMaintenanceController.class);
  assertThrows(AccessDeniedException.class,()->c.create(new ExtendedModelMap()));assertThrows(AccessDeniedException.class,()->c.edit(1L,new ExtendedModelMap()));assertThrows(AccessDeniedException.class,()->c.delete(1L,null));assertThrows(AccessDeniedException.class,()->c.upload(null,null,authentication()));assertThrows(AccessDeniedException.class,()->c.importAjax(null,authentication()));assertThrows(AccessDeniedException.class,c::template);assertThrows(AccessDeniedException.class,c::importModal);assertThrows(AccessDeniedException.class,()->c.deleteSelected(new TruckMaintenanceController.SelectionRequest(List.of(1L))));assertThrows(AccessDeniedException.class,()->c.save(null,null,null,null,null));
 }
 @Test void viewPermissionAloneCannotOpenPageOrPostStatus(){
  auth("ROLE_USER","TRUCK_MAINTENANCE_ACCESS");var c=context.getBean(TruckMaintenanceController.class);var model=new ExtendedModelMap();
  assertEquals("truck-maintenance/index",c.index(new sv.timdev.dto.TruckMaintenanceFilter(),model,authentication()));assertEquals(true,model.get("canViewRecords"));assertEquals(false,model.get("admin"));
  assertThrows(AccessDeniedException.class,()->c.changeRequests(new sv.timdev.dto.TruckMaintenanceFilter(),new ExtendedModelMap(),authentication()));assertThrows(AccessDeniedException.class,()->c.statusModal(1L,new ExtendedModelMap(),authentication()));assertThrows(AccessDeniedException.class,()->c.statusAjax(1L,TruckMaintenanceStatus.OPENED,"Reason",LocalDate.now(),authentication()));
  assertThrows(AccessDeniedException.class,()->c.status(1L,TruckMaintenanceStatus.OPENED,"Reason",LocalDate.now(),"opening",authentication(),new RedirectAttributesModelMap()));verifyNoInteractions(context.getBean(TruckMaintenanceService.class));
 }
 @Test void changePermissionAloneAllowsOpeningButNotGeneralRecordsAccess(){
  auth("ROLE_USER","TRUCK_MAINTENANCE_CHANGE_STATUS");var c=context.getBean(TruckMaintenanceController.class);
  assertThrows(AccessDeniedException.class,()->c.index(new sv.timdev.dto.TruckMaintenanceFilter(),new ExtendedModelMap(),authentication()));assertThrows(AccessDeniedException.class,c::export);
  var model=new ExtendedModelMap();assertEquals("truck-maintenance/index",c.changeRequests(new sv.timdev.dto.TruckMaintenanceFilter(),model,authentication()));assertEquals(false,model.get("canViewRecords"));assertEquals(true,model.get("canChangeStatus"));
  assertEquals(200,c.statusAjax(1L,TruckMaintenanceStatus.OPENED,"Reason",LocalDate.now(),authentication()).getStatusCode().value());
  verify(context.getBean(TruckMaintenanceService.class)).changeStatus(eq(1L),eq(TruckMaintenanceStatus.OPENED),eq("Reason"),any(),eq("user"),eq(false));
 }
 @Test void ajaxScopesCannotBeBypassedByChangingOpeningPageParameter(){
  var c=context.getBean(TruckMaintenanceController.class);
  auth("ROLE_USER","TRUCK_MAINTENANCE_CHANGE_STATUS");assertThrows(AccessDeniedException.class,()->c.ajax(new sv.timdev.dto.TruckMaintenanceFilter(),false,false,new ExtendedModelMap(),authentication()));
  var model=new ExtendedModelMap();assertEquals("truck-maintenance/records :: records",c.ajax(new sv.timdev.dto.TruckMaintenanceFilter(),true,false,model,authentication()));assertEquals(TruckMaintenanceStatus.CLOSED,((sv.timdev.dto.TruckMaintenanceFilter)model.get("filters")).getStatus());
  auth("ROLE_USER","TRUCK_MAINTENANCE_ACCESS");assertThrows(AccessDeniedException.class,()->c.ajax(new sv.timdev.dto.TruckMaintenanceFilter(),true,false,new ExtendedModelMap(),authentication()));
  assertEquals("truck-maintenance/records :: records",c.ajax(new sv.timdev.dto.TruckMaintenanceFilter(),false,false,new ExtendedModelMap(),authentication()));
 }
 @Test void changeOnlyPermissionLoadsClosedModalAndRejectsStaleOrMissingRecord(){
  auth("ROLE_USER","TRUCK_MAINTENANCE_CHANGE_STATUS");var c=context.getBean(TruckMaintenanceController.class);var record=new sv.timdev.entity.TruckMaintenance();record.setId(1L);
  when(context.getBean(TruckMaintenanceRepository.class).findById(1L)).thenReturn(Optional.of(record));
  var model=new ExtendedModelMap();assertEquals("truck-maintenance/status-modal :: form",c.statusModal(1L,model,authentication()));assertEquals(false,model.get("admin"));
  record.setStatus(TruckMaintenanceStatus.OPENED);var conflict=assertThrows(org.springframework.web.server.ResponseStatusException.class,()->c.statusModal(1L,new ExtendedModelMap(),authentication()));assertEquals(409,conflict.getStatusCode().value());
  var missing=assertThrows(org.springframework.web.server.ResponseStatusException.class,()->c.statusModal(999L,new ExtendedModelMap(),authentication()));assertEquals(404,missing.getStatusCode().value());
 }
 @Test void bothPermissionsAllowOpeningAndReturnToDedicatedPage(){
  auth("ROLE_USER","TRUCK_MAINTENANCE_ACCESS","TRUCK_MAINTENANCE_CHANGE_STATUS");var c=context.getBean(TruckMaintenanceController.class);var model=new ExtendedModelMap();
  assertEquals("truck-maintenance/index",c.changeRequests(new sv.timdev.dto.TruckMaintenanceFilter(),model,authentication()));assertEquals(true,model.get("openingPage"));assertEquals(true,model.get("canChangeStatus"));assertEquals(TruckMaintenanceStatus.CLOSED,model.get("status"));
  var date=LocalDate.of(2026,10,7);assertEquals("redirect:/truck-maintenance/change-status",c.status(1L,TruckMaintenanceStatus.OPENED,"Reason",date,"opening",authentication(),new RedirectAttributesModelMap()));verify(context.getBean(TruckMaintenanceService.class)).changeStatus(1L,TruckMaintenanceStatus.OPENED,"Reason",date,"user",false);
 }
 @Test void adminRetainsFullStatusAccessWithoutExplicitPermissions(){
  auth("ROLE_ADMIN","TRUCK_MAINTENANCE_MANAGE");var c=context.getBean(TruckMaintenanceController.class);assertEquals("truck-maintenance/import-modal :: form",c.importModal());assertEquals("truck-maintenance/form",c.create(new ExtendedModelMap()));assertEquals("truck-maintenance/index",c.changeRequests(new sv.timdev.dto.TruckMaintenanceFilter(),new ExtendedModelMap(),authentication()));
  assertEquals("redirect:/truck-maintenance",c.status(1L,TruckMaintenanceStatus.CLOSED,"",null,"records",authentication(),new RedirectAttributesModelMap()));verify(context.getBean(TruckMaintenanceService.class)).changeStatus(1L,TruckMaintenanceStatus.CLOSED,"",null,"user",true);
 }
 @Test void openedPermissionOnlyAllowsOpenedListAndReadOnlyDetails(){
  auth("ROLE_USER","TRUCK_MAINTENANCE_OPENED_ACCESS");var c=context.getBean(TruckMaintenanceController.class);var filters=new sv.timdev.dto.TruckMaintenanceFilter();filters.setStatus(TruckMaintenanceStatus.CLOSED);var model=new ExtendedModelMap();
  assertEquals("truck-maintenance/index",c.openRequests(filters,model,authentication()));assertEquals(TruckMaintenanceStatus.OPENED,filters.getStatus());assertEquals(true,model.get("openedPage"));
  assertThrows(AccessDeniedException.class,()->c.changeRequests(filters,new ExtendedModelMap(),authentication()));assertThrows(AccessDeniedException.class,()->c.statusAjax(1L,TruckMaintenanceStatus.OPENED,"Reason",LocalDate.now(),authentication()));
  filters.setStatus(TruckMaintenanceStatus.CLOSED);c.ajax(filters,false,true,new ExtendedModelMap(),authentication());assertEquals(TruckMaintenanceStatus.OPENED,filters.getStatus());
  assertThrows(AccessDeniedException.class,()->c.ajax(filters,false,false,new ExtendedModelMap(),authentication()));
  var record=new sv.timdev.entity.TruckMaintenance();record.setId(1L);record.setStatus(TruckMaintenanceStatus.OPENED);var repo=context.getBean(TruckMaintenanceRepository.class);when(repo.findById(1L)).thenReturn(Optional.of(record));
  assertEquals("truck-maintenance/opening-details :: details",c.openingDetails(1L,new ExtendedModelMap(),authentication()));record.setStatus(TruckMaintenanceStatus.CLOSED);assertThrows(AccessDeniedException.class,()->c.openingDetails(1L,new ExtendedModelMap(),authentication()));
  when(repo.findAllById(any())).thenReturn(List.of(record));assertThrows(AccessDeniedException.class,()->c.exportSelected(new TruckMaintenanceController.SelectionRequest(List.of(1L)),false,false,authentication()));
 }
 @Test void fullEntryPermissionGrantsModuleManagementWithoutAdminRole(){
  auth("ROLE_USER","TRUCK_MAINTENANCE_MANAGE");var c=context.getBean(TruckMaintenanceController.class);var model=new ExtendedModelMap();
  assertEquals("truck-maintenance/index",c.index(new sv.timdev.dto.TruckMaintenanceFilter(),model,authentication()));assertEquals(true,model.get("admin"));assertEquals(true,model.get("canChangeStatus"));
  assertEquals("truck-maintenance/form",c.create(new ExtendedModelMap()));assertEquals("truck-maintenance/import-modal :: form",c.importModal());
  assertEquals("redirect:/truck-maintenance",c.status(1L,TruckMaintenanceStatus.CLOSED,"",null,"records",authentication(),new RedirectAttributesModelMap()));
  verify(context.getBean(TruckMaintenanceService.class)).changeStatus(1L,TruckMaintenanceStatus.CLOSED,"",null,"user",true);
 }

}
