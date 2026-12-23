package sv.timdev.repository;

import java.time.LocalDateTime;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.domain.*;
import sv.timdev.entity.TruckNoFuleRecored;
import sv.timdev.enums.TruckSize;

public interface TruckArrivalRepository extends JpaRepository<TruckNoFuleRecored, Long> {

    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    java.util.Optional<TruckNoFuleRecored> findFirstByTruck_IdOrderByIdDesc(Long truckId);

    @EntityGraph(attributePaths = {"truck", "createdBy"})
    @Query("""
        select a from TruckNoFuleRecored a
        where (:fleet is null or a.fleet = :fleet)
        and locate(upper(:plate),upper(a.truck.licensePlate)) > 0
        and (:start is null or a.arrivedAt >= :start) and (:end is null or a.arrivedAt < :end)
        order by a.id desc
        """)
    Page<TruckNoFuleRecored> history(String plate, TruckSize fleet, LocalDateTime start, LocalDateTime end, Pageable page);
}
