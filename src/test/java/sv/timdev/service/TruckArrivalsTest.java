package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.*;
import org.springframework.data.domain.AuditorAware;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.ui.ExtendedModelMap;
import sv.timdev.dto.Measurement;
import sv.timdev.dto.Status;
import sv.timdev.entity.*;
import sv.timdev.enums.TruckSize;
import sv.timdev.listener.AuditListener;
import sv.timdev.repository.*;

@DataJpaTest(showSql=false,properties={
        "spring.datasource.url=jdbc:h2:mem:arrivaltest;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE",
        "spring.datasource.driver-class-name=org.h2.Driver","spring.datasource.username=sa","spring.datasource.password=",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect","spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.docker.compose.enabled=false","logging.level.root=WARN"})
@AutoConfigureTestDatabase(replace=AutoConfigureTestDatabase.Replace.NONE)
@org.springframework.test.context.ContextConfiguration(classes=TruckArrivalsTest.Config.class)
@org.springframework.test.context.ActiveProfiles("arrival-test")
class TruckArrivalsTest {
    @Configuration @Profile("arrival-test")
    @org.springframework.boot.autoconfigure.domain.EntityScan(basePackageClasses=Truck.class)
    @org.springframework.data.jpa.repository.config.EnableJpaRepositories(basePackageClasses=TruckRepository.class)
    @org.springframework.data.jpa.repository.config.EnableJpaAuditing
    @Import({TruckArrivals.class,sv.timdev.listener.TruckActivityListener.class})
    static class Config {
        @Bean AuditorAware<User> auditor() { return () -> Optional.ofNullable(operator); }
    }
    private static User operator;
    @Autowired TruckArrivals service;
    @Autowired TruckRepository trucks;
    @Autowired TruckArrivalRepository arrivals;
    @Autowired UserRepository users;
    @Autowired DestinationRepository destinations;
    @Autowired CompanyTruckRepository big;
    @Autowired CompanySmallTruckRepository small;
    @MockitoBean TruckArrivalTelegram telegram;
    @MockitoBean TruckMaintenanceOperationGate gate;
    @MockitoBean AuditLogService audit;

    @BeforeEach void setup() {
        new AuditListener().init(audit);
        var user = new User(); user.setUsername("reporter");
        operator = users.saveAndFlush(user);
    }

    @Test void reminderHistoryUsesTwelveHourTimesAndPreservesMissingSenders() {
        var midnight = LocalDate.of(2026,12,22).atStartOfDay();
        assertEquals(List.of("22 Dec 2026, 12:00:00 AM · អ្នកជូនដំណឹង៖ មិនមានទិន្នន័យ",
                             "22 Dec 2026, 12:00:00 PM · អ្នកជូនដំណឹង៖ sambath",
                             "22 Dec 2026, 11:22:44 PM · អ្នកជូនដំណឹង៖ ngettim"),
                TruckArrivals.reminderHistory(List.of(midnight,midnight.plusHours(12),midnight.with(LocalTime.of(23,22,44))),
                        Map.of(2,"sambath",3,"ngettim")));
    }

    @Test void inclusiveArrivalDatesWithUnboundedSidesAndSelection() {
        var truck = new Truck();
        truck.setLicensePlate("3F-1488");
        truck.setSize(TruckSize.BIG);
        trucks.saveAndFlush(truck);
        var day = LocalDate.of(2026,1,10);
        var dates = new ArrivalDates(day,day);
        var selected = new ArrayList<TruckArrivals.SelectedRow>();
        for (var time : List.of(dates.start().minusSeconds(1),dates.start(),dates.end().minusNanos(1000),dates.end())) {
            var arrival = new TruckNoFuleRecored();
            arrival.setTruck(truck);
            arrival.setFleet(TruckSize.BIG);
            arrival.setArrivedAt(time);
            arrival.setHeading("Report");
            arrivals.saveAndFlush(arrival);
            selected.add(new TruckArrivals.SelectedRow(arrival.getId(),List.of(time.toString())));
        }
        assertEquals(2,service.overview("1488",TruckSize.BIG,0,10,dates).rows().getTotalElements());
        assertEquals(2,service.filteredRows(false,"1488",TruckSize.BIG,"","",dates).size());
        assertEquals(List.of(selected.get(1).cells(),selected.get(2).cells()),service.selectedRows(false,selected,dates));
        assertEquals(3,service.overview("",null,0,10,new ArrivalDates(day,null)).rows().getTotalElements());
        assertEquals(3,service.overview("",null,0,10,new ArrivalDates(null,day)).rows().getTotalElements());
    }

    private List<TruckArrivals.Card> cards(TruckSize fleet) {
        var model = new ExtendedModelMap();
        service.candidates(model,fleet,"3f-1488",0,20,false);
        return ((List<?>)model.get("arrivalCards")).stream().map(TruckArrivals.Card.class::cast).toList();
    }

    @Test void onlyUnclearedPendingTripsBlockSmallTruckArrival() {
        var truck = new Truck();
        truck.setLicensePlate("3F-6042");
        truck.setSize(TruckSize.SMALL);
        trucks.saveAndFlush(truck);
        var model = new ExtendedModelMap();
        for (var clearStatus : List.of(sv.timdev.enums.ClearStatus.CLEARED, sv.timdev.enums.ClearStatus.PENDING)) {
            var trip = new CompanySmallTruck();
            trip.setTruck(truck);
            trip.setDate(LocalDate.now());
            trip.setTotalOilsChange(12d);
            trip.setStatus(Status.PENDING);
            trip.setClearStatus(clearStatus);
            small.saveAndFlush(trip);
            service.candidates(model,TruckSize.SMALL,"6042",0,20,false);
            assertEquals(clearStatus == sv.timdev.enums.ClearStatus.CLEARED ? 1L : 0L, model.get("arrivalCount"));
        }
    }

    @Test void clearedPendingTripDoesNotBlockBigTruckArrival() {
        var truck = new Truck();
        truck.setLicensePlate("3C-0464");
        truck.setSize(TruckSize.BIG);
        trucks.saveAndFlush(truck);
        var trip = new CompanyTruck();
        trip.setTruck(truck);
        trip.setDate(LocalDate.now());
        trip.setMeasurement(Measurement.MILD);
        trip.setTotalOilsChange(10d);
        trip.setStatus(Status.PENDING);
        trip.setClearStatus(sv.timdev.enums.ClearStatus.CLEARED);
        big.saveAndFlush(trip);
        var model = new ExtendedModelMap();
        service.candidates(model,TruckSize.BIG,"0464",0,20,false);
        assertEquals(1, ((List<?>)model.get("arrivalCards")).size());
        trip.setClearStatus(sv.timdev.enums.ClearStatus.PENDING);
        big.saveAndFlush(trip);
        service.candidates(model,TruckSize.BIG,"0464",0,20,false);
        assertTrue(((List<?>)model.get("arrivalCards")).isEmpty());
    }

    @ParameterizedTest @EnumSource(TruckSize.class)
    void fromNoHistoryToCompletedTrip(TruckSize fleet) {
        var truck = new Truck();
        truck.setLicensePlate("3F-1488");
        truck.setSize(TruckSize.BIG);
        truck.setSizeOfTruck(fleet == TruckSize.BIG ? "BIG" : "3.5T");
        trucks.saveAndFlush(truck);
        when(gate.statuses(any())).thenReturn(Map.of(truck.getId(),new TruckMaintenanceOperationGate.State(List.of(),true)));
        var card = cards(fleet).get(0);
        assertNull(card.last());
        assertTrue(card.maintenance().blocked());
        assertTrue(cards(fleet == TruckSize.SMALL ? TruckSize.BIG : TruckSize.SMALL).isEmpty());
        when(telegram.send(any(),any(),any())).thenReturn(new TruckArrivalTelegram.Delivery(null,"Unconfigured"),
                new TruckArrivalTelegram.Delivery(88L,"OK"));
        var report = new TruckArrivals.Report(truck.getId(),fleet,card.heading(),LocalDateTime.now().minusMinutes(2),null);
        var result = service.report(report);
        assertFalse(result.sent());
        assertEquals(result.id(),service.report(report).id());
        var retry = new TruckArrivals.Report(truck.getId(),fleet,null,null,result.id());
        assertTrue(service.report(retry).sent());
        assertTrue(service.report(retry).sent());
        verify(telegram,times(2)).send(any(),any(),any());
        assertEquals(1,arrivals.count());
        assertEquals(operator.getId(),arrivals.findById(result.id()).orElseThrow().getUpdatedBy().getId());
        assertTrue(cards(fleet).get(0).sent());
        var first = service.history("1488",null,0).getContent().get(0);
        assertNull(first.destination());
        assertNull(first.trip());
        assertEquals("reporter",first.creator());
        var dest = new Destination(); dest.setTruck(truck); dest.setCode("TEST"); dest.setName("Test route");
        dest.setDate(LocalDate.now());
        destinations.saveAndFlush(dest);
        assertEquals(dest.getId(),service.history("",fleet,0).getContent().get(0).destination().id());
        var deduction = LocalDateTime.now().withNano(0);
        if (fleet == TruckSize.BIG) {
            var trip = new CompanyTruck(); trip.setTruck(truck); trip.setDestination(dest);
            trip.setDate(LocalDate.now()); trip.setMeasurement(Measurement.MILD);
            trip.setStatus(Status.PENDING); trip.setDeductedAt(deduction.minusHours(3)); trip.setTotalOilsChange(14d); big.saveAndFlush(trip);
            assertTrue(cards(fleet).isEmpty());
            assertThrows(IllegalArgumentException.class, () -> service.report(report));
            assertNull(service.history("",fleet,0).getContent().get(0).trip().deductedAt());
            trip.setStatus(Status.DEDUCTED); trip.setDeductedAt(deduction); big.saveAndFlush(trip);
        } else {
            var trip = new CompanySmallTruck(); trip.setTruck(truck); trip.setDate(LocalDate.now());
            trip.setStatus(Status.PENDING); trip.setDeductedAt(deduction.minusHours(3)); trip.setTotalOilsChange(14d); small.saveAndFlush(trip);
            assertTrue(cards(fleet).isEmpty());
            assertThrows(IllegalArgumentException.class, () -> service.report(report));
            assertNull(service.history("",fleet,0).getContent().get(0).trip().deductedAt());
            trip.setStatus(Status.DEDUCTED); trip.setDeductedAt(deduction); small.saveAndFlush(trip);
        }
        var completed = service.history("",fleet,0).getContent().get(0);
        assertEquals(dest.getId(),completed.destination().id());
        assertEquals(deduction,completed.trip().deductedAt());
        assertEquals(completed.trip().id(),cards(fleet).get(0).last().id());
        assertNull(cards(fleet).get(0).arrivalId());
    }

    @Test void editableTemplateIsEscapedAndTimestamped() {
        var setting = new TelegramSetting();
        var truck = new Truck(); truck.setLicensePlate("3F-1488");
        var row = new TruckNoFuleRecored(); row.setTruck(truck); row.setHeading("លេខរថយន្ត៖ 3F-1488");
        row.setArrivedAt(LocalDateTime.of(2026,12,17,20,30));
        var now = LocalDateTime.of(2026,12,17,7,4);
        assertEquals("🚚 <b>រថយន្ត៖ </b><code>3F-1488</code>\n\nរថយន្តមិនទាន់មានតួលេខចាក់ប្រេង\nសូមប្រញាប់ពិនិត្យមើលជាបន្ទាន់\n\n🕒 ម៉ោងមកដល់៖ Thu, Dec 17 2026 08:30 PM\n\n🔔 <b>ជូនដំណឹងលើកទី ១</b>\n👤 អ្នកជូនដំណឹង៖ A&amp;B &lt;Tim&gt;\n\n<i>📨 ផ្ញើនៅ៖ Dec 17, 2026 07:04 AM</i>",
                TruckArrivalMessage.render(setting,row,now,"A&B <Tim>"));
        setting.setMessageTemplateKm("🚚 {heading} គ្មានតួរលេខចាក់ប្រេង\r\n\r\n🕒 ម៉ោងដែលរថយន្តមកដល់៖ {arrivalTime}");
        var custom = TruckArrivalMessage.render(setting,row,now,"A&B <Tim>");
        assertTrue(custom.startsWith("🚚 <b>រថយន្ត៖ </b><code>3F-1488</code><b> គ្មានតួរលេខចាក់ប្រេង</b>"));
        assertTrue(custom.contains("🕒 ម៉ោងដែលរថយន្តមកដល់៖ Thu, Dec 17 2026 08:30 PM"));
        row.setHeading("New <truck> 3F-1488");
        setting.setMessageTemplateKm("Test {heading} {plate} {arrivalTime}");
        assertTrue(TruckArrivalMessage.render(setting,row,now,"A&B <Tim>").contains("New &lt;truck&gt; </b><code>3F-1488</code>"));
        row.setNotifiedAt(now);
        row.getReminderTimes().addAll(List.of(now, now));
        setting.setMessageTemplateKm("{plate} {arrivalTime}\n🔔 លើកទី {reminderNumber} · 👤 {sender}");
        var fourth = TruckArrivalMessage.render(setting,row,now,"A&B <Tim>");
        assertTrue(fourth.contains("🔔 លើកទី ៤ · 👤 A&amp;B &lt;Tim&gt;"));
        assertFalse(fourth.contains("អ្នកជូនដំណឹង"));
        assertFalse(fourth.contains("ជូនដំណឹងលើកទី"));
        setting.setMessageTemplateKm("{plate} {arrivalTime} {sender}");
        assertTrue(TruckArrivalMessage.render(setting,row,now,"Tim").contains("ជូនដំណឹងលើកទី ៤"));
        setting.setMessageTemplateKm("{plate} {unknown}");
        assertThrows(IllegalArgumentException.class,()->TruckArrivalMessage.render(setting,row,now,"A&B <Tim>"));
    }
    @Test void trackAllThreeSourcesEvenWithoutArrival() {
        var truck = new Truck(); truck.setLicensePlate("3F-1488"); trucks.saveAndFlush(truck);
        var other = new Truck(); other.setLicensePlate("3T-1000"); trucks.saveAndFlush(other);
        for (boolean imported : List.of(false,true)) {
            var d = new Destination(); d.setTruck(truck); d.setCode("A"); d.setName("Added"); d.setDate(LocalDate.now());
            var b = new CompanyTruck(); b.setTruck(truck); b.setMeasurement(Measurement.MILD);
            b.setDate(LocalDate.now()); b.setTotalOilsChange(10d);
            var s = new CompanySmallTruck(); s.setTruck(truck); s.setDate(LocalDate.now()); s.setTotalOilsChange(12d);
            if (imported) { d.markImported(); b.markImported(); s.markImported(); }
            destinations.saveAllAndFlush(List.of(d)); big.saveAndFlush(b); small.saveAndFlush(s);
            if (!imported) {
                d.setName("Changed"); b.setTotalDestination("Changed"); s.setTotalDestination("Changed");
                destinations.flush();
                big.delete(b); small.delete(s); destinations.deleteAll(List.of(d)); destinations.flush();
            } else {
                d.setTruck(other); destinations.flush();
            }
        }
        for (String source : List.of("BIG","SMALL","DESTINATION")) {
            for (String action : List.of("ADD","EDIT","DELETE","IMPORT")) {
                var events = service.activity("1488",source,action,0);
                assertEquals(source.equals("DESTINATION") && action.equals("EDIT") ? 2 : 1,
                        events.getTotalElements(),source + " " + action);
                var e = events.getContent().get(0);
                assertNotNull(e.getRecordId());
                if (action.equals("DELETE")) assertEquals("Changed",e.getDescription());
            }
        }
        for (int size : new int[]{10,20,50,100}) {
            assertEquals(size,service.activity("","","",0,size).getSize());
            assertEquals(size,service.overview("none",null,0,size).rows().getSize());
        }
        var event = service.activity("1488","BIG","DELETE",0).getContent().get(0);
        var day = event.getTime().toLocalDate();
        var dates = new ArrivalDates(day,day);
        var before = new ArrivalDates(null,day.minusDays(1));
        assertEquals(1,service.activity("1488","BIG","DELETE",0,10,dates).getTotalElements());
        assertEquals(0,service.activity("1488","BIG","DELETE",0,10,before).getTotalElements());
        assertEquals(1,service.filteredRows(true,"1488",null,"BIG","DELETE",dates).size());
        assertTrue(service.filteredRows(true,"1488",null,"BIG","DELETE",before).isEmpty());
        var selection = List.of(new TruckArrivals.SelectedRow(event.getId(),List.of("Deleted")));
        assertEquals(1,service.selectedRows(true,selection,dates).size());
        assertTrue(service.selectedRows(true,selection,before).isEmpty());
        assertEquals(13,service.filteredRows(true,"",null,"","").size());
        var filtered = service.filteredRows(true,"1488",null,"BIG","DELETE");
        assertEquals(1,filtered.size());
        assertEquals("Deleted",filtered.get(0).get(0));
        assertTrue(filtered.get(0).get(1).contains("Big truck #"));
        assertEquals(3,service.activity("","","",1,10).getNumberOfElements());
        assertEquals(10,service.activity("","","",0,999).getSize());
        assertEquals(13,service.activity("","","",0).getTotalElements());
        assertEquals("3F-1488",service.activity("1000","","",0).getContent().get(0).getPreviousPlate());
    }

    @Test void durationsUseWholeHoursIncludingOvernightAndBypassMissingDestinations() {
        var start = LocalDateTime.of(2026,12,17,8,0);
        var stop = start.plusMinutes(30);
        var fuel = start.plusHours(2);
        var end = start.plusHours(29);
        var now = start.plusDays(3);
        var times = TruckArrivals.Timing.calculate(start,stop,fuel,end,now,false);
        assertEquals(1800L,times.destination());
        assertEquals(5400L,times.fuel());
        assertEquals(27*3600L,times.deduction());
        assertEquals(29*3600L,times.total());
        var missing = TruckArrivals.Timing.calculate(start,null,fuel,null,now,false);
        assertNull(missing.destination());
        assertEquals(7200L,missing.fuel());
        assertEquals(70*3600L,missing.deduction());
        assertEquals(72*3600L,missing.total());
        assertNull(TruckArrivals.Timing.calculate(start,stop,fuel,start,now,false).total());
    }

    @Test void bothIndexesRetainDeletedStepsAndNextArrivalCannotFillOldVisit() {
        var truck = new Truck(); truck.setLicensePlate("3F-1488"); truck.setSize(TruckSize.BIG); trucks.saveAndFlush(truck);
        when(telegram.send(any(),any(),any())).thenReturn(new TruckArrivalTelegram.Delivery(null,"Off"));
        var report = new TruckArrivals.Report(truck.getId(),TruckSize.BIG,"3F-1488",null,null);
        service.report(report);
        var d = new Destination(); d.setTruck(truck); d.setCode("A"); d.setName("Old"); d.setDate(LocalDate.now());
        destinations.saveAndFlush(d);
        var s = new CompanySmallTruck(); s.setTruck(truck); s.setDate(LocalDate.now()); s.setTotalOilsChange(12d);
        small.saveAndFlush(s);
        assertEquals("SMALL",service.history("",null,0).getContent().get(0).trip().source());
        small.delete(s); destinations.delete(d); small.flush();
        var b = new CompanyTruck(); b.setTruck(truck); b.setMeasurement(Measurement.MILD);
        b.setDate(LocalDate.now()); b.setTotalOilsChange(10d); b.setStatus(Status.DEDUCTED);
        big.saveAndFlush(b);
        b.setDeductedAt(LocalDateTime.now()); big.flush();
        var visit = service.history("",null,0).getContent().get(0);
        assertEquals("BIG",visit.trip().source());
        var arrivalDate = visit.arrival().toLocalDate();
        assertEquals(1,service.overview("",null,0,10,new ArrivalDates(arrivalDate,arrivalDate)).totals().completed());
        assertEquals(0,service.overview("",null,0,10,new ArrivalDates(arrivalDate.plusDays(1),null)).totals().completed());
        var full = service.filteredRows(false,"1488",TruckSize.BIG,"","");
        assertEquals(1,full.size());
        assertEquals("Deducted",full.get(0).get(6));
        assertTrue(full.get(0).get(3).contains("Receipt #"+b.getId()));
        assertTrue(service.filteredRows(false,"1488",TruckSize.SMALL,"","").isEmpty());
        assertEquals(2,visit.activity().stream().filter(e->e.getAction().equals("DELETE")).count());
        assertNotNull(visit.timing().total());
        assertEquals(new TruckArrivals.Totals(1,visit.timing().total()),service.overview("1488",null,1).totals());
        assertEquals(0,service.overview("none",null,0).totals().completed());
        service.report(report);
        big.delete(b); big.flush();
        var replacement = new CompanySmallTruck(); replacement.setTruck(truck); replacement.setDate(LocalDate.now());
        replacement.setTotalOilsChange(12d); small.saveAndFlush(replacement);
        var history = service.history("",null,0).getContent();
        assertEquals(2,history.size());
        assertNull(history.get(1).trip());
        assertTrue(history.get(1).timing().closed());
        assertEquals(replacement.getId(),history.get(0).trip().id());
    }
}
