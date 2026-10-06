package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import sv.timdev.entity.CompanyTruck;
import sv.timdev.entity.CompanySmallTruck;
import sv.timdev.dto.CompanyTruckRequestDTO;
import sv.timdev.dto.CompanySmallTruckRequestDTO;
import sv.timdev.enums.ReviseStatus;
import sv.timdev.repository.CompanyTruckRepository;
import sv.timdev.repository.CompanySmallTruckRepository;

@ExtendWith(MockitoExtension.class)
class RevisedTruckProtectionTest {
    @Mock CompanyTruckRepository bigRepository;
    @Mock sv.timdev.repository.TruckRepository trucks;
    @Mock CompanySmallTruckRepository smallRepository;
    @Mock sv.timdev.repository.FuelLoanUsageRepository fuelLoanUsageRepository;
    @Mock sv.timdev.repository.SmallTruckFuelLoanUsageRepository smallFuelLoanUsageRepository;
    @Mock TemporaryCompanyTruckMatchingService temporaryMatchingService;
    @Mock TemporaryCompanySmallTruckMatchingService temporarySmallMatchingService;
    @InjectMocks CompanyTruckService bigService;
    @InjectMocks CompanySmallTruckService smallService;

    @Test void revisedBigTruckCannotBeEditedOrDeleted() {
        CompanyTruck record = new CompanyTruck(); record.setReviseStatus(ReviseStatus.REVISED);
        when(bigRepository.findById(1L)).thenReturn(Optional.of(record));
        assertThrows(IllegalStateException.class, () -> bigService.updateTruck(1L, new CompanyTruckRequestDTO()));
        assertThrows(IllegalStateException.class, () -> bigService.deleteById(1L));
        assertThrows(IllegalStateException.class, () -> bigService.deleteTruck(1L));
        verify(bigRepository, never()).deleteById(any());
        verify(bigRepository, never()).save(any());
    }
    @Test void revisedSmallTruckCannotBeEditedOrDeleted() {
        CompanySmallTruck record = new CompanySmallTruck(); record.setReviseStatus(ReviseStatus.REVISED);
        when(smallRepository.findById(1L)).thenReturn(Optional.of(record));
        assertThrows(IllegalStateException.class, () -> smallService.updateTruck(1L, new CompanySmallTruckRequestDTO()));
        assertThrows(IllegalStateException.class, () -> smallService.deleteById(1L));
        assertThrows(IllegalStateException.class, () -> smallService.deleteTruck(1L));
        verify(smallRepository, never()).deleteById(any());
        verify(smallRepository, never()).save(any());
    }
    @Test void nonRevisedRecordsCanStillBeDeleted() {
        CompanyTruck big = new CompanyTruck(); big.setReviseStatus(ReviseStatus.PENDING);
        var truck = new sv.timdev.entity.Truck(); truck.setId(3L); big.setTruck(truck);
        CompanySmallTruck small = new CompanySmallTruck(); small.setReviseStatus(ReviseStatus.NONE); small.setTruck(truck);
        when(bigRepository.findById(1L)).thenReturn(Optional.of(big));
        when(smallRepository.findById(2L)).thenReturn(Optional.of(small));
        bigService.deleteById(1L); smallService.deleteById(2L);
        verify(bigRepository).deleteById(1L); verify(smallRepository).deleteById(2L);
    }

    @Test void companyTruckWithLoanUsageCannotBeDeleted() {
        CompanyTruck record = new CompanyTruck(); record.setReviseStatus(ReviseStatus.PENDING);
        when(bigRepository.findById(1L)).thenReturn(Optional.of(record));
        when(fuelLoanUsageRepository.existsByCompanyTruck_Id(1L)).thenReturn(true);
        assertThrows(IllegalStateException.class, () -> bigService.deleteById(1L));
        assertThrows(IllegalStateException.class, () -> bigService.deleteTruck(1L));
        verify(bigRepository, never()).deleteById(any());
    }
    @Test void smallTruckWithLoanUsageCannotBeDeleted() {
        CompanySmallTruck record = new CompanySmallTruck();
        when(smallRepository.findById(1L)).thenReturn(Optional.of(record));
        when(smallFuelLoanUsageRepository.existsByCompanySmallTruck_Id(1L)).thenReturn(true);
        assertThrows(IllegalStateException.class, () -> smallService.deleteById(1L));
        assertThrows(IllegalStateException.class, () -> smallService.deleteTruck(1L));
        verify(smallRepository, never()).deleteById(any());
    }

}
