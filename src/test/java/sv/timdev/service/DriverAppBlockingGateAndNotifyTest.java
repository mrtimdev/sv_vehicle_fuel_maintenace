package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;
import sv.timdev.dto.Status;
import sv.timdev.entity.*;
import sv.timdev.enums.*;
import sv.timdev.repository.*;

class DriverAppBlockingGateAndNotifyTest {
    @Test
    void gateBlocksOnlyWhenStatusIsBlocked() {
        var repo = mock(DriverAppBlockingRepository.class);
        var messages = new StaticMessageSource();
        messages.addMessage("driverapp.gate.blocked", org.springframework.context.i18n.LocaleContextHolder.getLocale(), "Blocked in DriverApp");
        var gate = new DriverAppBlockingOperationGate(repo, messages);

        var truck1 = new Truck(); truck1.setId(1L); truck1.setLicensePlate("3E-4081");
        var blocked = new DriverAppBlocking(); blocked.setTruck(truck1); blocked.setDate(LocalDate.of(2026, 11, 18)); blocked.setReason("No GPS"); blocked.setDriverAppStatus(DriverAppStatus.BLOCKED);
        var truck2 = new Truck(); truck2.setId(2L); truck2.setLicensePlate("3E-9999");
        var opened = new DriverAppBlocking(); opened.setTruck(truck2); opened.setDate(LocalDate.of(2026, 11, 18)); opened.setReason("Cleared"); opened.setDriverAppStatus(DriverAppStatus.OPENED);

        when(repo.findByTruck_IdIn(List.of(1L, 2L))).thenReturn(List.of(blocked, opened));
        var states = gate.statuses(List.of(1L, 2L));
        assertTrue(states.get(1L).blocked());
        assertFalse(states.get(2L).blocked());

        when(repo.findByTruck_Id(1L)).thenReturn(Optional.of(blocked));
        when(repo.findByTruck_Id(2L)).thenReturn(Optional.of(opened));
        assertTrue(gate.blockedForOperation(1L));
        assertFalse(gate.blockedForOperation(2L));
        assertEquals(409, assertThrows(ResponseStatusException.class, () -> gate.requireAvailable(1L)).getStatusCode().value());
        assertDoesNotThrow(() -> gate.requireAvailable(2L));
    }

    @Test
    void notifySendsSeparateMessageToDriverAppBlockingTelegramTargetsOnly() {
        var big = mock(CompanyTruckRepository.class);
        var small = mock(CompanySmallTruckRepository.class);
        var blockings = mock(DriverAppBlockingRepository.class);
        var telegram = mock(TelegramSettingRepository.class);
        var rest = mock(RestTemplate.class);
        var service = new DriverAppBlockingNotificationService(big, small, blockings, telegram, rest);

        var truck = new Truck(); truck.setId(1L); truck.setLicensePlate("3E-4081");
        var record = new CompanyTruck(); record.setId(10L); record.setTruck(truck); record.setStatus(Status.PENDING);
        var smallRecord = new CompanySmallTruck(); smallRecord.setId(20L); smallRecord.setTruck(truck); smallRecord.setStatus(Status.PENDING);
        var blocking = new DriverAppBlocking(); blocking.setTruck(truck); blocking.setDate(LocalDate.of(2026, 11, 18)); blocking.setReason("DriverApp offline"); blocking.setDriverAppStatus(DriverAppStatus.BLOCKED);

        var maintTarget = new TelegramSetting(); maintTarget.setNotificationType(TelegramNotificationType.TRUCK_MAINTENANCE); maintTarget.setBotToken("m-tok"); maintTarget.setChatId("111");
        var driverTarget = new TelegramSetting(); driverTarget.setNotificationType(TelegramNotificationType.DRIVER_APP_BLOCKING); driverTarget.setBotToken("d-tok"); driverTarget.setChatId("222");

        when(big.lockForGarageArrival(10L)).thenReturn(Optional.of(record));
        when(small.lockForGarageArrival(20L)).thenReturn(Optional.of(smallRecord));
        when(blockings.findByTruck_Id(1L)).thenReturn(Optional.of(blocking));
        when(telegram.findByIsActiveTrue()).thenReturn(List.of(maintTarget, driverTarget));
        when(rest.postForObject(eq("https://api.telegram.org/botd-tok/sendMessage"), any(), eq(Map.class))).thenReturn(Map.of("ok", true));

        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken("sambath", "pass", List.of()));
        NoticeResult: try {
            var notice = service.notifyBigBlocked(10L);
            assertFalse(notice.partial());
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }
        assertNotNull(record.getDriverAppNotifiedAt());
        verify(rest, never()).postForObject(contains("m-tok"), any(), eq(Map.class));
        verify(rest).postForObject(eq("https://api.telegram.org/botd-tok/sendMessage"), argThat((Map<?, ?> body) ->
                "222".equals(body.get("chat_id")) && "MarkdownV2".equals(body.get("parse_mode"))
                        && body.get("text").toString().contains("🔔 *DriverApp block reminder*")
                        && body.get("text").toString().contains("3E-4081")
                        && body.get("text").toString().contains("DriverApp offline")
                        && !body.get("text").toString().contains("Block source")
                        && body.get("text").toString().contains("🕒 *Notified at:*")
                        && body.get("text").toString().contains("👤 *Notified by:* sambath")), eq(Map.class));
        verify(big).saveAndFlush(record);

        var smallNotice = service.notifySmallBlocked(20L);
        assertFalse(smallNotice.partial());
        assertNotNull(smallRecord.getDriverAppNotifiedAt());
        verify(small).saveAndFlush(smallRecord);
    }
}
