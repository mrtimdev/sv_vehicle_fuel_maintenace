package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import sv.timdev.entity.User;
import sv.timdev.repository.UserRepository;

class UserFuelSetupPreservationTest {
    @Test void staleProfileCannotRestoreRevokedCabinetsOrConfirmLegacySetup() {
        var repository=mock(UserRepository.class);var service=new UserService();ReflectionTestUtils.setField(service,"userRepository",repository);
        var saved=new User();saved.setId(10L);saved.setFuelCabinetNos(Set.of());saved.setFuelShiftSetupConfirmed(false);
        var stale=new User();stale.setId(10L);stale.setFuelCabinetNos(Set.of(1,2));stale.setFuelShiftPhotosAllowed(true);stale.setFuelShiftSetupConfirmed(true);
        when(repository.lockForPermissionUpdate(10L)).thenReturn(Optional.of(saved));
        service.updateUser(stale);
        assertTrue(stale.getFuelCabinetNos().isEmpty());assertFalse(stale.isFuelShiftSetupConfirmed());assertFalse(stale.isFuelShiftPhotosAllowed());
        verify(repository).save(stale);
    }
}
