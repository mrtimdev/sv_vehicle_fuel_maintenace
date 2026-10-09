package sv.timdev.service;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import sv.timdev.entity.*;
import sv.timdev.repository.ApplicationSettingRepository;

class TruckMaintenanceOperationSettingTest {
    @Test void defaultsOffAndUpdatesOnlyItsSettingAndEditor(){
        var repo=mock(ApplicationSettingRepository.class);var service=new ApplicationSettingService(repo);assertFalse(service.allowTruckMaintenanceStatus());
        var setting=new ApplicationSetting();setting.setRequireFuelShift(true);setting.setShowFatsAndOilMaintenance(false);when(repo.findFirstByOrderByIdAsc()).thenReturn(Optional.of(setting));var admin=new User();service.updateTruckMaintenanceStatus(true,admin);assertTrue(service.allowTruckMaintenanceStatus());assertSame(admin,setting.getUpdatedBy());assertTrue(setting.isRequireFuelShift());assertFalse(setting.isShowFatsAndOilMaintenance());verify(repo).save(setting);service.updateTruckMaintenanceStatus(false,admin);assertFalse(service.allowTruckMaintenanceStatus());
    }
    @Test void missingUpdatedRowThrowsRatherThanReportingSaved(){
        var repo=mock(ApplicationSettingRepository.class);var setting=new ApplicationSetting();org.springframework.test.util.ReflectionTestUtils.setField(setting,"id",1L);when(repo.findFirstByOrderByIdAsc()).thenReturn(Optional.of(setting));var service=new ApplicationSettingService(repo);assertThrows(IllegalStateException.class,()->service.updateSettings(false,false,false,false,false,null));assertThrows(IllegalStateException.class,()->service.updateTruckMaintenanceStatus(false,null));assertThrows(IllegalStateException.class,()->service.updateShowFatsAndOilMaintenance(false,null));
    }
}
