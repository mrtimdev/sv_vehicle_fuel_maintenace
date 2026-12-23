package sv.timdev.service;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;
import sv.timdev.entity.*;
import sv.timdev.enums.*;
import sv.timdev.repository.*;

class TruckMaintenanceGarageNotificationTest {
    final ApplicationSettingService settings=mock(ApplicationSettingService.class);
    final TruckMaintenanceHistoryRepository histories=mock(TruckMaintenanceHistoryRepository.class);
    final TelegramSettingRepository telegram=mock(TelegramSettingRepository.class);
    final RestTemplate rest=mock(RestTemplate.class);
    final TruckMaintenanceRepository maintenance=mock(TruckMaintenanceRepository.class);
    final Map<Long,TruckMaintenanceHistory> stored=new HashMap<>();
    final TruckMaintenanceGarageNotificationService service=new TruckMaintenanceGarageNotificationService(settings,histories,telegram,rest,maintenance);
    void enable(){when(settings.arrivalReminderMinutes()).thenReturn(5);when(settings.allowTruckMaintenanceStatus()).thenReturn(true);when(maintenance.lockSelected(anyList())).thenAnswer(call->{List<Long> ids=call.getArgument(0);return ids.stream().map(id->stored.get(id).getTruckMaintenance()).toList();});}
    TruckMaintenance record(TruckMaintenanceType type){var r=new TruckMaintenance();var t=new Truck();t.setId(1L);t.setLicensePlate("GARAGE-1");r.setTruck(t);r.setMaintenanceType(type);r.setId((long)type.ordinal()+1);var h=new TruckMaintenanceHistory();h.setTruckMaintenance(r);h.setTruck(t);h.setMaintenanceType(type);stored.put(r.getId(),h);when(histories.lockByTruckMaintenanceId(r.getId())).thenReturn(Optional.of(h));return r;}
    TelegramSetting target(TelegramNotificationType type){var t=new TelegramSetting();t.setNotificationType(type);t.setBotToken("test-token");t.setChatId("123");return t;}
    @Test void sendsBothClosedTypesOnlyToMaintenanceTelegramWithGarageTime(){
        enable();var grease=record(TruckMaintenanceType.GREASING);var oil=record(TruckMaintenanceType.ENGINE_OIL_CHANGE);when(histories.findCurrentClosed(1L)).thenReturn(List.of(grease,oil));
        when(telegram.findByIsActiveTrue()).thenReturn(List.of(target(TelegramNotificationType.GENERAL),target(TelegramNotificationType.TRUCK_MAINTENANCE)));
        when(rest.postForObject(anyString(),any(),eq(Map.class))).thenReturn(Map.of("ok",true,"result",Map.of("message_id",11)));
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken("sambath", "pass", List.of()));
        try {
            service.notifyArrival(1L);
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }
        var body=org.mockito.ArgumentCaptor.forClass(Map.class);verify(rest).postForObject(eq("https://api.telegram.org/bottest-token/sendMessage"),body.capture(),eq(Map.class));
        String text=(String)body.getValue().get("text");assertTrue(text.contains("បាញ់ខ្លាញ់ / ប្ដូរប្រេងម៉ាស៊ីន"));
        assertFalse(text.contains("🔔"));assertFalse(text.contains("លើកទី"));
        assertTrue(text.startsWith("🚚 រថយន្ត GARAGE-1 បានមកដល់ហ្គារ៉ាសចាក់ប្រេង\n"));
        assertTrue(text.contains("អ្នកជូនដំណឹង៖ sambath\n\n📨 ផ្ញើនៅ៖ "));
        int footer = text.indexOf("📨");
        assertEquals(List.of(Map.of("type","code","offset",text.indexOf("GARAGE-1"),"length","GARAGE-1".length()),
                Map.of("type","italic","offset",footer,"length",text.length()-footer)),
                body.getValue().get("entities"));
        assertEquals(1,GarageReminders.forCycle(stored.values()).lines().size());
        assertTrue(text.contains("GARAGE-1"));verify(histories,never()).save(any());assertTrue(stored.values().stream().allMatch(h->h.getGarageArrivedAt()!=null));
    }
    @Test void disabledSettingAndNoClosedMaintenanceNeverSend(){
        assertThrows(ResponseStatusException.class,()->service.notifyArrival(1L));verifyNoInteractions(histories,telegram,rest);enable();assertThrows(ResponseStatusException.class,()->service.notifyArrival(1L));verifyNoInteractions(telegram,rest);
    }
    @Test void missingDestinationAndTelegramFailureAreReported(){
        enable();var current=record(TruckMaintenanceType.GREASING);when(histories.findCurrentClosed(1L)).thenReturn(List.of(current));assertThrows(ResponseStatusException.class,()->service.notifyArrival(1L));verifyNoInteractions(rest);
        when(telegram.findByIsActiveTrue()).thenReturn(List.of(target(TelegramNotificationType.TRUCK_MAINTENANCE)));when(rest.postForObject(anyString(),any(),eq(Map.class))).thenReturn(Map.of("ok",false));assertEquals(502,assertThrows(ResponseStatusException.class,()->service.notifyArrival(1L)).getStatusCode().value());
    }
    @Test void repeatNotificationReturnsSavedArrivalWithoutSendingAgain(){
        enable();var record=record(TruckMaintenanceType.GREASING);when(histories.findCurrentClosed(1L)).thenReturn(List.of(record));when(telegram.findByIsActiveTrue()).thenReturn(List.of(target(TelegramNotificationType.TRUCK_MAINTENANCE)));when(rest.postForObject(anyString(),any(),eq(Map.class))).thenReturn(Map.of("ok",true,"result",Map.of("message_id",11)));
        var first=service.notifyArrival(1L);var second=service.notifyArrival(1L);assertEquals(first.arrivedAt(),second.arrivedAt());verify(rest,times(1)).postForObject(anyString(),any(),eq(Map.class));
    }
    @Test void failedSendDoesNotConsumeNotificationAndPartialDeliveryDoes(){
        enable();var record=record(TruckMaintenanceType.GREASING);when(histories.findCurrentClosed(1L)).thenReturn(List.of(record));var target=target(TelegramNotificationType.TRUCK_MAINTENANCE);when(telegram.findByIsActiveTrue()).thenReturn(List.of(target));when(rest.postForObject(anyString(),any(),eq(Map.class))).thenReturn(Map.of("ok",false));
        assertThrows(ResponseStatusException.class,()->service.notifyArrival(1L));assertNull(stored.get(record.getId()).getGarageArrivedAt());
        when(telegram.findByIsActiveTrue()).thenReturn(List.of(target,target( TelegramNotificationType.TRUCK_MAINTENANCE)));when(rest.postForObject(anyString(),any(),eq(Map.class))).thenReturn(Map.of("ok",true,"result",Map.of("message_id",11)),Map.of("ok",false));var notice=service.notifyArrival(1L);assertTrue(notice.partial());assertNotNull(stored.get(record.getId()).getGarageArrivedAt());
        clearInvocations(rest);service.notifyArrival(1L);verifyNoInteractions(rest);
    }
    @Test void legacyArrivalIsNotACountedReminderAndKeepsItsTime() {
        enable();
        var row = record(TruckMaintenanceType.GREASING);
        var h = stored.get(row.getId());
        var arrival = java.time.LocalDateTime.of(2026,11,18,12,44,29);
        h.setGarageArrivedAt(arrival);
        assertTrue(GarageReminders.forCycle(List.of(h)).times().isEmpty());
        when(histories.findCurrentClosed(1L)).thenReturn(List.of(row));
        var target = target(TelegramNotificationType.TRUCK_MAINTENANCE);
        target.setMessageTemplateKm("{plate} លើកទី {reminderNumber} · {arrivalTime}");
        when(telegram.findByIsActiveTrue()).thenReturn(List.of(target));
        when(rest.postForObject(anyString(),any(),eq(Map.class))).thenReturn(Map.of("ok",true,"result",Map.of("message_id",33)));
        var notice = service.notifyArrival(1L);
        var body = org.mockito.ArgumentCaptor.forClass(Map.class);
        verify(rest).postForObject(anyString(),body.capture(),eq(Map.class));
        assertEquals("GARAGE-1 លើកទី ១ · 18 Nov 2026, 12:44:29 PM",body.getValue().get("text"));
        assertEquals(arrival,notice.arrivedAt());
        assertEquals(1,notice.history().size());
        assertFalse(body.getValue().containsKey("reply_parameters"));
    }

    @Test void customTemplateSupportsSenderAndRejectsUnknownFields() {
        var setting = target(TelegramNotificationType.TRUCK_MAINTENANCE);
        var time = java.time.LocalDateTime.of(2026,12,23,0,4,1);
        setting.setMessageTemplateKm("🚚 {plate} · {maintenanceType} · {reminderNumber} · អ្នកជូនដំណឹង៖ {sender} · {sentAt}");
        GarageMessage.validate(setting);
        assertEquals("🚚 3E-4081 · បាញ់ខ្លាញ់ · ១២ · អ្នកជូនដំណឹង៖ sambath · 23 Dec 2026, 12:04:01 AM",
                GarageMessage.render(setting,"3E-4081","បាញ់ខ្លាញ់",time,time,"sambath",12).text());
        setting.setMessageTemplateKm("{plate} {bad}");
        assertThrows(IllegalArgumentException.class,()->GarageMessage.validate(setting));
        setting.setMessageTemplateKm("{sender}");
        assertThrows(IllegalArgumentException.class,()->GarageMessage.validate(setting));
        setting.setMessageTemplateKm(" ");
        GarageMessage.validate(setting);
        assertEquals(GarageMessage.KM,setting.getMessageTemplateKm());
    }

    @Test void chainsEachChatAndEnforcesConfiguredInterval() {
        enable();
        when(settings.arrivalReminderMinutes()).thenReturn(2);
        var row = record(TruckMaintenanceType.GREASING);
        when(histories.findCurrentClosed(1L)).thenReturn(List.of(row));
        var a = target(TelegramNotificationType.TRUCK_MAINTENANCE);
        var b = target(TelegramNotificationType.TRUCK_MAINTENANCE);
        a.setMessageTemplateKm("{plate} លើកទី {reminderNumber}");
        b.setChatId("456");
        when(telegram.findByIsActiveTrue()).thenReturn(List.of(a,b));
        var calls = new ArrayList<Map<String,Object>>();
        when(rest.postForObject(anyString(),any(),eq(Map.class))).thenAnswer(invocation -> {
            calls.add(invocation.getArgument(1));
            return Map.of("ok",true,"result",Map.of("message_id",calls.size()));
        });
        var h = stored.get(row.getId());
        for (int round=0; round<3; round++) {
            var notice = service.notifyArrival(1L);
            assertEquals(round+1,notice.history().size());
            assertTrue(notice.waitSeconds() <= 120 && notice.waitSeconds() > 115);
            assertTrue(service.notifyArrival(1L).coolingDown());
            assertEquals(2*(round+1),calls.size());
            for (int i=round*2; i<round*2+2; i++) {
                if (round==0) assertFalse(calls.get(i).containsKey("reply_parameters"));
                else assertEquals(Map.of("message_id",(long)i-1,"allow_sending_without_reply",false),calls.get(i).get("reply_parameters"));
            }
            h.setGarageArrivedAt(h.getGarageArrivedAt().minusMinutes(3));
            h.setGarageDeliveries(h.getGarageDeliveries().stream().map(d ->
                new TruckMaintenanceHistory.GarageDelivery(d.sentAt().minusMinutes(3),d.sender(),d.chatId(),d.messageId(),d.cycle()))
                .collect(java.util.stream.Collectors.toSet()));
        }
        assertTrue(calls.get(4).get("text").toString().contains("លើកទី ៣"));
    }
}
