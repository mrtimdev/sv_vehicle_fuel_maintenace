package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import sv.timdev.entity.TruckRevisionHistory;
import sv.timdev.repository.TruckRevisionHistoryRepository;
import org.mockito.junit.jupiter.MockitoExtension;

import sv.timdev.dto.TruckRevisionItemDTO;
import sv.timdev.dto.TruckRevisionRequestDTO;
import sv.timdev.entity.CompanySmallTruck;
import sv.timdev.entity.CompanyTruck;
import sv.timdev.entity.Truck;
import sv.timdev.entity.User;
import sv.timdev.dto.Status;
import sv.timdev.enums.DuplicateStatus;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import sv.timdev.enums.ReviseStatus;
import sv.timdev.repository.CompanySmallTruckRepository;
import sv.timdev.repository.CompanyTruckRepository;

@ExtendWith(MockitoExtension.class)
class TruckRevisionServiceTest {

    @Mock
    private CompanyTruckRepository companyTruckRepository;
    @Mock
    private CompanySmallTruckRepository companySmallTruckRepository;

    @Mock
    private TruckRevisionHistoryRepository historyRepository;

    private TruckRevisionService service;

    @BeforeEach
    void setUp() {
        service = new TruckRevisionService(companyTruckRepository, companySmallTruckRepository, historyRepository);
    }

    @Test
    void revisesSelectedBigTruckOnly() {
        Truck truck = truck(10L, "BIG-10");
        CompanyTruck selected = bigRecord(2L, truck);
        CompanyTruck other = bigRecord(1L, truck);
        User user = user(20L);
        TruckRevisionRequestDTO request = request("UPDATED-DEST", 155.0);

        when(companyTruckRepository.findById(2L)).thenReturn(Optional.of(selected));

        TruckRevisionItemDTO result = service.completeRevision("BIG", 2L, request, user);
        assertEquals(ReviseStatus.REVISED, selected.getReviseStatus());
        assertEquals(LocalDate.of(2026, 9, 2), selected.getDate());
        assertEquals(12.0, selected.getAverage());
        assertEquals("Original note", selected.getNote());
        assertEquals(ReviseStatus.PENDING, other.getReviseStatus());
        assertEquals("UPDATED-DEST", selected.getTotalDestination());
        ArgumentCaptor<TruckRevisionHistory> history = ArgumentCaptor.forClass(TruckRevisionHistory.class);
        verify(historyRepository).save(history.capture());
        assertEquals("BIG", history.getValue().getTruckType());
        assertEquals(selected.getId(), history.getValue().getRecordId());
        assertEquals("DEST", history.getValue().getPreviousDestination());
        assertEquals(100.0, history.getValue().getPreviousTotalKm());
        assertEquals("UPDATED-DEST", history.getValue().getTotalDestination());
        assertEquals(155.0, history.getValue().getTotalKm());
        assertEquals(user.getId(), history.getValue().getRevisedById());
        org.junit.jupiter.api.Assertions.assertNotNull(history.getValue().getRevisedAt());
        assertEquals(155.0, selected.getTotalKm());
        assertEquals(1, result.groupSize());
        verify(companyTruckRepository).save(selected);
        verify(companyTruckRepository).findById(selected.getId());
        verifyNoMoreInteractions(companyTruckRepository);
    }

    @Test
    void revisesSelectedSmallTruckOnly() {
        Truck truck = truck(11L, "SMALL-11");
        CompanySmallTruck selected = smallRecord(4L, truck);
        CompanySmallTruck other = smallRecord(3L, truck);
        User user = user(21L);
        TruckRevisionRequestDTO request = request("SMALL-UPDATED", 88.0);

        when(companySmallTruckRepository.findById(4L)).thenReturn(Optional.of(selected));

        TruckRevisionItemDTO result = service.completeRevision("SMALL", 4L, request, user);

        assertEquals(ReviseStatus.REVISED, selected.getReviseStatus());
        assertEquals(LocalDate.of(2026, 9, 2), selected.getDate());
        assertEquals(12.0, selected.getAverage());
        assertEquals("Original note", selected.getNote());
        assertEquals(ReviseStatus.PENDING, other.getReviseStatus());
        assertEquals("SMALL-UPDATED", selected.getTotalDestination());
        ArgumentCaptor<TruckRevisionHistory> history = ArgumentCaptor.forClass(TruckRevisionHistory.class);
        verify(historyRepository).save(history.capture());
        assertEquals("SMALL", history.getValue().getTruckType());
        assertEquals(selected.getId(), history.getValue().getRecordId());
        assertEquals("DEST", history.getValue().getPreviousDestination());
        assertEquals(100.0, history.getValue().getPreviousTotalKm());
        assertEquals("SMALL-UPDATED", history.getValue().getTotalDestination());
        assertEquals(88.0, history.getValue().getTotalKm());
        assertEquals(user.getId(), history.getValue().getRevisedById());
        org.junit.jupiter.api.Assertions.assertNotNull(history.getValue().getRevisedAt());
        assertEquals(88.0, selected.getTotalKm());
        assertEquals(1, result.groupSize());
        verify(companySmallTruckRepository).save(selected);
        verify(companySmallTruckRepository).findById(selected.getId());
        verifyNoMoreInteractions(companySmallTruckRepository);
    }

    @ParameterizedTest
    @CsvSource({"15, 75.13", "-10, 50.13", "0, 60.13", "'', 60.13", ", 60.13"})
    void recalculatesFuelForBothTruckTypes(String otherOils, double expectedTotal) {
        CompanyTruck big = bigRecord(2L, truck(10L, "BIG"));
        CompanySmallTruck small = smallRecord(3L, truck(11L, "SMALL"));
        big.setAverage(0.5);
        small.setAverage(0.5);
        big.setOtherOils(otherOils);
        small.setOtherOils(otherOils);
        when(companyTruckRepository.findById(2L)).thenReturn(Optional.of(big));
        when(companySmallTruckRepository.findById(3L)).thenReturn(Optional.of(small));

        var bigResult = service.completeRevision("BIG", 2L, request("DEST", 120.25), user(20L));
        var smallResult = service.completeRevision("SMALL", 3L, request("DEST", 120.25), user(20L));

        assertEquals(60.13, bigResult.litreQuantity());
        assertEquals(60.13, smallResult.litreQuantity());
        assertEquals(expectedTotal, bigResult.totalOilsChange());
        assertEquals(expectedTotal, smallResult.totalOilsChange());
        assertEquals(expectedTotal, big.getTotalOilsChange());
        assertEquals(expectedTotal, small.getTotalOilsChange());
        verify(companyTruckRepository).save(big);
        verify(companySmallTruckRepository).save(small);
    }

    @Test
    void listsRevisedRecordsFromBothTruckTypesNewestFirst() {
        CompanyTruck big = bigRecord(2L, truck(10L, "BIG-10"));
        CompanySmallTruck small = smallRecord(4L, truck(11L, "SMALL-11"));
        big.setReviseStatus(ReviseStatus.REVISED);
        small.setReviseStatus(ReviseStatus.REVISED);
        small.setDate(big.getDate().plusDays(1));
        when(companyTruckRepository.findRevisions(
                ReviseStatus.REVISED, null, "DEST"))
                .thenReturn(List.of(big));
        when(companySmallTruckRepository.findRevisions(
                ReviseStatus.REVISED, null, "DEST"))
                .thenReturn(List.of(small));

        List<TruckRevisionItemDTO> result = service.findRevisedRecords("all", " DEST ");

        assertEquals(List.of("SMALL", "BIG"), result.stream().map(TruckRevisionItemDTO::truckType).toList());
    }

    @Test
    void listsPendingRecordsRegardlessOfDuplicateStatus() {
        CompanyTruck big = bigRecord(2L, truck(10L, "BIG"));
        CompanySmallTruck small = smallRecord(3L, truck(11L, "SMALL"));
        big.setDuplicateStatus(DuplicateStatus.NONE);
        small.setDuplicateStatus(DuplicateStatus.NONE);
        when(companyTruckRepository.findRevisions(ReviseStatus.PENDING, Status.PENDING, ""))
                .thenReturn(List.of(big));
        when(companySmallTruckRepository.findRevisions(ReviseStatus.PENDING, Status.PENDING, ""))
                .thenReturn(List.of(small));
        assertEquals(2, service.findPendingRevisions("ALL", null).size());
    }

    @Test
    void allowsRepeatedRevisionsWhilePendingAndAppendsHistoryForBothTypes() {
        CompanyTruck big = bigRecord(2L, truck(10L, "BIG"));
        CompanySmallTruck small = smallRecord(3L, truck(11L, "SMALL"));
        big.setReviseStatus(ReviseStatus.REVISED);
        small.setReviseStatus(ReviseStatus.REVISED);
        when(companyTruckRepository.findById(2L)).thenReturn(Optional.of(big));
        when(companySmallTruckRepository.findById(3L)).thenReturn(Optional.of(small));
        for (int i = 1; i <= 2; i++) {
            service.completeRevision("BIG", 2L, request("Edit " + i, 50.0 * i), user(20L));
            service.completeRevision("SMALL", 3L, request("Edit " + i, 50.0 * i), user(20L));
        }
        ArgumentCaptor<TruckRevisionHistory> history = ArgumentCaptor.forClass(TruckRevisionHistory.class);
        verify(historyRepository, org.mockito.Mockito.times(4)).save(history.capture());
        var entries = history.getAllValues();
        assertEquals("DEST", entries.get(0).getPreviousDestination());
        assertEquals("DEST", entries.get(1).getPreviousDestination());
        for (int i = 2; i < 4; i++) {
            assertEquals("Edit 1", entries.get(i).getPreviousDestination());
            assertEquals(50.0, entries.get(i).getPreviousTotalKm());
            assertEquals("Edit 2", entries.get(i).getTotalDestination());
            assertEquals(100.0, entries.get(i).getTotalKm());
        }
        assertEquals(ReviseStatus.REVISED, big.getReviseStatus());
        assertEquals(ReviseStatus.REVISED, small.getReviseStatus());
        assertEquals(Status.PENDING, big.getStatus());
        assertEquals(Status.PENDING, small.getStatus());
    }

    @Test
    void rejectsDeductedBigAndSmallRecords() {
        CompanyTruck big = bigRecord(2L, truck(10L, "BIG"));
        CompanySmallTruck small = smallRecord(3L, truck(11L, "SMALL"));
        big.setReviseStatus(ReviseStatus.REVISED);
        small.setReviseStatus(ReviseStatus.REVISED);
        big.setStatus(Status.DEDUCTED);
        small.setStatus(Status.DEDUCTED);
        when(companyTruckRepository.findById(2L)).thenReturn(Optional.of(big));
        when(companySmallTruckRepository.findById(3L)).thenReturn(Optional.of(small));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> service.completeRevision("BIG", 2L, request("Changed", 5.0), user(20L)));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> service.completeRevision("SMALL", 3L, request("Changed", 5.0), user(20L)));
        assertEquals("DEST", big.getTotalDestination());
        assertEquals("DEST", small.getTotalDestination());
        verify(companyTruckRepository).findById(2L);
        verify(companySmallTruckRepository).findById(3L);
        verifyNoMoreInteractions(companyTruckRepository, companySmallTruckRepository, historyRepository);
    }

    @Test
    void returnsSavedHistoryForCorrectTruckTypeAndRecord() {
        CompanySmallTruck record = smallRecord(2L, truck(11L, "SMALL"));
        var history = new TruckRevisionHistory("SMALL", 2L, "Old", 50.0,
                "DEST", 100.0, 20L, "manager", java.time.LocalDateTime.now());
        when(companySmallTruckRepository.findById(2L)).thenReturn(Optional.of(record));
        when(historyRepository.findByTruckTypeAndRecordIdOrderByRevisedAtDescIdDesc("SMALL", 2L))
                .thenReturn(List.of(history));
        var result = service.findByTypeAndId("SMALL", 2L);
        assertEquals(1, result.histories().size());
        assertEquals("Old", result.histories().get(0).previousDestination());
        assertEquals(50.0, result.histories().get(0).previousTotalKm());
        assertEquals("manager", result.histories().get(0).revisedBy());
        verify(historyRepository).findByTruckTypeAndRecordIdOrderByRevisedAtDescIdDesc("SMALL", 2L);
        verifyNoMoreInteractions(historyRepository);
    }

    @Test
    void unchangedValuesDoNotSaveOrCreateHistoryForEitherTruckType() {
        CompanyTruck big = bigRecord(2L, truck(10L, "BIG"));
        CompanySmallTruck small = smallRecord(3L, truck(11L, "SMALL"));
        when(companyTruckRepository.findById(2L)).thenReturn(Optional.of(big));
        when(companySmallTruckRepository.findById(3L)).thenReturn(Optional.of(small));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> service.completeRevision("BIG", 2L, request(" DEST ", 100.0), user(20L)));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> service.completeRevision("SMALL", 3L, request("DEST", 100.0), user(20L)));
        assertEquals(ReviseStatus.PENDING, big.getReviseStatus());
        assertEquals(ReviseStatus.PENDING, small.getReviseStatus());
        verify(companyTruckRepository).findById(2L);
        verify(companySmallTruckRepository).findById(3L);
        verifyNoMoreInteractions(companyTruckRepository, companySmallTruckRepository, historyRepository);
    }

    private static CompanyTruck bigRecord(Long id, Truck truck) {
        CompanyTruck record = new CompanyTruck();
        record.setId(id);
        record.setTruck(truck);
        record.setDate(LocalDate.of(2026, 9, 2));
        record.setTotalDestination("DEST");
        record.setStatus(Status.PENDING);
        record.setTotalKm(100.0);
        record.setAverage(12.0);
        record.setNote("Original note");
        record.setDuplicateStatus(DuplicateStatus.DUPLICATED);
        record.setReviseStatus(ReviseStatus.PENDING);
        return record;
    }

    private static CompanySmallTruck smallRecord(Long id, Truck truck) {
        CompanySmallTruck record = new CompanySmallTruck();
        record.setId(id);
        record.setTruck(truck);
        record.setDate(LocalDate.of(2026, 9, 2));
        record.setTotalDestination("DEST");
        record.setStatus(Status.PENDING);
        record.setTotalKm(100.0);
        record.setAverage(12.0);
        record.setNote("Original note");
        record.setDuplicateStatus(DuplicateStatus.DUPLICATED);
        record.setReviseStatus(ReviseStatus.PENDING);
        return record;
    }

    private static TruckRevisionRequestDTO request(String destination, Double totalKm) {
        TruckRevisionRequestDTO request = new TruckRevisionRequestDTO();
        request.setTotalDestination(destination);
        request.setTotalKm(totalKm);
        return request;
    }

    private static Truck truck(Long id, String licensePlate) {
        Truck truck = new Truck();
        truck.setId(id);
        truck.setLicensePlate(licensePlate);
        return truck;
    }

    private static User user(Long id) {
        User user = new User();
        user.setId(id);
        return user;
    }
}
