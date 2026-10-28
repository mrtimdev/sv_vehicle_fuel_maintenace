package sv.timdev.repository;

import java.time.LocalDate;
import java.util.List;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sv.timdev.entity.FuelLoan;
import sv.timdev.enums.FuelLoanStatus;

public interface FuelLoanRepository extends JpaRepository<FuelLoan, Long> {
    @EntityGraph(attributePaths = "truck")
    Page<FuelLoan> findByTruck_LicensePlateContainingIgnoreCase(String licensePlate, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<FuelLoan> findByTruck_IdAndStatusNotOrderByIdAsc(Long truckId, FuelLoanStatus status);

    @EntityGraph(attributePaths = "truck")
    @Query("""
        SELECT f FROM FuelLoan f
        WHERE (:startDate IS NULL OR f.date >= :startDate)
          AND (:endDate IS NULL OR f.date <= :endDate)
          AND (:licensePlate IS NULL OR :licensePlate = '' OR LOWER(f.truck.licensePlate) LIKE LOWER(CONCAT('%', :licensePlate, '%')))
          AND (:status IS NULL OR f.status = :status)
    """)
    Page<FuelLoan> findFiltered(
        @Param("startDate") LocalDate startDate,
        @Param("endDate") LocalDate endDate,
        @Param("licensePlate") String licensePlate,
        @Param("status") FuelLoanStatus status,
        Pageable pageable
    );

    @EntityGraph(attributePaths = "truck")
    @Query("SELECT f FROM FuelLoan f WHERE f.id IN :ids ORDER BY f.date DESC, f.id DESC")
    List<FuelLoan> findAllWithTruckByIdIn(@Param("ids") List<Long> ids);
}
