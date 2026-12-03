package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import sv.timdev.entity.*;
import sv.timdev.enums.DriverAppStatus;
import sv.timdev.repository.*;

class DriverAppBlockingServiceTest {
    final DriverAppBlockingRepository records = mock(DriverAppBlockingRepository.class);
    final DriverAppStatusHistoryRepository history = mock(DriverAppStatusHistoryRepository.class);
    final TruckRepository trucks = mock(TruckRepository.class);
    final DriverAppBlockingService service = new DriverAppBlockingService(records, history, trucks, null,
            mock(org.springframework.context.ApplicationEventPublisher.class));

    @Test void creationDefaultsToBlockedAndRecordsActorReasonAndTimestamp() {
        var truck = new Truck(); truck.setId(4L);
        when(trucks.findById(4L)).thenReturn(Optional.of(truck));
        var record = service.create(LocalDate.of(2026, 11, 18), 4L, "  Check documents  ", "operator");
        assertEquals(DriverAppStatus.BLOCKED, record.getDriverAppStatus());
        assertSame(truck, record.getTruck());
        assertEquals("Check documents", record.getReason());
        assertNotNull(record.getCreatedAt());
        var event = ArgumentCaptor.forClass(DriverAppStatusHistory.class);
        verify(history).save(event.capture());
        assertNull(event.getValue().getFromStatus());
        assertEquals(DriverAppStatus.BLOCKED, event.getValue().getToStatus());
        assertEquals("operator", event.getValue().getChangedBy());
        assertEquals(record.getCreatedAt(), event.getValue().getChangedAt());
    }

    @Test void transitionsInBothDirectionsAppendHistoryWithoutChangingOriginalReason() {
        var record = record();
        service.changeStatus(1L, 0L, DriverAppStatus.OPENED, "Approved", "reviewer");
        service.changeStatus(1L, 0L, DriverAppStatus.BLOCKED, "Expired", "operator");
        var events = ArgumentCaptor.forClass(DriverAppStatusHistory.class);
        verify(history, times(2)).save(events.capture());
        assertEquals(DriverAppStatus.BLOCKED, events.getAllValues().get(0).getFromStatus());
        assertEquals(DriverAppStatus.OPENED, events.getAllValues().get(0).getToStatus());
        assertEquals("Approved", events.getAllValues().get(0).getReason());
        assertEquals(DriverAppStatus.OPENED, events.getAllValues().get(1).getFromStatus());
        assertEquals(DriverAppStatus.BLOCKED, record.getDriverAppStatus());
        assertEquals("Original", record.getReason());
    }

    @Test void blankLongSameAndStaleChangesAreRejectedWithoutHistory() {
        var record = record();
        assertThrows(IllegalArgumentException.class, () -> service.changeStatus(1L, 0L, DriverAppStatus.OPENED, "  ", "u"));
        assertThrows(IllegalArgumentException.class, () -> service.changeStatus(1L, 0L, DriverAppStatus.OPENED, "a".repeat(1001), "u"));
        assertThrows(IllegalArgumentException.class, () -> service.changeStatus(1L, 0L, DriverAppStatus.BLOCKED, "Reason", "u"));
        assertThrows(IllegalStateException.class, () -> service.changeStatus(1L, 3L, DriverAppStatus.OPENED, "Reason", "u"));
        assertEquals(DriverAppStatus.BLOCKED, record.getDriverAppStatus());
        verifyNoInteractions(history);
    }

    @Test void invalidDateTruckAndDuplicateAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> service.create(null, 4L, "Reason", "u"));
        assertThrows(IllegalArgumentException.class, () -> service.create(LocalDate.now(), null, "Reason", "u"));
        assertThrows(IllegalArgumentException.class, () -> service.create(LocalDate.now(), 4L, "Reason", "u"));
        when(trucks.findById(4L)).thenReturn(Optional.of(new Truck()));
        when(records.existsByTruckId(4L)).thenReturn(true);
        assertThrows(IllegalArgumentException.class, () -> service.create(LocalDate.now(), 4L, "Reason", "u"));
        verify(records, never()).saveAndFlush(any()); verifyNoInteractions(history);
    }

    @Test void editPreservesTruckStatusAndHistoryAndRejectsStaleVersions() {
        var record = record();
        var truck = new Truck(); record.setTruck(truck);
        record.setDriverAppStatus(DriverAppStatus.OPENED);
        service.edit(1L, 0L, LocalDate.of(2026, 11, 18), " Corrected reason ", "editor");
        assertEquals("Corrected reason", record.getReason());
        assertSame(truck, record.getTruck());
        assertEquals(DriverAppStatus.OPENED, record.getDriverAppStatus());
        assertNotNull(record.getUpdatedAt());
        assertThrows(IllegalStateException.class, () -> service.edit(1L, 5L, LocalDate.now(), "Other", "editor"));
        assertThrows(IllegalArgumentException.class, () -> service.edit(1L, 0L, null, "Other", "editor"));
        assertThrows(IllegalArgumentException.class, () -> service.edit(1L, 0L, LocalDate.now(), " ", "editor"));
        verifyNoInteractions(history);
    }

    @Test void deleteChecksVersionBeforeRemovingHistoryAndRecordInOrder() {
        var record = record();
        assertThrows(IllegalStateException.class, () -> service.delete(1L, 5L));
        verifyNoInteractions(history);
        verify(records, never()).delete(any(DriverAppBlocking.class));
        service.delete(1L, 0L);
        var order = inOrder(history, records);
        order.verify(history).deleteByBlockingId(1L);
        order.verify(records).delete(record);
    }

    private DriverAppBlocking record() {
        var record = new DriverAppBlocking(); record.setId(1L); record.setVersion(0L); record.setReason("Original");
        record.setTruck(new Truck());
        when(records.lockById(1L)).thenReturn(Optional.of(record));
        return record;
    }
}
