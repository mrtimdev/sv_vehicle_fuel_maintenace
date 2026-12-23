package sv.timdev.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import sv.timdev.entity.ApplicationSetting;

public interface ApplicationSettingRepository extends JpaRepository<ApplicationSetting, Long> {
    Optional<ApplicationSetting> findFirstByOrderByIdAsc();
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select s from ApplicationSetting s order by s.id")
    java.util.List<ApplicationSetting> lockSettings();
    @org.springframework.data.jpa.repository.Modifying(clearAutomatically=true,flushAutomatically=true)
    @org.springframework.data.jpa.repository.Query("update ApplicationSetting s set s.showFatsAndOilMaintenance=:show,s.updatedBy=:admin,s.updatedAt=:now where s.id=:id")
    int updateMaintenanceVisibility(@org.springframework.data.repository.query.Param("id") Long id,@org.springframework.data.repository.query.Param("show") boolean show,@org.springframework.data.repository.query.Param("admin") sv.timdev.entity.User admin,@org.springframework.data.repository.query.Param("now") java.time.LocalDateTime now);
    @org.springframework.data.jpa.repository.Modifying(clearAutomatically=true,flushAutomatically=true)
    @org.springframework.data.jpa.repository.Query("update ApplicationSetting s set s.allowTruckMaintenanceStatus=:allowed,s.updatedBy=:admin,s.updatedAt=:now where s.id=:id")
    int updateTruckMaintenanceStatus(@org.springframework.data.repository.query.Param("id") Long id,@org.springframework.data.repository.query.Param("allowed") boolean allowed,@org.springframework.data.repository.query.Param("admin") sv.timdev.entity.User admin,@org.springframework.data.repository.query.Param("now") java.time.LocalDateTime now);
    @org.springframework.data.jpa.repository.Modifying(clearAutomatically=true,flushAutomatically=true)
    @org.springframework.data.jpa.repository.Query("update ApplicationSetting s set s.requireFuelCabinetSetup=:required,s.updatedBy=:admin,s.updatedAt=:now where s.id=:id")
    int updateFuelCabinetSetup(@org.springframework.data.repository.query.Param("id") Long id,@org.springframework.data.repository.query.Param("required") boolean required,@org.springframework.data.repository.query.Param("admin") sv.timdev.entity.User admin,@org.springframework.data.repository.query.Param("now") java.time.LocalDateTime now);
    @org.springframework.data.jpa.repository.Modifying(clearAutomatically=true,flushAutomatically=true)
    @org.springframework.data.jpa.repository.Query("update ApplicationSetting s set s.requireFuelShift=:required,s.updatedBy=:admin,s.updatedAt=:now where s.id=:id")
    int updateFuelShift(@org.springframework.data.repository.query.Param("id") Long id,@org.springframework.data.repository.query.Param("required") boolean required,@org.springframework.data.repository.query.Param("admin") sv.timdev.entity.User admin,@org.springframework.data.repository.query.Param("now") java.time.LocalDateTime now);
    @org.springframework.data.jpa.repository.Modifying(clearAutomatically=true,flushAutomatically=true)
    @org.springframework.data.jpa.repository.Query("update ApplicationSetting s set s.showFatsAndOilMaintenance=:show,s.allowTruckMaintenanceStatus=:allowed,s.requireFuelCabinetSetup=:cabinet,s.requireFuelShift=:shift,s.checkTruckMaintenanceDuplicates=:duplicates,s.truckMaintenanceDuplicateFields=:fields,s.fuelDistanceSync=:sync,s.fuelTripSync=:trips,s.arrivalAutoReply=:reply,s.arrivalReminderMinutes=:minutes,s.updatedBy=:admin,s.updatedAt=:now where s.id=:id")
    int updateAllSettings(@org.springframework.data.repository.query.Param("id") Long id,@org.springframework.data.repository.query.Param("show") boolean show,@org.springframework.data.repository.query.Param("allowed") boolean allowed,@org.springframework.data.repository.query.Param("cabinet") boolean cabinet,@org.springframework.data.repository.query.Param("shift") boolean shift,@org.springframework.data.repository.query.Param("duplicates") boolean duplicates,@org.springframework.data.repository.query.Param("fields") String fields,@org.springframework.data.repository.query.Param("sync") boolean sync,@org.springframework.data.repository.query.Param("trips") boolean trips,@org.springframework.data.repository.query.Param("reply") boolean reply,@org.springframework.data.repository.query.Param("minutes") int minutes,@org.springframework.data.repository.query.Param("admin") sv.timdev.entity.User admin,@org.springframework.data.repository.query.Param("now") java.time.LocalDateTime now);
}
