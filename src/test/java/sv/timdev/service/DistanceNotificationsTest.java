package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import sv.timdev.entity.*;
import sv.timdev.enums.TelegramNotificationType;
import sv.timdev.repository.*;

class DistanceNotificationsTest {
    final TelegramSettingRepository bots = mock(TelegramSettingRepository.class);
    final DistanceSyncLogRepository logs = mock(DistanceSyncLogRepository.class);
    final FuelDistanceDeliveryRepository deliveries = mock(FuelDistanceDeliveryRepository.class);
    final TelegramSetting target = new TelegramSetting();
    final AtomicInteger calls = new AtomicInteger();
    String text;
    int parentId;
    String confirmation = "{\"ok\":true,\"result\":{\"message_id\":77}}";
    HttpStatus response = HttpStatus.OK;
    boolean missing;
    boolean created = true;

    final RestClient.Builder builder = RestClient.builder().requestInterceptor((request, body, execution) -> {
        calls.incrementAndGet();
        assertEquals("https://api.telegram.org/bot123:TEST/sendMessage", request.getURI().toString());
        var json = new ObjectMapper().readTree(body);
        assertEquals("-55",json.get("chat_id").asText());
        assertEquals("HTML",json.get("parse_mode").asText());
        text = json.get("text").asText();
        parentId = json.path("reply_parameters").path("message_id").asInt();
        var reply = new MockClientHttpResponse(confirmation.getBytes(StandardCharsets.UTF_8), response);
        reply.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        return reply;
    });
    final TruckQuickLinks links = new TruckQuickLinks("ab".repeat(32));
    final DistanceNotifications notices = new DistanceNotifications(bots,logs,builder,"https://fuel.test/",links,"http://localhost:8082/");
    final FuelDistanceSync sender = new FuelDistanceSync(deliveries,mock(ApplicationSettingService.class),
            notices,true,"secret","http://localhost") {
        @Override Receipt postTrip(Trip trip, boolean remove) { return post(trip); }
        @Override Receipt post(Trip trip) {
            if (missing) throw new HttpClientErrorException(HttpStatus.NOT_FOUND);
            return new Receipt(trip.recordKey(), 22L, created, 1500d, 3500d, -150d);
        }
    };

    DistanceNotificationsTest() {
        target.setNotificationType(TelegramNotificationType.TRUCK_DISTANCE_SYNC);
        target.setBotToken("123:TEST");
        target.setChatId("-55");
        when(bots.findByIsActiveTrue()).thenReturn(List.of(new TelegramSetting(),target));
    }

    FuelDistanceSync.Result send(String key) {
        return sender.send(new FuelDistanceSync.Trip(key,"3H<&",LocalDate.now(),500));
    }

    @Test void postsBilingualTotalsToOnlyTheDistanceBot() {
        target.setMessageLanguage(TelegramSetting.Language.EN);
        assertEquals(FuelDistanceSync.Result.SYNCED,send("BIG-42"));
        assertTrue(text.startsWith("""
                🔔 Distance of 3H&lt;&amp; synced

                📌 Current KM: 1000 + 500 = 1500 KM

                ⚙️ Remaining balance KM (overdue − / remaining +)
                • Engine oil: +3500 KM
                • Greasing: -150 KM

                📋 Synced from: <a href="https://fuel.test/company-trucks/"""));
        checkLink(false);
        target.setMessageLanguage(TelegramSetting.Language.KM);
        send("SMALL-42");
        assertTrue(text.contains("គីឡូនៅសល់"));
        assertTrue(text.contains("1000 + 500 = 1500 KM"));
        assertTrue(text.startsWith("🔔"));
        checkLink(true);
        target.setMessageTemplateKm("ចម្ងាយ {plate} {distanceKm} <safe>");
        send("BIG-43");
        assertEquals("ចម្ងាយ 3H&lt;&amp; 500 &lt;safe&gt;",text.lines().findFirst().orElseThrow());
        target.setMessageLanguage(TelegramSetting.Language.EN);
        target.setMessageTemplateEn("Mileage {currentKm}");
        send("BIG-44");
        assertTrue(text.startsWith("Mileage 1500\n\n<i>Sent at: "));
        assertEquals(4,calls.get());
        verifyNoInteractions(logs);
    }

    private void checkLink(boolean small) {
        String prefix = "https://fuel.test/" + (small ? "company-small-trucks/" : "company-trucks/");
        assertTrue(text.contains("<a href=\"" + prefix));
        String label = small ? "មើលព័ត៌មានលម្អិត" : "Open quick view";
        assertTrue(text.contains("/details?quickView=true\">" + label + " ↗</a>\n\n<i>Sent at: "));
        assertTrue(text.endsWith("</i>"));
        String token = text.substring(text.indexOf(prefix) + prefix.length(), text.indexOf("/details?"));
        assertEquals(42, links.decode(small, token));
    }

    @Test void localLinksUseTelegramCompatibleHostInBothFleets() {
        var local = new DistanceNotifications(bots, logs, builder, "http://localhost:8084/", links, "http://localhost:8082");
        target.setMessageLanguage(TelegramSetting.Language.EN);
        target.setMessageTemplateEn("Source <tag> {url}");
        for (boolean small : new boolean[]{true, false}) {
            String key = small ? "SMALL-5377" : "BIG-16846";
            local.confirmed(new FuelDistanceSync.Trip(key, "TEST", LocalDate.now(), 10),
                    new FuelDistanceSync.Receipt(key, 1L, true, 100d, 20d, 30d));
            String path = small ? "company-small-trucks" : "company-trucks";
            String prefix = "Source &lt;tag&gt; <a href=\"http://127.0.0.1:8084/" + path + "/";
            assertTrue(text.startsWith(prefix));
            String token = text.substring(prefix.length(), text.indexOf("/details?quickView=true\">Open quick view ↗</a>"));
            assertEquals(small ? 5377L : 16846L, links.decode(small, token));
        }
        assertEquals(2, calls.get());
        verifyNoInteractions(logs);
    }

    @Test void upgradesOnlyOriginalDefaultsWithBrowserLineEndings() {
        target.setMessageTemplateEn("""
                Distance of {plate} synced
                Current KM: {previousKm} + {distanceKm} = {currentKm} KM
                Remaining balance KM (overdue − / remaining +)
                Engine oil: {oilKm} KM
                Greasing: {greaseKm} KM
                Synced from: {url}""".replace("\n", "\r\n"));
        assertEquals(DistanceMessage.EN, DistanceMessage.template(target, true));
        target.setMessageTemplateEn("Custom {plate}");
        assertEquals("Custom {plate}", DistanceMessage.template(target, true));
    }

    @Test void noDuplicateOrGeneralChatNotifications() {
        created = false;
        send("BIG-9");
        created = true;
        when(deliveries.existsByRecordKeyAndDistanceIdIsNotNull("BIG-10")).thenReturn(true);
        send("BIG-10");
        when(bots.findByIsActiveTrue()).thenReturn(List.of(new TelegramSetting()));
        send("SMALL-9");
        assertEquals(0,calls.get());
    }

    @Test void failuresAreVisibleWithoutLeakingTokensOrReversingMileage() {
        missing = true;
        assertEquals(FuelDistanceSync.Result.FAILED,send("SMALL-5"));
        verify(logs).save(argThat(row -> row.getIssue().contains("Truck not found")
                && row.getRecordKey().equals("SMALL-5") && row.getPlate().equals("3H<&")));
        assertEquals(0,calls.get());
        missing = false;
        response = HttpStatus.FORBIDDEN;
        assertEquals(FuelDistanceSync.Result.SYNCED,send("SMALL-5"));
        verify(deliveries).save(argThat(row -> row.getDistanceId() == 22L));
        verify(logs).save(argThat(row -> row.getIssue().contains("403") && !row.getIssue().contains("123:TEST")));
    }

    @Test void validatesAndUpdatesBothTemplates() {
        var service = new TelegramSettingService();
        org.springframework.test.util.ReflectionTestUtils.setField(service,"repository",bots);
        var saved = new TelegramSetting();
        when(bots.findById(1L)).thenReturn(java.util.Optional.of(saved));
        target.setBotName("Distance");
        target.setMessageLanguage(TelegramSetting.Language.EN);
        target.setMessageTemplateKm("ឡាន {plate}");
        target.setMessageTemplateEn("Trip {plate}");
        target.setDistanceReminderEnabled(true);
        target.setDistanceReminderKm("{plate} {alerts}");
        target.setDistanceReminderEn("Check {currentKm}");
        service.updateSetting(1L,target);
        assertTrue(saved.isDistanceReminderEnabled());
        assertEquals(target.getDistanceReminderKm(), saved.getDistanceReminderKm());
        assertEquals(target.getDistanceReminderEn(), saved.getDistanceReminderEn());
        target.setDistanceReminderKm("{unknown}");
        assertThrows(IllegalArgumentException.class, () -> service.saveSetting(target));
        target.setDistanceReminderKm(null);
        assertEquals(target.getMessageTemplateEn(),saved.getMessageTemplateEn());
        assertEquals(target.getMessageTemplateKm(),saved.getMessageTemplateKm());
        assertEquals(TelegramSetting.Language.EN,saved.getMessageLanguage());
        target.setMessageTemplateKm("{kmTypo}");
        assertThrows(IllegalArgumentException.class, () -> service.saveSetting(target));
    }

    @Test void repliesOnlyToNewFuelTripsWhenEnabled() {
        sender.reconcile("BIG-2", "B", LocalDate.now(), 5d);
        assertEquals(1, calls.get());
        target.setDistanceReminderEnabled(true);
        send("BIG-3");
        assertEquals(2, calls.get());
        sender.reconcile("SMALL-4", "S<&", LocalDate.now(), 5d);
        assertEquals(4, calls.get());
        assertEquals(77, parentId);
        assertTrue(text.contains("<code>S&lt;&amp;</code>"));
        assertTrue(text.contains(">បាញ់ខ្លាញ់</a> · លើសគីឡូ 150 KM"));
        assertFalse(text.contains("ប្ដូរប្រេងម៉ាស៊ីន"));
        created = false;
        sender.reconcile("SMALL-4", "S", LocalDate.now(), 6d);
        assertEquals(4, calls.get());
    }

    @Test void balancesMatchMaintenancePagesAndBothServicesShareOneReply() {
        target.setDistanceReminderEnabled(true);
        target.setMessageLanguage(TelegramSetting.Language.EN);
        target.setDistanceReminderEn("Test <& {plate} {currentKm}");
        var trip = new FuelDistanceSync.Trip("BIG-88", "ABC", LocalDate.now(), 5d);
        notices.confirmedTrip(trip, new FuelDistanceSync.Receipt("BIG-88",1L,true,100d,500.01,600d));
        assertEquals(1, calls.get());
        notices.confirmedTrip(trip, new FuelDistanceSync.Receipt("BIG-88",2L,true,100d,0d,500d));
        assertEquals(3, calls.get());
        assertTrue(text.contains("Test &lt;&amp; <code>ABC</code> 100"));
        assertTrue(text.contains(">Greasing</a> · Warning · 500 KM remaining"));
        assertTrue(text.contains(">Engine oil change</a> · Warning · 0 KM remaining"));
        notices.confirmedTrip(trip, new FuelDistanceSync.Receipt("BIG-88",3L,true,100d,-0.01,1d));
        assertEquals(5, calls.get());
        assertTrue(text.contains(">Engine oil change</a> · Danger · overdue by 0.01 KM"));
        assertTrue(text.contains(">Greasing</a> · Warning"));
    }

    @Test void maintenanceLinksUseTheSyncedPlateAndReplaceOnlyTheReminderFooter() {
        target.setDistanceReminderEnabled(true);
        var trip = new FuelDistanceSync.Trip("BIG-17441", "3B-5196", LocalDate.now(), 10d);
        var receipt = new FuelDistanceSync.Receipt("BIG-17441",28761L,true,88129d,81d,-252d);
        notices.confirmedTrip(trip, receipt);
        String base = "http://127.0.0.1:8082/admin/trucks/";
        String filter = "?page=0&amp;licensePlate=3B-5196&amp;truckStatus=&amp;maintenanceStatus=&amp;groupName=&amp;size=100";
        assertTrue(text.contains("🔴 <a href=\"" + base + "shoot/fats" + filter + "\">បាញ់ខ្លាញ់</a>"));
        assertTrue(text.contains("🟡 <a href=\"" + base + "change/oils" + filter + "\">ប្ដូរប្រេងម៉ាស៊ីន</a>"));
        assertFalse(text.contains("quickView") || text.contains("📋") || text.contains("មើលព័ត៌មានលម្អិត"));
        target.setDistanceReminderKm("Custom {plate} {alerts}\n📋 {url}");
        notices.confirmedTrip(new FuelDistanceSync.Trip("SMALL-7", "A &+1", LocalDate.now(), 1d),receipt);
        assertTrue(text.contains("licensePlate=A%20%26%2B1&amp;"));
        assertFalse(text.contains("quickView") || text.contains("📋"));
        notices.confirmed(trip, receipt);
        assertTrue(text.contains("quickView=true"));
    }

    @Test void missingParentDoesNotSendStandaloneReminder() {
        target.setDistanceReminderEnabled(true);
        confirmation = "{\"ok\":true}";
        assertEquals(FuelDistanceSync.Result.SYNCED, sender.reconcile("BIG-8","A",LocalDate.now(),1d));
        assertEquals(1,calls.get());
        verify(logs).save(argThat(row -> row.getIssue().contains("no message ID")));
    }
}
