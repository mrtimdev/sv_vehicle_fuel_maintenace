package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static sv.timdev.enums.TruckMaintenanceStatus.*;
import java.time.LocalDateTime;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.client.RestTemplate;
import sv.timdev.entity.*;
import sv.timdev.enums.*;
import sv.timdev.repository.*;
import sv.timdev.service.TruckMaintenanceService.StatusChanged;

class TruckMaintenanceTelegramNotifierTest {
    private final TelegramSettingRepository settings = mock(TelegramSettingRepository.class);
    private final TruckMaintenanceRepository records = mock(TruckMaintenanceRepository.class);
    private final RestTemplate rest = mock(RestTemplate.class);
    private final TruckMaintenanceTelegramNotifier notifier = new TruckMaintenanceTelegramNotifier(settings, records, rest);
    private final TruckMaintenance record = new TruckMaintenance();
    private final TelegramSetting target = new TelegramSetting();
    private final LocalDateTime time = LocalDateTime.of(2026, 10, 7, 15, 20, 10);

    @BeforeEach void setup() {
        record.setId(1L);
        when(records.lockById(1L)).thenReturn(Optional.of(record));
        var general = new TelegramSetting();
        general.setChatId("general");
        target.setId(2L);
        target.setNotificationType(TelegramNotificationType.TRUCK_MAINTENANCE);
        target.setBotToken("test-token");
        target.setChatId("123");
        when(settings.findByIsActiveTrue()).thenReturn(List.of(general, target));
    }

    private StatusChanged opened(TruckMaintenanceType type) {
        return new StatusChanged(1L, "3F-1488", type, CLOSED, OPENED, "operator", time,
                time.toLocalDate(), "Check <motor> & oil");
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(TruckMaintenanceType.class)
    void repliesAcrossBothTransitionsOnlyInSameChat(TruckMaintenanceType type) {
        when(rest.postForObject(anyString(), any(), eq(Map.class)))
                .thenReturn(Map.of("ok",true,"result",Map.of("message_id",42)))
                .thenReturn(Map.of("ok",true,"result",Map.of("message_id",43)));
        notifier.statusChanged(opened(type));
        assertEquals(42, record.getTelegramMessageId());
        notifier.statusChanged(new StatusChanged(1L,"3F-1488",type,OPENED,CLOSED,"admin",time,null,null));
        assertEquals(43, record.getTelegramMessageId());
        target.setChatId("456");
        notifier.statusChanged(opened(type));
        var captor = ArgumentCaptor.forClass(Map.class);
        verify(rest,times(3)).postForObject(eq("https://api.telegram.org/bottest-token/sendMessage"),
                captor.capture(),eq(Map.class));
        var messages = captor.getAllValues();
        assertFalse(messages.get(0).containsKey("reply_parameters"));
        assertEquals(42, ((Map<?,?>) messages.get(1).get("reply_parameters")).get("message_id"));
        assertFalse(messages.get(2).containsKey("reply_parameters"));
        for (var body : messages) {
            assertEquals("HTML",body.get("parse_mode"));
            String text = (String) body.get("text");
            assertTrue(text.contains("<code>3F-1488</code>"));
            assertTrue(text.contains(type.getDisplayName()));
            assertTrue(text.contains("07 Oct 2026, 03:20:10 PM</i>"));
        }
        String open = (String) messages.get(0).get("text");
        assertTrue(open.contains("CLOSED → <b>OPENED</b>"));
        assertTrue(open.contains("Check &lt;motor&gt; &amp; oil"));
        assertTrue(open.contains("2026-10-07"));
        assertTrue(open.contains("operator"));
        String close = (String) messages.get(1).get("text");
        assertTrue(close.contains("OPENED → <b>CLOSED</b>"));
        assertTrue(close.contains("admin"));
        assertFalse(close.contains("មូលហេតុ"));
        assertFalse(close.contains("ថ្ងៃបើក"));
    }

    @Test void sendFailureDoesNotThrow() {
        when(rest.postForObject(anyString(), any(), eq(Map.class))).thenThrow(new RuntimeException("offline"));
        assertDoesNotThrow(() -> notifier.statusChanged(opened(TruckMaintenanceType.GREASING)));
        verify(records,never()).save(any());
    }
}
