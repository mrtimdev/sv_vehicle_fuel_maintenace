package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import sv.timdev.entity.*;
import sv.timdev.enums.DriverAppStatus;
import sv.timdev.repository.*;

class UserRecordRealtimeNotifierTest {
    @Test
    void publishesWebsocketEventsForDriverAppBlockingAndApiBlock() {
        var messaging = mock(SimpMessagingTemplate.class);
        var notifier = new UserRecordRealtimeNotifier();
        notifier.setMessagingTemplate(messaging);

        var records = mock(DriverAppBlockingRepository.class);
        var history = mock(DriverAppStatusHistoryRepository.class);
        var trucks = mock(TruckRepository.class);
        var service = new DriverAppBlockingService(records, history, trucks, notifier,
                mock(org.springframework.context.ApplicationEventPublisher.class));

        var truck = new Truck();
        truck.setId(4L);
        truck.setLicensePlate("3E-4081");

        when(trucks.findByLicensePlateIgnoreCase("3E-4081")).thenReturn(Optional.of(truck));
        when(records.findByTruck_Id(4L)).thenReturn(Optional.empty());
        when(trucks.findById(4L)).thenReturn(Optional.of(truck));
        when(records.existsByTruckId(4L)).thenReturn(false);

        service.applyBlockByLicensePlate("3E-4081", LocalDate.of(2026, 11, 18), "No GPS", "api");

        verify(messaging).convertAndSend(eq(UserRecordRealtimeNotifier.TOPIC),
                argThat((Object payload) -> payload instanceof UserRecordRealtimeNotifier.TruckStatusEvent e
                        && "DRIVER_APP_BLOCKING".equals(e.type())
                        && "CREATED".equals(e.action())
                        && "3E-4081".equals(e.licensePlate())
                        && "BLOCKED".equals(e.status())));

        var existing = new DriverAppBlocking();
        existing.setId(1L);
        existing.setVersion(0L);
        existing.setTruck(truck);
        existing.setDriverAppStatus(DriverAppStatus.BLOCKED);
        when(records.lockById(1L)).thenReturn(Optional.of(existing));

        service.changeStatus(1L, 0L, DriverAppStatus.OPENED, "Resolved", "sambath");

        verify(messaging).convertAndSend(eq(UserRecordRealtimeNotifier.TOPIC),
                argThat((Object payload) -> payload instanceof UserRecordRealtimeNotifier.TruckStatusEvent e
                        && "DRIVER_APP_BLOCKING".equals(e.type())
                        && "STATUS_CHANGED".equals(e.action())
                        && "3E-4081".equals(e.licensePlate())
                        && "OPENED".equals(e.status())));
    }
}
