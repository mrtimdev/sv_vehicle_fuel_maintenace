package sv.timdev.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import sv.timdev.entity.TemporaryCompanyTruck;

public interface TemporaryCompanyTruckRepository extends JpaRepository<TemporaryCompanyTruck, Long> {
    @EntityGraph(attributePaths = "truck")
    List<TemporaryCompanyTruck> findByStatusAndCompanyTruckIsNullOrderByIdAsc(sv.timdev.dto.Status status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<TemporaryCompanyTruck> findByCompanyTruck_Id(Long companyTruckId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT t FROM TemporaryCompanyTruck t
            WHERE t.deductionDate = :date
              AND COALESCE(t.truck.licensePlate, '') = COALESCE(:licensePlate, '')
              AND t.companyTruck IS NULL
            ORDER BY t.id
            """)
    List<TemporaryCompanyTruck> findUnlinkedByLicensePlateAndDeductionDate(
            @Param("licensePlate") String licensePlate, @Param("date") LocalDate date);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM TemporaryCompanyTruck t WHERE t.id = :id")
    Optional<TemporaryCompanyTruck> findForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = "truck")
    @Query("""
            SELECT t FROM TemporaryCompanyTruck t
            WHERE (:startDate IS NULL OR t.date >= :startDate)
              AND (:endDate IS NULL OR t.date <= :endDate)
              AND (:query = '' OR LOWER(t.truck.licensePlate) LIKE LOWER(CONCAT('%', :query, '%'))
                   OR LOWER(t.totalDestination) LIKE LOWER(CONCAT('%', :query, '%')))
            """)
    Page<TemporaryCompanyTruck> search(@Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate, @Param("query") String query, Pageable pageable);
}
