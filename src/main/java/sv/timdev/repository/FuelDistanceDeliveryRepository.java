package sv.timdev.repository;

import java.time.LocalDate;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;
import sv.timdev.entity.FuelDistanceDelivery;

public interface FuelDistanceDeliveryRepository extends JpaRepository<FuelDistanceDelivery, String> {
    boolean existsByRecordKeyAndDistanceIdIsNotNull(String recordKey);

    boolean existsByRecordKeyAndDuplicateOfIsNotNull(String recordKey);
    java.util.List<FuelDistanceDelivery> findByDuplicateOfOrderByRecordKey(String owner);

    @Query("select count(a) > 0 from TruckActivity a where a.source = :source and a.recordId = :id and a.action = 'IMPORT'")
    boolean wasImported(String source, Long id);

    @Query("""
        select d.recordKey from CompanyTruck c
        join FuelDistanceDelivery d on d.recordKey = concat('BIG-', c.id)
        where c.truck.id = :truckId and c.date = :date and c.id <> :id
          and (c.clearStatus is null or c.clearStatus <> sv.timdev.enums.ClearStatus.CLEARED)
          and lower(trim(c.totalDestination)) = lower(trim(:destination))
          and d.duplicateOf is null and d.km = :km and d.tripDate = :date
        order by c.id
        """)
    java.util.List<String> ownersBig(Long truckId, LocalDate date, Long id, String destination, double km);

    @Query("""
        select d.recordKey from CompanySmallTruck c
        join FuelDistanceDelivery d on d.recordKey = concat('SMALL-', c.id)
        where c.truck.id = :truckId and c.date = :date and c.id <> :id
          and (c.clearStatus is null or c.clearStatus <> sv.timdev.enums.ClearStatus.CLEARED)
          and lower(trim(c.totalDestination)) = lower(trim(:destination))
          and d.duplicateOf is null and d.km = :km and d.tripDate = :date
        order by c.id
        """)
    java.util.List<String> ownersSmall(Long truckId, LocalDate date, Long id, String destination, double km);

    // Deleted rows have no index on which to offer the normal Retry action.
    @Query(value = """
            select d.* from fuel_distance_delivery d
            left join company_trucks b on d.record_key = concat('BIG-', b.id)
            left join company_small_trucks s on d.record_key = concat('SMALL-', s.id)
            where d.distance_id is null and d.last_attempt_at is not null
              and b.id is null and s.id is null
            order by d.last_attempt_at desc
            """, nativeQuery = true)
    java.util.List<FuelDistanceDelivery> failedDeletions();

    // A late failure must never replace a receipt from another request.
    @Modifying
    @Transactional
    @Query(value = """
            insert into fuel_distance_delivery (record_key, plate, trip_date, km, last_attempt_at)
            values (:recordKey, :plate, :tripDate, :km, current_timestamp)
            on duplicate key update last_attempt_at = case when distance_id is null then current_timestamp else last_attempt_at end
            """, nativeQuery = true)
    void recordFailure(String recordKey, String plate, LocalDate tripDate, double km);
}
