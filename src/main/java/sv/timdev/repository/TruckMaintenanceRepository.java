package sv.timdev.repository;
import sv.timdev.entity.TruckMaintenance;
import org.springframework.data.jpa.repository.*;
import jakarta.persistence.LockModeType;
import java.util.Optional;
public interface TruckMaintenanceRepository extends JpaRepository<TruckMaintenance,Long>, JpaSpecificationExecutor<TruckMaintenance> {
 @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select f from TruckMaintenance f where f.id = :id")
 Optional<TruckMaintenance> lockById(Long id);
 @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select f from TruckMaintenance f where f.id in :ids order by f.id")
 java.util.List<TruckMaintenance> lockSelected(java.util.List<Long> ids);
 boolean existsByDuplicateKeyAndIdNot(String duplicateKey,Long id);
 boolean existsByDuplicateKey(String duplicateKey);
 Optional<TruckMaintenance> findFirstByDuplicateKey(String duplicateKey);
}
