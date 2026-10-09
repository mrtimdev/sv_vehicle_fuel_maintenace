package sv.timdev.service;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestTemplate;
import sv.timdev.entity.*;
import sv.timdev.repository.*;
import sv.timdev.enums.TelegramNotificationType;
class TruckMaintenanceTelegramNotifierTest {
 @Test void routesToOwnTypeAndRepliesOnlyInSameChat(){
  var settings=mock(TelegramSettingRepository.class);var records=mock(TruckMaintenanceRepository.class);var rest=mock(RestTemplate.class);
  var f=new TruckMaintenance();f.setId(1L);when(records.lockById(1L)).thenReturn(Optional.of(f));
  var general=new TelegramSetting();general.setChatId("general");var fats=new TelegramSetting();fats.setId(2L);fats.setNotificationType(TelegramNotificationType.TRUCK_MAINTENANCE);fats.setBotToken("test-token");fats.setChatId("123");when(settings.findByIsActiveTrue()).thenReturn(List.of(general,fats));
  when(rest.postForObject(anyString(),any(),eq(Map.class))).thenReturn(Map.of("ok",true,"result",Map.of("message_id",42)));
  var notifier=new TruckMaintenanceTelegramNotifier(settings,records,rest);var event=new TruckMaintenanceService.Opened(1L,"3F-1488","Overdue",LocalDate.of(2026,10,7),"operator");
  notifier.opened(event);var captor=org.mockito.ArgumentCaptor.forClass(Map.class);verify(rest).postForObject(eq("https://api.telegram.org/bottest-token/sendMessage"),captor.capture(),eq(Map.class));assertFalse(captor.getValue().containsKey("reply_parameters"));assertEquals(42,f.getTelegramMessageId());
  clearInvocations(rest);notifier.opened(event);verify(rest).postForObject(anyString(),captor.capture(),eq(Map.class));assertTrue(captor.getValue().containsKey("reply_parameters"));
  fats.setChatId("456");clearInvocations(rest);notifier.opened(event);verify(rest).postForObject(anyString(),captor.capture(),eq(Map.class));assertFalse(captor.getValue().containsKey("reply_parameters"));
 }
 @Test void sendFailureDoesNotThrow(){var settings=mock(TelegramSettingRepository.class);var records=mock(TruckMaintenanceRepository.class);var rest=mock(RestTemplate.class);var f=new TruckMaintenance();when(records.lockById(1L)).thenReturn(Optional.of(f));var setting=new TelegramSetting();setting.setNotificationType(TelegramNotificationType.TRUCK_MAINTENANCE);setting.setChatId("123");when(settings.findByIsActiveTrue()).thenReturn(List.of(setting));when(rest.postForObject(anyString(),any(),eq(Map.class))).thenThrow(new RuntimeException("offline"));assertDoesNotThrow(()->new TruckMaintenanceTelegramNotifier(settings,records,rest).opened(new TruckMaintenanceService.Opened(1L,"plate","reason",LocalDate.now(),"u")));verify(records,never()).save(any());}
}
