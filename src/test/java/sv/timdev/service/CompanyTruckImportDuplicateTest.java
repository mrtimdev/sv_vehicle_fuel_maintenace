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

import sv.timdev.dto.CompanyTruckRequestDTO;
import sv.timdev.dto.Status;
import sv.timdev.entity.CompanyTruck;
import sv.timdev.entity.Destination;
import sv.timdev.entity.DestinationSetting;
import sv.timdev.entity.Truck;
import sv.timdev.entity.User;
import sv.timdev.enums.DuplicateStatus;
import sv.timdev.enums.HasRevise;
import sv.timdev.enums.ReviseStatus;
import sv.timdev.repository.CompanyTruckRepository;
import sv.timdev.repository.DestinationRepository;
import sv.timdev.repository.DestinationSettingRepository;
import sv.timdev.repository.TruckRepository;
import sv.timdev.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class CompanyTruckImportDuplicateTest {

    @Mock
    private CompanyTruckRepository repository;
    @Mock
    private TruckRepository truckRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private DestinationRepository destinationRepository;
    @Mock
    private DestinationSettingRepository destinationSettingRepository;
    @Mock
    private FuelLoanService fuelLoanService;

    @Mock
    private TemporaryCompanyTruckMatchingService temporaryMatchingService;

    @InjectMocks
    private CompanyTruckService service;

    @Test
    void keepsBothPendingDuplicatesAndMarksTheirReviseStatuses() {
        LocalDate date = LocalDate.of(2026, 9, 2);
        Truck truck = truck(10L, "ABC-123");
        User user = user(20L);
        CompanyTruck oldRecord = new CompanyTruck();
        DestinationSetting setting = new DestinationSetting();
        setting.setId(30L);
        Destination destination = new Destination();
        destination.setStatus(Status.COMPLETED);
        CompanyTruckRequestDTO dto = dto(date, " ABC-123 ", " DEST-01 ", 125.0);

        when(truckRepository.findByLicensePlate("ABC-123")).thenReturn(Optional.of(truck));
        when(truckRepository.findById(10L)).thenReturn(Optional.of(truck));
        when(userRepository.findById(20L)).thenReturn(Optional.of(user));
        when(repository.findAllByDateAndTruck_IdAndTotalDestinationAndTotalKmAndStatus(
                date, 10L, "DEST-01", 125.0, Status.PENDING)).thenReturn(List.of(oldRecord));
        when(destinationSettingRepository.findByName("DEST-01")).thenReturn(setting);
        when(destinationRepository.findFirstByDateAndTruckIdAndSettingId(date, 10L, 30L))
                .thenReturn(Optional.of(destination));

        service.saveTruckFromExcel(dto, user);

        assertEquals(ReviseStatus.PENDING, oldRecord.getReviseStatus());
        assertEquals(DuplicateStatus.DUPLICATED, oldRecord.getDuplicateStatus());
        verify(repository).saveAll(List.of(oldRecord));
        ArgumentCaptor<CompanyTruck> newRecord = ArgumentCaptor.forClass(CompanyTruck.class);
        verify(repository).save(newRecord.capture());
        verify(temporaryMatchingService).synchronize(newRecord.getValue());
        assertEquals(ReviseStatus.PENDING, newRecord.getValue().getReviseStatus());
        assertEquals(DuplicateStatus.DUPLICATED, newRecord.getValue().getDuplicateStatus());
        assertEquals("DEST-01", newRecord.getValue().getTotalDestination());
        verify(fuelLoanService).calculateForTruck(10L, "System");
    }

    private static CompanyTruckRequestDTO dto(LocalDate date, String plate, String destination, Double km) {
        CompanyTruckRequestDTO dto = new CompanyTruckRequestDTO();
        dto.setDate(date);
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
