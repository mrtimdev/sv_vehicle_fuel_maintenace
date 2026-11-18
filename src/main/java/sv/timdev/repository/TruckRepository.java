package sv.timdev.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import sv.timdev.entity.Truck;




@Repository
public interface TruckRepository extends JpaRepository<Truck, Long> {

  
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Truck t WHERE t.id IN :ids ORDER BY t.id")
    List<Truck> lockForMaintenance(@Param("ids") List<Long> ids);

    Optional<Truck> findByLicensePlate(String licensePlate);
    Optional<Truck> findByLicensePlateIgnoreCase(String licensePlate);
    boolean existsByLicensePlate(String licensePlate);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Truck t WHERE t.id IN :ids ORDER BY t.id")
    List<Truck> lockForFuelLoanCalculation(@Param("ids") List<Long> ids);


    List<Truck> findByLicensePlateContainingIgnoreCase(String licensePlate);

    Page<Truck> findByLicensePlateContainingIgnoreCase(String licensePlate, Pageable pageable);

    @Query("""
        SELECT t FROM Truck t
        WHERE t.id NOT IN (
            SELECT a.truck.id FROM Average a WHERE (:truckId IS NULL OR a.truck.id != :truckId)
        )
        """)
    List<Truck> findTrucksWithoutAverages(
            @Param("truckId") Long truckId
    );


    
    // Or if you want trucks without averages for specific measurements:
    @Query("SELECT t FROM Truck t WHERE t.id NOT IN " +
        "(SELECT a.truck.id FROM Average a WHERE a.measurement.id = :measurementId)")
    List<Truck> findTrucksWithoutAverageForMeasurement(@Param("measurementId") Long measurementId);
    

}
