package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import sv.timdev.dto.CompanySmallTruckRequestDTO;
import sv.timdev.dto.Status;
import sv.timdev.entity.CompanySmallTruck;
import sv.timdev.entity.Truck;
import sv.timdev.entity.User;
import sv.timdev.enums.DuplicateStatus;
import sv.timdev.enums.HasRevise;
import sv.timdev.enums.ReviseStatus;
import sv.timdev.repository.CompanySmallTruckRepository;
import sv.timdev.repository.TruckRepository;
import sv.timdev.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class CompanySmallTruckImportDuplicateTest {

    @Mock
    private CompanySmallTruckRepository repository;
    @Mock
    private TruckRepository truckRepository;
    @Mock
    private UserRepository userRepository;

    @Mock
    private TemporaryCompanySmallTruckMatchingService temporaryMatchingService;

    @Mock private FuelLoanService fuelLoanService;

    @InjectMocks
    private CompanySmallTruckService service;

    @Test
    void keepsBothPendingDuplicatesAndMarksTheirReviseStatuses() {
        LocalDate date = LocalDate.of(2026, 9, 2);
        Truck truck = truck(10L, "SMALL-1");
        User user = user(20L);
        CompanySmallTruck oldRecord = new CompanySmallTruck();
        CompanySmallTruckRequestDTO dto = dto(date, " SMALL-1 ", " DEST-02 ", 75.0);

        when(truckRepository.findByLicensePlate("SMALL-1")).thenReturn(Optional.of(truck));
        when(truckRepository.findById(10L)).thenReturn(Optional.of(truck));
        when(userRepository.findById(20L)).thenReturn(Optional.of(user));
        when(repository.findAllByDateAndTruck_IdAndTotalDestinationAndTotalKmAndStatus(
                date, 10L, "DEST-02", 75.0, Status.PENDING)).thenReturn(List.of(oldRecord));

        service.saveTruckFromExcel(dto, user);

        assertEquals(ReviseStatus.PENDING, oldRecord.getReviseStatus());
        assertEquals(DuplicateStatus.DUPLICATED, oldRecord.getDuplicateStatus());
        verify(repository).saveAll(List.of(oldRecord));
        ArgumentCaptor<CompanySmallTruck> newRecord = ArgumentCaptor.forClass(CompanySmallTruck.class);
        verify(repository).save(newRecord.capture());
        org.junit.jupiter.api.Assertions.assertTrue(newRecord.getValue().fromImport());
        assertEquals(ReviseStatus.PENDING, newRecord.getValue().getReviseStatus());
        assertEquals(DuplicateStatus.DUPLICATED, newRecord.getValue().getDuplicateStatus());
        assertEquals("DEST-02", newRecord.getValue().getTotalDestination());
    }

    private static CompanySmallTruckRequestDTO dto(LocalDate date, String plate, String destination, Double km) {
        CompanySmallTruckRequestDTO dto = new CompanySmallTruckRequestDTO();
        dto.setDate(date); dto.setDeductionDate(date);
        dto.setLicensePlate(plate);
        dto.setTotalDestination(destination);
        dto.setTotalKm(km);
        return dto;
    }

    private static Truck truck(Long id, String plate) {
        Truck truck = new Truck();
        truck.setId(id);
        truck.setLicensePlate(plate);
        return truck;
    }

    private static User user(Long id) {
        User user = new User();
        user.setId(id);
        return user;
    }
}
