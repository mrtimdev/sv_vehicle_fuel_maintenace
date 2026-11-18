package sv.timdev.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import sv.timdev.entity.DriverAppBlocking;

public interface DriverAppBlockingRepository extends JpaRepository<DriverAppBlocking, Long>, JpaSpecificationExecutor<DriverAppBlocking> {
    boolean existsByTruckId(Long truckId);
    Optional<DriverAppBlocking> findByTruck_Id(Long truckId);
    List<DriverAppBlocking> findByTruck_IdIn(Collection<Long> truckIds);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from DriverAppBlocking b where b.id = :id")
    Optional<DriverAppBlocking> lockById(@Param("id") Long id);
}
