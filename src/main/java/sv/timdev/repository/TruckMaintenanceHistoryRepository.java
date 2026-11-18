package sv.timdev.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import sv.timdev.entity.TruckMaintenanceHistory;
import sv.timdev.enums.TruckMaintenanceType;

public interface TruckMaintenanceHistoryRepository extends JpaRepository<TruckMaintenanceHistory,Long> {
    Optional<TruckMaintenanceHistory> findByTruckMaintenanceId(Long id);
    @org.springframework.data.jpa.repository.Query("select h from TruckMaintenanceHistory h where h.truckMaintenance.id in :ids")
    java.util.List<TruckMaintenanceHistory> findByTruckMaintenanceIdIn(@org.springframework.data.repository.query.Param("ids") java.util.Collection<Long> ids);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select h from TruckMaintenanceHistory h where h.truckMaintenance.id=:id")
    Optional<TruckMaintenanceHistory> lockByTruckMaintenanceId(@org.springframework.data.repository.query.Param("id") Long id);
    Optional<TruckMaintenanceHistory> findByTruckIdAndMaintenanceTypeAndActiveTrue(Long truckId,TruckMaintenanceType type);
    @org.springframework.data.jpa.repository.Query("select h from TruckMaintenanceHistory h join fetch h.truckMaintenance m join fetch h.truck t where t.id in :ids order by h.id desc")
    java.util.List<TruckMaintenanceHistory> findForTruckStatuses(@org.springframework.data.repository.query.Param("ids") java.util.Collection<Long> ids);
    @org.springframework.data.jpa.repository.Query("select h.truckMaintenance from TruckMaintenanceHistory h where h.truck.id=:truckId and h.active=true and h.truckMaintenance.status=sv.timdev.enums.TruckMaintenanceStatus.CLOSED order by h.maintenanceType")
    java.util.List<sv.timdev.entity.TruckMaintenance> findCurrentClosed(@org.springframework.data.repository.query.Param("truckId") Long truckId);
    void deleteByTruckMaintenanceId(Long id);
}
