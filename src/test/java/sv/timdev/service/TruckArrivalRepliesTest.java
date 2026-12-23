package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.*;
import org.springframework.data.domain.AuditorAware;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import sv.timdev.dto.Measurement;
import sv.timdev.dto.Status;
import sv.timdev.entity.*;
import sv.timdev.enums.TruckSize;
import sv.timdev.listener.AuditListener;
import sv.timdev.repository.*;

@DataJpaTest(showSql=false,properties={
        "fuel.public-url=http://localhost:8084/",
        "spring.datasource.url=jdbc:h2:mem:arrivalreplies;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE",
        "spring.datasource.driver-class-name=org.h2.Driver","spring.datasource.username=sa","spring.datasource.password=",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect","spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.docker.compose.enabled=false","logging.level.root=WARN"})
@AutoConfigureTestDatabase(replace=AutoConfigureTestDatabase.Replace.NONE)
@org.springframework.test.context.ContextConfiguration(classes=TruckArrivalRepliesTest.Config.class)
@org.springframework.test.context.ActiveProfiles("arrival-replies-test")
@org.springframework.transaction.annotation.Transactional(propagation=org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
class TruckArrivalRepliesTest {
    @Configuration @Profile("arrival-replies-test")
    @org.springframework.boot.autoconfigure.domain.EntityScan(basePackageClasses=Truck.class)
    @org.springframework.data.jpa.repository.config.EnableJpaRepositories(basePackageClasses=TruckRepository.class)
    @org.springframework.data.jpa.repository.config.EnableJpaAuditing
    @Import({TruckArrivals.class,TruckArrivalReplies.class,ApplicationSettingService.class,TruckArrivalTelegram.class,sv.timdev.listener.TruckActivityListener.class})
    static class Config {
        @Bean org.springframework.web.client.RestClient.Builder builder() {
            return org.springframework.web.client.RestClient.builder().requestInterceptor((request,body,chain) -> {
                var json = new com.fasterxml.jackson.databind.ObjectMapper();
                messages.add(json.readTree(body));
                var response = new org.springframework.mock.http.client.MockClientHttpResponse(
                        json.writeValueAsBytes(Map.of("ok",true,"result",Map.of("message_id",100 + messages.size()))),
                        org.springframework.http.HttpStatus.OK);
                response.getHeaders().setContentType(org.springframework.http.MediaType.APPLICATION_JSON);
                return response;
            });
        }
        @Bean TruckQuickLinks quickLinks() { return new TruckQuickLinks("ab".repeat(32)); }
        @Bean AuditorAware<User> auditor() { return () -> Optional.ofNullable(operator); }
    }
    private static User operator;
    @Autowired TruckQuickLinks links;
    @Autowired TruckArrivals service;
    @Autowired TruckRepository trucks;
    @Autowired TruckArrivalRepository arrivals;
    @Autowired UserRepository users;
    @Autowired DestinationRepository destinations;
    @Autowired CompanyTruckRepository big;
    @Autowired CompanySmallTruckRepository small;
    static final List<com.fasterxml.jackson.databind.JsonNode> messages = new ArrayList<>();
    @MockitoBean TruckMaintenanceOperationGate gate;
    @MockitoBean AuditLogService audit;
    @Autowired ApplicationSettingService settings;
    @Autowired TelegramSettingRepository bots;
    @Autowired org.springframework.transaction.support.TransactionTemplate transaction;
    Truck truck;
    TelegramSetting bot;
    Long arrivalId;

    @BeforeEach void setup() {
        new AuditListener().init(audit);
        messages.clear();
        operator = new User(); operator.setUsername(UUID.randomUUID().toString()); users.saveAndFlush(operator);
        bots.deleteAll();
        bot = new TelegramSetting(); bot.setBotToken("123:TEST"); bot.setBotName("arrival"); bot.setChatId("-55");
        bot.setNotificationType(sv.timdev.enums.TelegramNotificationType.TRUCK_NO_PENDING);
        bot.setMessageLanguage(TelegramSetting.Language.EN); bots.saveAndFlush(bot);
        enable(false);
    }

    void enable(boolean value) {
        settings.updateSettings(false,false,false,false,Set.of(),true,value,operator);
        assertEquals(value,settings.getSetting().isArrivalAutoReply());
    }

    void report(TruckSize size) {
        truck = new Truck(); truck.setSize(size); truck.setLicensePlate("T-"+operator.getId()); trucks.saveAndFlush(truck);
        var result = service.report(new TruckArrivals.Report(truck.getId(),size,truck.getLicensePlate(),null,null));
        assertTrue(result.sent());
        arrivalId = result.id();
        assertEquals(1,messages.size());
        assertFalse(messages.get(0).has("reply_parameters"));
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(TruckSize.class)
    void remindersAreNumberedPersistedAndThrottledPerVisit(TruckSize fleet) {
        assertEquals(5,new ApplicationSetting().getArrivalReminderMinutes());
        settings.updateSettings(false,false,false,false,Set.of(),true,false,5,operator);
        report(fleet);
        var repeat = new TruckArrivals.Report(truck.getId(),fleet,null,null,arrivalId);
        var blocked = service.report(repeat);
        assertTrue(blocked.waitSeconds() > 290 && blocked.waitSeconds() <= 300);
        assertEquals(1,messages.size());
        assertTrue(messages.get(0).path("text").asText().contains("ជូនដំណឹងលើកទី ១"));
        transaction.executeWithoutResult(s -> {
            var a = arrivals.findById(arrivalId).orElseThrow();
            a.setNotifiedAt(a.getNotifiedAt().minusMinutes(2));
        });
        assertTrue(service.report(repeat).waitSeconds() > 0);
        settings.updateSettings(false,false,false,false,Set.of(),true,false,1,operator);
        assertEquals(1,settings.getSetting().getArrivalReminderMinutes());
        assertTrue(messages.get(0).path("text").asText().contains("អ្នកជូនដំណឹង៖ " + operator.getUsername()));
        String firstSender = operator.getUsername();
        operator = new User();
        operator.setUsername("second-" + UUID.randomUUID());
        users.saveAndFlush(operator);
        var second = service.report(repeat);
        assertEquals(2,second.notifications().size());
        assertTrue(second.reminderHistory().get(0).endsWith("អ្នកជូនដំណឹង៖ " + firstSender));
        assertTrue(second.reminderHistory().get(1).endsWith("អ្នកជូនដំណឹង៖ " + operator.getUsername()));
        assertTrue(messages.get(1).path("text").asText().contains("អ្នកជូនដំណឹង៖ " + operator.getUsername()));
        var model = new org.springframework.ui.ExtendedModelMap();
        service.candidates(model,fleet,truck.getLicensePlate(),0,20,false);
        var card = (TruckArrivals.Card)((List<?>) model.get("arrivalCards")).get(0);
        assertEquals(2,card.notifications().size());
        assertEquals(second.reminderHistory(),card.reminderHistory());
        assertEquals(second.reminderHistory(),service.report(repeat).reminderHistory());
        assertTrue(card.waitSeconds() > 0 && card.waitSeconds() <= 60);
        assertTrue(messages.get(1).path("text").asText().contains("ជូនដំណឹងលើកទី ២"));
        assertTrue(service.report(repeat).waitSeconds() > 0);
        assertEquals(2,messages.size());
        transaction.executeWithoutResult(s -> {
            var a = arrivals.findById(arrivalId).orElseThrow();
            assertEquals(101L,a.getTelegramMessageId());
            a.getReminderTimes().set(0,a.getReminderTimes().get(0).minusSeconds(65));
        });
        bots.deleteAll();
        assertFalse(service.report(repeat).sent());
        var afterFailure = service.history(truck.getLicensePlate(),fleet,0).getContent().get(0);
        assertEquals(2,afterFailure.notifications().size());
        assertEquals(Map.of(1,firstSender,2,operator.getUsername()),afterFailure.notificationSenders());
        bot.setId(null);
        bots.saveAndFlush(bot);
        assertTrue(service.report(repeat).sent());
        assertTrue(messages.get(2).path("text").asText().contains("ជូនដំណឹងលើកទី ៣"));
        for (int i = 1; i < 3; i++) {
            var reminder = messages.get(i);
            assertEquals(100L + i,reminder.at("/reply_parameters/message_id").asLong());
            assertFalse(reminder.at("/reply_parameters/allow_sending_without_reply").asBoolean(true));
        }
        var saved = arrivals.findById(arrivalId).orElseThrow();
        assertEquals(101L,saved.getTelegramMessageId());
        assertEquals(103L,saved.getLatestReminderMessageId());
        var visits = service.history(truck.getLicensePlate(),fleet,0);
        assertEquals(1,visits.getTotalElements());
        assertEquals(3,visits.getContent().get(0).notifications().size());
        assertEquals(Map.of(1,firstSender,2,operator.getUsername(),3,operator.getUsername()),
                visits.getContent().get(0).notificationSenders());
        settings.updateSettings(false,false,false,false,Set.of(),true,false,5,operator);
    }

    @Test void remindersCannotReplyToAnUnrelatedChat() {
        report(TruckSize.BIG);
        transaction.executeWithoutResult(s -> {
            var a = arrivals.findById(arrivalId).orElseThrow();
            a.setNotifiedAt(a.getNotifiedAt().minusHours(1));
        });
        bot.setChatId("-77");
        bots.saveAndFlush(bot);
        var repeat = new TruckArrivals.Report(truck.getId(),TruckSize.BIG,null,null,arrivalId);
        var result = service.report(repeat);
        assertFalse(result.sent());
        assertEquals(1,result.notifications().size());
        assertEquals(1,messages.size());
    }

    Destination destination() {
        var d = new Destination(); d.setTruck(truck); d.setCode("A"); d.setName("Port"); d.setDate(LocalDate.now());
        return destinations.saveAndFlush(d);
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"BIG,EN,false","SMALL,EN,false","BIG,KM,false","SMALL,KM,false",
            "BIG,EN,true","SMALL,EN,true","BIG,KM,true","SMALL,KM,true"})
    void repliesToOriginalOnlyAfterCommitThroughCompletion(TruckSize size, TelegramSetting.Language language, boolean custom) {
        enable(true);
        bot.setMessageLanguage(language);
        if (custom) {
            bot.setDestinationTemplateEn("Route: {destination} & {plate}");
            bot.setDestinationTemplateKm("ទីតាំង៖ {destination} & {plate}");
            bot.setFuelTemplateEn("Ready <test> {fleet} #{recordId}");
            bot.setFuelTemplateKm("បង្កើត <test> {fleet} #{recordId}");
            bot.setDeductionTemplateEn("{url} Finished {totalHours}");
            bot.setDeductionTemplateKm("{url} ចប់");
        }
        bots.saveAndFlush(bot);
        report(size);
        transaction.executeWithoutResult(tx -> { destination(); tx.setRollbackOnly(); });
        assertEquals(1,messages.size());
        var stop = destination();
        assertEquals(2,messages.size());
        stop.setName("Corrected"); destinations.saveAndFlush(stop);
        assertEquals(2,messages.size());
        Long recordId;
        if (size == TruckSize.BIG) {
            var r = new CompanyTruck(); r.setTruck(truck); r.setDate(LocalDate.now()); r.setDestination(stop);
            r.setMeasurement(Measurement.MILD); r.setTotalOilsChange(12d); big.saveAndFlush(r);
            recordId = r.getId();
            assertEquals(3,messages.size());
            r.setStatus(Status.DEDUCTED); r.setDeductedAt(LocalDateTime.now()); big.save(r);
            r.setTotalDestination("Edit"); big.save(r);
        } else {
            var r = new CompanySmallTruck(); r.setTruck(truck); r.setDate(LocalDate.now()); r.setTotalOilsChange(12d);
            r.markImported(); small.saveAndFlush(r);
            recordId = r.getId();
            assertEquals(3,messages.size());
            r.setStatus(Status.DEDUCTED); r.setDeductedAt(LocalDateTime.now()); small.save(r);
            r.setTotalDestination("Edit"); small.save(r);
        }
        assertEquals(4,messages.size());
        for (var reply : messages.subList(1,4)) {
            assertEquals("-55",reply.path("chat_id").asText());
            assertEquals(101,reply.at("/reply_parameters/message_id").asInt());
            assertFalse(reply.at("/reply_parameters/allow_sending_without_reply").asBoolean(true));
        }
        boolean en = language == TelegramSetting.Language.EN;
        boolean smallFleet = size == TruckSize.SMALL;
        var texts = messages.stream().map(m -> m.path("text").asText()).toList();
        var icons = List.of("🚚","📍","⛽","✅");
        for (int i=0;i<4;i++) {
            assertTrue(texts.get(i).startsWith(icons.get(i)));
            assertTrue(texts.get(i).contains(en ? "<i>Sent at: " : "<i>📨 ផ្ញើនៅ៖ "));
            assertTrue(texts.get(i).endsWith("</i>"));
            if (!custom || i < 2)
                assertTrue(texts.get(i).contains("<code>" + truck.getLicensePlate() + "</code>"));
            assertEquals("HTML",messages.get(i).path("parse_mode").asText());
        }
        assertFalse(texts.get(1).contains("href"));
        assertTrue(texts.get(1).contains("Port"));
        if (custom) {
            assertTrue(texts.get(1).contains(en ? "Route: Port &amp;" : "ទីតាំង៖ Port &amp;"));
            assertTrue(texts.get(2).contains(en ? "Ready &lt;test&gt;" : "បង្កើត &lt;test&gt;"));
            assertTrue(texts.get(3).contains(en ? "Finished" : "ចប់"));
        } else {
            assertTrue(texts.get(2).contains(en ? "fuel record" : "កំណត់ត្រាប្រេង"));
            assertTrue(texts.get(3).contains(en ? "Final total hours" : "ម៉ោងសរុប"));
        }
        assertTrue(texts.get(3).contains("00:00:"));
        for (String text : texts.subList(2,4)) {
            String prefix = "http://127.0.0.1:8084/" + (smallFleet ? "company-small-trucks/" : "company-trucks/");
            var anchor = java.util.regex.Pattern.compile("<a href=\"" + java.util.regex.Pattern.quote(prefix)
                    + "([A-Za-z0-9_-]{48})/details[?]quickView=true\">([^<]+)</a>").matcher(text);
            assertTrue(anchor.find(),text);
            assertEquals(en ? "Open quick view ↗" : "មើលព័ត៌មានលម្អិត ↗",anchor.group(2));
            String token = anchor.group(1);
            assertEquals(recordId,links.decode(smallFleet,token));
            assertThrows(org.springframework.web.server.ResponseStatusException.class,()->links.decode(!smallFleet,token));
            assertFalse(anchor.find());
        }
        var saved = arrivals.findById(arrivalId).orElseThrow();
        assertEquals(102L,saved.getDestinationReplyId());
        assertEquals(103L,saved.getFuelReplyId());
        assertEquals(104L,saved.getDeductionReplyId());
    }

    @Test void khmerDirectDeductionWithoutDestinationAndDuplicateEvent() {
        enable(true);
        bot.setMessageLanguage(TelegramSetting.Language.KM);
        bots.saveAndFlush(bot);
        report(TruckSize.SMALL);
        var r = new CompanySmallTruck(); r.setTruck(truck); r.setDate(LocalDate.now());
        r.setTotalOilsChange(10d); r.setStatus(Status.DEDUCTED);
        r.setDeductedAt(LocalDateTime.now().plusHours(1)); small.saveAndFlush(r);
        assertEquals(3,messages.size());
        assertTrue(messages.get(1).path("text").asText().contains("រថយន្តតូច"));
        assertTrue(messages.get(2).path("text").asText().contains("ម៉ោងសរុប"));
        r.setStatus(Status.PENDING); small.saveAndFlush(r);
        r.setStatus(Status.DEDUCTED); small.saveAndFlush(r);
        assertEquals(3,messages.size());
    }

    @Test void switchingOffMidVisitStopsFollowUps() {
        enable(true);
        report(TruckSize.BIG);
        destination();
        assertEquals(2,messages.size());
        enable(false);
        var r = new CompanyTruck(); r.setTruck(truck); r.setDate(LocalDate.now());
        r.setMeasurement(Measurement.MILD); r.setTotalOilsChange(12d); big.saveAndFlush(r);
        assertEquals(2,messages.size());
    }

    @Test void disabledAndChangedChatCannotSend() {
        assertFalse(new ApplicationSetting().isArrivalAutoReply());
        report(TruckSize.BIG);
        destination();
        assertEquals(1,messages.size());
        enable(true);
        bot.setChatId("-77"); bots.saveAndFlush(bot);
        var r = new CompanyTruck(); r.setTruck(truck); r.setDate(LocalDate.now());
        r.setMeasurement(Measurement.MILD); r.setTotalOilsChange(12d); big.saveAndFlush(r);
        assertEquals(1,messages.size());
    }
}
