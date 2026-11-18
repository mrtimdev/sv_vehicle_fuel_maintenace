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
    void enable(){when(settings.allowTruckMaintenanceStatus()).thenReturn(true);when(maintenance.lockSelected(anyList())).thenAnswer(call->{List<Long> ids=call.getArgument(0);return ids.stream().map(id->stored.get(id).getTruckMaintenance()).toList();});}
    TruckMaintenance record(TruckMaintenanceType type){var r=new TruckMaintenance();var t=new Truck();t.setId(1L);t.setLicensePlate("GARAGE-1");r.setTruck(t);r.setMaintenanceType(type);r.setId((long)type.ordinal()+1);var h=new TruckMaintenanceHistory();h.setTruckMaintenance(r);h.setTruck(t);h.setMaintenanceType(type);stored.put(r.getId(),h);when(histories.lockByTruckMaintenanceId(r.getId())).thenReturn(Optional.of(h));return r;}
    TelegramSetting target(TelegramNotificationType type){var t=new TelegramSetting();t.setNotificationType(type);t.setBotToken("test-token");t.setChatId("123");return t;}
    @Test void sendsBothClosedTypesOnlyToMaintenanceTelegramWithGarageTime(){
        enable();var grease=record(TruckMaintenanceType.GREASING);var oil=record(TruckMaintenanceType.ENGINE_OIL_CHANGE);when(histories.findCurrentClosed(1L)).thenReturn(List.of(grease,oil));
        when(telegram.findByIsActiveTrue()).thenReturn(List.of(target(TelegramNotificationType.GENERAL),target(TelegramNotificationType.TRUCK_MAINTENANCE)));
        when(rest.postForObject(anyString(),any(),eq(Map.class))).thenReturn(Map.of("ok",true));
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken("sambath", "pass", List.of()));
        try {
            service.notifyArrival(1L);
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }
        var body=org.mockito.ArgumentCaptor.forClass(Map.class);verify(rest).postForObject(eq("https://api.telegram.org/bottest-token/sendMessage"),body.capture(),eq(Map.class));
        String text=(String)body.getValue().get("text");assertTrue(text.startsWith("This Truck is on GREASING / ENGINE OIL CHANGE maintenance, arrived at Garage "));assertTrue(text.matches("(?s).*\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2} (AM|PM).*"));assertTrue(text.contains("GARAGE-1"));assertTrue(text.contains("Notified by: sambath"));verify(histories,never()).save(any());assertTrue(stored.values().stream().allMatch(h->h.getGarageArrivedAt()!=null));
    }
    @Test void disabledSettingAndNoClosedMaintenanceNeverSend(){
        assertThrows(ResponseStatusException.class,()->service.notifyArrival(1L));verifyNoInteractions(histories,telegram,rest);enable();assertThrows(ResponseStatusException.class,()->service.notifyArrival(1L));verifyNoInteractions(telegram,rest);
    }
    @Test void missingDestinationAndTelegramFailureAreReported(){
        enable();var current=record(TruckMaintenanceType.GREASING);when(histories.findCurrentClosed(1L)).thenReturn(List.of(current));assertThrows(ResponseStatusException.class,()->service.notifyArrival(1L));verifyNoInteractions(rest);
        when(telegram.findByIsActiveTrue()).thenReturn(List.of(target(TelegramNotificationType.TRUCK_MAINTENANCE)));when(rest.postForObject(anyString(),any(),eq(Map.class))).thenReturn(Map.of("ok",false));assertEquals(502,assertThrows(ResponseStatusException.class,()->service.notifyArrival(1L)).getStatusCode().value());
    }
    @Test void repeatNotificationReturnsSavedArrivalWithoutSendingAgain(){
        enable();var record=record(TruckMaintenanceType.GREASING);when(histories.findCurrentClosed(1L)).thenReturn(List.of(record));when(telegram.findByIsActiveTrue()).thenReturn(List.of(target(TelegramNotificationType.TRUCK_MAINTENANCE)));when(rest.postForObject(anyString(),any(),eq(Map.class))).thenReturn(Map.of("ok",true));
        var first=service.notifyArrival(1L);var second=service.notifyArrival(1L);assertEquals(first.arrivedAt(),second.arrivedAt());verify(rest,times(1)).postForObject(anyString(),any(),eq(Map.class));
    }
    @Test void failedSendDoesNotConsumeNotificationAndPartialDeliveryDoes(){
        enable();var record=record(TruckMaintenanceType.GREASING);when(histories.findCurrentClosed(1L)).thenReturn(List.of(record));var target=target(TelegramNotificationType.TRUCK_MAINTENANCE);when(telegram.findByIsActiveTrue()).thenReturn(List.of(target));when(rest.postForObject(anyString(),any(),eq(Map.class))).thenReturn(Map.of("ok",false));
        assertThrows(ResponseStatusException.class,()->service.notifyArrival(1L));assertNull(stored.get(record.getId()).getGarageArrivedAt());
        when(telegram.findByIsActiveTrue()).thenReturn(List.of(target,target( TelegramNotificationType.TRUCK_MAINTENANCE)));when(rest.postForObject(anyString(),any(),eq(Map.class))).thenReturn(Map.of("ok",true),Map.of("ok",false));var notice=service.notifyArrival(1L);assertTrue(notice.partial());assertNotNull(stored.get(record.getId()).getGarageArrivedAt());
        clearInvocations(rest);service.notifyArrival(1L);verifyNoInteractions(rest);
    }
}
