package sv.timdev.service;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.time.LocalDate;
import java.math.BigDecimal;
import java.util.*;
import java.io.*;
import org.junit.jupiter.api.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.context.ApplicationEventPublisher;
import sv.timdev.entity.TruckMaintenance;
import sv.timdev.enums.TruckMaintenanceStatus;
import sv.timdev.repository.TruckMaintenanceRepository;
class TruckMaintenanceServiceTest {
 TruckMaintenanceRepository repository=mock(TruckMaintenanceRepository.class);
 ApplicationEventPublisher events=mock(ApplicationEventPublisher.class);
 sv.timdev.repository.TruckRepository trucks=mock(sv.timdev.repository.TruckRepository.class);
 sv.timdev.repository.UserRepository users=mock(sv.timdev.repository.UserRepository.class);
 sv.timdev.repository.TruckMaintenanceHistoryRepository histories=mock(sv.timdev.repository.TruckMaintenanceHistoryRepository.class);
 TruckMaintenanceService service=new TruckMaintenanceService(repository,trucks,events,users,histories,mock(ApplicationSettingService.class));
 private sv.timdev.entity.Truck truck(String plate) {var t=new sv.timdev.entity.Truck();t.setId(10L);t.setLicensePlate(plate);return t;}
 TruckMaintenance record;
 @BeforeEach void setup(){record=new TruckMaintenance();record.setId(1L);var actor=new sv.timdev.entity.User();actor.setId(2L);actor.setUsername("operator");when(users.findByUsername(anyString())).thenReturn(Optional.of(actor));record.setTruck(truck("3F-1488"));var history=new sv.timdev.entity.TruckMaintenanceHistory();history.setTruckMaintenance(record);history.setTruck(record.getTruck());history.setMaintenanceType(record.getMaintenanceType());when(histories.findByTruckMaintenanceId(1L)).thenReturn(Optional.of(history));when(trucks.findByLicensePlate("3F-2029")).thenReturn(Optional.of(truck("3F-2029")));when(repository.lockById(1L)).thenReturn(Optional.of(record));}
 @Test void opensWithReasonAndDateAndRejectsRollbackAndRepeat(){
  service.changeStatus(1L,TruckMaintenanceStatus.OPENED,"Service overdue",LocalDate.of(2026,10,7),"operator",false);
  assertEquals(TruckMaintenanceStatus.OPENED,record.getStatus());assertEquals(2L,record.getOpenedBy().getId());assertNotNull(record.getChangedAt());assertEquals(LocalDate.of(2026,10,7),record.getOpenedDate());verify(events).publishEvent(new TruckMaintenanceService.StatusChanged(1L,"3F-1488",record.getMaintenanceType(),
          TruckMaintenanceStatus.CLOSED,TruckMaintenanceStatus.OPENED,"operator",record.getChangedAt(),
          record.getOpenedDate(),"Service overdue"));
  assertThrows(IllegalStateException.class,()->service.changeStatus(1L,TruckMaintenanceStatus.CLOSED,"",null,"operator",false));
  assertThrows(IllegalStateException.class,()->service.changeStatus(1L,TruckMaintenanceStatus.OPENED,"reason",LocalDate.now(),"operator",false));
 }
 @Test void missingOpeningUserDoesNotChangeRecord(){
  when(users.findByUsername("deleted-user")).thenReturn(Optional.empty());assertThrows(IllegalArgumentException.class,()->service.changeStatus(1L,TruckMaintenanceStatus.OPENED,"Reason",LocalDate.now(),"deleted-user",false));assertEquals(TruckMaintenanceStatus.CLOSED,record.getStatus());assertNull(record.getOpenedBy());assertNull(record.getOpenedDate());verify(repository,never()).save(any());verifyNoInteractions(events);
 }
 @Test void requiresBothOpeningFields(){
  assertThrows(IllegalArgumentException.class,()->service.changeStatus(1L,TruckMaintenanceStatus.OPENED," ",LocalDate.now(),"u",false));
  assertThrows(IllegalArgumentException.class,()->service.changeStatus(1L,TruckMaintenanceStatus.OPENED,"reason",null,"u",false));
  assertEquals(TruckMaintenanceStatus.CLOSED,record.getStatus());verifyNoInteractions(events);
 }
 @Test void adminCanClose(){
  record.setStatus(TruckMaintenanceStatus.OPENED);
  record.setOpeningReason("Previous opening");
  record.setOpenedDate(LocalDate.now());
  service.changeStatus(1L,TruckMaintenanceStatus.CLOSED,"",null,"admin",true);
  assertEquals(TruckMaintenanceStatus.CLOSED,record.getStatus());
  verify(events).publishEvent(new TruckMaintenanceService.StatusChanged(1L,"3F-1488",record.getMaintenanceType(),
          TruckMaintenanceStatus.OPENED,TruckMaintenanceStatus.CLOSED,"admin",record.getChangedAt(),null,null));
 }
 @Test void importsDecimalKmAndMixedDatesWithoutOverwritingRange() throws Exception {
  var bytes=workbook(false);assertEquals(1,service.importWorkbook(new ByteArrayInputStream(bytes)));
  var captor=org.mockito.ArgumentCaptor.forClass(Iterable.class);verify(repository).saveAll(captor.capture());
  TruckMaintenance f=(TruckMaintenance)captor.getValue().iterator().next();assertEquals(TruckMaintenanceStatus.CLOSED,f.getStatus());assertEquals(LocalDate.of(2026,8,28),f.getRequestDate());assertEquals(LocalDate.of(2026,9,6),f.getLastChangeDate());assertEquals(new BigDecimal("82688.452"),f.getCurrentKm());assertEquals(new BigDecimal("80856.450"),f.getNextRange());assertEquals(new BigDecimal("-1832.002"),f.getKmBalance());
 }
 @Test void invalidLaterRowDoesNotSaveEarlierRows() throws Exception {assertThrows(IllegalArgumentException.class,()->service.importWorkbook(new ByteArrayInputStream(workbook(true))));verify(repository,never()).saveAll(any());}
 @Test @org.junit.jupiter.api.condition.EnabledIfSystemProperty(named="maintenance.template",matches=".+")
 void suppliedTemplateImportsAllRows() throws Exception {
  when(trucks.findByLicensePlate(anyString())).thenAnswer(invocation->Optional.of(truck(invocation.getArgument(0))));
  try(var stream=java.nio.file.Files.newInputStream(java.nio.file.Path.of(System.getProperty("maintenance.template")))) { assertEquals(46,service.importWorkbook(stream)); }
 }
 @Test void importRecordsCaptureAuthenticatedCreatorAndTimestamp() throws Exception {
  service.importWorkbookWithResult(new ByteArrayInputStream(workbook(false)),"operator");var captor=org.mockito.ArgumentCaptor.forClass(List.class);verify(repository).saveAll(captor.capture());var imported=(TruckMaintenance)captor.getValue().get(0);assertEquals(2L,imported.getCreatedBy().getId());assertNotNull(imported.getCreatedAt());
 }
 @Test void unknownLegacyTruckRejectsWholeImport() throws Exception {
  when(trucks.findByLicensePlate("3F-2029")).thenReturn(Optional.empty());
  var error=assertThrows(IllegalArgumentException.class,()->service.importWorkbook(new ByteArrayInputStream(workbook(false))));
  assertTrue(error.getMessage().contains("No existing truck matches"));verify(repository,never()).saveAll(any());
 }
 @Test void saveResolvesManagedTruckAndRejectsUnknownIds() {
  var input=new TruckMaintenance();input.setTruck(truck("forged plate"));input.setRequestDate(LocalDate.now());input.setIntervalKm(new BigDecimal("4000"));input.setCurrentKm(BigDecimal.ZERO);input.setLastChangeKm(BigDecimal.ZERO);
  var managed=truck("3F-2029");when(trucks.findById(10L)).thenReturn(Optional.of(managed));when(repository.save(any())).thenAnswer(i->i.getArgument(0));
  var saved=service.save(null,input,"admin");assertSame(managed,saved.getTruck());assertEquals(2L,saved.getCreatedBy().getId());assertNotNull(saved.getCreatedAt());
  var originalTime=saved.getCreatedAt();var originalCreator=saved.getCreatedBy();saved.setId(1L);when(repository.lockById(1L)).thenReturn(Optional.of(saved));var history=new sv.timdev.entity.TruckMaintenanceHistory();history.setTruckMaintenance(saved);when(histories.findByTruckMaintenanceId(1L)).thenReturn(Optional.of(history));input.setCreatedBy(new sv.timdev.entity.User());input.setCreatedAt(java.time.LocalDateTime.MIN);service.save(1L,input,"other-editor");assertSame(originalCreator,saved.getCreatedBy());assertEquals(originalTime,saved.getCreatedAt());
  when(trucks.findById(10L)).thenReturn(Optional.empty());assertThrows(IllegalArgumentException.class,()->service.save(null,input,"admin"));
 }
 @Test void deletingSelectionRequiresEveryRecordToExistAndNeverDeletesPartialSelection() {
  when(repository.lockSelected(List.of(1L,2L))).thenReturn(List.of(record));
  assertThrows(IllegalArgumentException.class,()->service.deleteSelected(List.of(2L,1L)));verify(repository,never()).deleteAll(any());
  when(repository.lockSelected(List.of(1L))).thenReturn(List.of(record));assertEquals(1,service.deleteSelected(List.of(1L,1L)));verify(repository).deleteAll(List.of(record));
 }
 @Test void getMonitoringStatusesPaginatesSortsAndEnrichesWithGarageArrival() {
  var r=new TruckMaintenance();r.setId(5L);r.setTruck(truck("3D-0122"));r.setRequestDate(LocalDate.of(2026,10,30));
  r.setIntervalKm(new BigDecimal("5000"));r.setCurrentKm(new BigDecimal("120000"));r.setLastChangeKm(new BigDecimal("115000"));
  r.setNextRange(new BigDecimal("120000"));r.setDepartment("Logistics");r.setStatus(TruckMaintenanceStatus.OPENED);
  r.setMaintenanceType(sv.timdev.enums.TruckMaintenanceType.GREASING);
  var page=new org.springframework.data.domain.PageImpl<>(List.of(r),org.springframework.data.domain.PageRequest.of(0,20),1);
  when(repository.findAll(any(org.springframework.data.jpa.domain.Specification.class),any(org.springframework.data.domain.Pageable.class)))
      .thenReturn(page);
  var history=new sv.timdev.entity.TruckMaintenanceHistory();history.setTruckMaintenance(r);
  var arrival=java.time.LocalDateTime.of(2026,10,30,9,15);history.setGarageArrivedAt(arrival);
  when(histories.findByTruckMaintenanceIdIn(List.of(5L))).thenReturn(List.of(history));

  var response=service.getMonitoringStatuses(LocalDate.of(2026,10,30),null,null,"Logistics",
      sv.timdev.enums.TruckMaintenanceType.GREASING,TruckMaintenanceStatus.OPENED,"3D-0122","licensePlate","asc",0,20);

  assertTrue(response.success());assertEquals(1,response.totalElements());assertEquals(1,response.totalPages());
  assertEquals(0,response.page());assertEquals(20,response.size());assertEquals("licensePlate",response.sortBy());
  assertEquals("asc",response.direction());assertEquals(1,response.content().size());
  var dto=response.content().get(0);assertEquals(5L,dto.id());assertEquals("3D-0122",dto.licensePlate());
  assertEquals("Logistics",dto.department());assertEquals("GREASING",dto.maintenanceType());
  assertEquals(arrival,dto.garageArrivedAt());assertEquals(BigDecimal.ZERO,dto.kmBalance());
 }
 @Test void getMonitoringStatusesHandlesEmptyResultsGracefully() {
  when(repository.findAll(any(org.springframework.data.jpa.domain.Specification.class),any(org.springframework.data.domain.Pageable.class)))
      .thenReturn(org.springframework.data.domain.Page.empty());
  var response=service.getMonitoringStatuses(null,null,null,null,null,null,null,"status","desc",-1,-5);
  assertTrue(response.empty());assertEquals(0,response.totalElements());verify(histories,never()).findByTruckMaintenanceIdIn(any());
 }
 private byte[] workbook(boolean invalid) throws Exception {
  try(var wb=new XSSFWorkbook();var out=new ByteArrayOutputStream()) {
   var sheet=wb.createSheet();var header=sheet.createRow(0);String[] names={"#","Date of Request","License Plate","Model","Year","ផ្នែកការរ៉ាស់","KM for Fats Change","Current KM","Last Fats Change Date","Last Fats Change KM","Next Range","KM Balance"};for(int i=0;i<names.length;i++)header.createCell(i).setCellValue(names[i]);
   var row=sheet.createRow(1);row.createCell(1).setCellValue(LocalDate.of(2026,8,28));row.createCell(2).setCellValue("3F-2029");row.createCell(4).setCellValue(1999);row.createCell(6).setCellValue(4000);row.createCell(7).setCellValue(82688.452);row.createCell(8).setCellValue("Sep 06, 2026");row.createCell(9).setCellValue(76856.452);row.createCell(10).setCellValue(80856.45);
   if(invalid)sheet.createRow(2).createCell(2).setCellValue("invalid");wb.write(out);return out.toByteArray();
  }
 }
}
