package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import sv.timdev.dto.CompanyTruckRequestDTO;
import sv.timdev.entity.CompanyTruck;
import sv.timdev.entity.Truck;
import sv.timdev.entity.User;
import sv.timdev.repository.CompanyTruckRepository;
import sv.timdev.repository.TruckRepository;
import sv.timdev.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class CompanyTruckLoanCalculationTest {
    @Mock CompanyTruckRepository repository;
    @Mock TruckRepository trucks;
    @Mock UserRepository users;
    @Mock sv.timdev.repository.DestinationRepository destinations;
    @Mock sv.timdev.repository.DestinationSettingRepository settings;
    @Mock FuelLoanService loans;
    @Mock TemporaryCompanyTruckMatchingService temporaryMatching;
    @InjectMocks CompanyTruckService service;

    @Test void saveCalculatesLoansAfterSavingTheCompanyTruck() {
        prepareTruckAndUser(1L);
        when(repository.save(any())).thenAnswer(call -> call.getArgument(0));
        CompanyTruck saved = service.createTruck(request(1L));
        assertEquals(50.0, saved.getTotalOilsChange());
        verify(temporaryMatching).synchronize(saved);
        var order = inOrder(trucks, repository, loans);
        order.verify(trucks).lockForFuelLoanCalculation(List.of(1L));
        order.verify(repository).save(saved);
        order.verify(loans).calculateForTruck(1L, "editor");
    }

    @Test void editSynchronizesSavedUsageWithThePreviousTruckWhenTheRecordMoves() {
        prepareTruckAndUser(2L);
        CompanyTruck existing = new CompanyTruck(); existing.setId(7L); existing.setTruck(truck(1L));
        when(repository.findById(7L)).thenReturn(Optional.of(existing));
        when(repository.save(any())).thenAnswer(call -> call.getArgument(0));
        service.updateTruck(7L, request(2L));
        verify(temporaryMatching).synchronize(existing);
        var order = inOrder(trucks, repository, loans);
        order.verify(trucks).lockForFuelLoanCalculation(List.of(1L, 2L));
        order.verify(repository).save(existing);
        order.verify(loans).synchronizeCompanyTruckLoans(existing, 1L, "editor");
    }

    @Test void failedSaveDoesNotCalculateLoans() {
        prepareTruckAndUser(1L);
        when(repository.save(any())).thenThrow(new IllegalStateException("Save failed"));
        assertThrows(IllegalStateException.class, () -> service.createTruck(request(1L)));
        verifyNoInteractions(loans);
        verifyNoInteractions(temporaryMatching);
    }

    private void prepareTruckAndUser(Long truckId) {
        var setting = new sv.timdev.entity.DestinationSetting(); setting.setId(8L); setting.setCode("D"); setting.setName("Depot");
        var destination = new sv.timdev.entity.Destination(); destination.setId(9L); destination.setSetting(setting);
        destination.setCode("D"); destination.setName("Depot");
        when(settings.findByCodeOrName("D")).thenReturn(List.of(setting));
        when(destinations.findByDateAndTruckIdAndSettingId(LocalDate.of(2026, 9, 10), truckId, 8L))
                .thenReturn(List.of(destination));
        when(trucks.findById(truckId)).thenReturn(Optional.of(truck(truckId)));
        User user = new User(); user.setId(99L); user.setUsername("editor");
        when(users.findById(99L)).thenReturn(Optional.of(user));
    }

    private Truck truck(Long id) {
        Truck truck = new Truck(); truck.setId(id); truck.setLicensePlate("TEST-" + id); return truck;
    }

    private CompanyTruckRequestDTO request(Long truckId) {
        CompanyTruckRequestDTO dto = new CompanyTruckRequestDTO();
        dto.setTotalDestination("D");
        dto.setTruckId(truckId); dto.setDate(LocalDate.of(2026, 9, 10)); dto.setDeductionDate(LocalDate.of(2026, 9, 10)); dto.setTotalOilsChange(50.0);
        dto.setCreatedBy(99L); dto.setUpdatedBy(99L);
        return dto;
    }
}
