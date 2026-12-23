package sv.timdev.repository;

import java.time.LocalDate;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import sv.timdev.dto.Status;
import sv.timdev.entity.CompanySmallTruck;
import sv.timdev.entity.Destination;
import sv.timdev.entity.Truck;
import sv.timdev.enums.ReviseStatus;

@Repository
public interface CompanySmallTruckRepository extends JpaRepository<CompanySmallTruck, Long> {
        @Query("select c.truck.id from CompanySmallTruck c where c.id=:id")
        Optional<Long> findGarageArrivalTruckId(@Param("id") Long id);
        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select c from CompanySmallTruck c join fetch c.truck where c.id=:id")
        Optional<CompanySmallTruck> lockForGarageArrival(@Param("id") Long id);

        @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"truck"})
        List<CompanySmallTruck> findByFuelShift_IdOrderByIdAsc(Long shiftId);

        List<CompanySmallTruck> findByTruck_IdAndStatusOrderByIdAsc(Long truckId, Status status);

        @Query("""
                SELECT c FROM CompanySmallTruck c JOIN FETCH c.truck
                WHERE c.date = :date
                  AND COALESCE(c.truck.licensePlate, '') = COALESCE(:licensePlate, '')
                  AND NOT EXISTS (SELECT t.id FROM TemporaryCompanySmallTruck t WHERE t.companySmallTruck = c)
                ORDER BY c.id
                """)
        List<CompanySmallTruck> findSyncPreviewCandidatesByDate(
                @Param("licensePlate") String licensePlate, @Param("date") LocalDate date);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("""
                SELECT c FROM CompanySmallTruck c
                WHERE c.date = :date
                  AND COALESCE(c.truck.licensePlate, '') = COALESCE(:licensePlate, '')
                  AND NOT EXISTS (SELECT t.id FROM TemporaryCompanySmallTruck t WHERE t.companySmallTruck = c)
                ORDER BY c.id
                """)
        List<CompanySmallTruck> findUnlinkedByLicensePlateAndDate(
                @Param("licensePlate") String licensePlate, @Param("date") LocalDate date);


        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("SELECT c FROM CompanySmallTruck c WHERE c.id = :id")
        Optional<CompanySmallTruck> findForDeliveryOrderUpdate(@Param("id") Long id);

        List<CompanySmallTruck> findByTruck_LicensePlateContaining(String licensePlate, Sort sort);

        // Non-paginated search by Truck License Plate
        List<CompanySmallTruck> findByTruck_LicensePlateContainingIgnoreCase(String licensePlate);

        // Paginated search by Truck License Plate
        Page<CompanySmallTruck> findByTruck_LicensePlateContainingIgnoreCase(String licensePlate, Pageable pageable);

        @Query("SELECT c FROM CompanySmallTruck c JOIN FETCH c.truck")
        List<CompanySmallTruck> findAllWithTruck();

        @Query("SELECT c FROM CompanySmallTruck c JOIN FETCH c.truck WHERE LOWER(c.truck.licensePlate) LIKE LOWER(CONCAT('%', :licensePlate, '%'))")
        Page<CompanySmallTruck> findByTruckLicensePlateWithTruck(@Param("licensePlate") String licensePlate,
                        Pageable pageable);

        boolean existsByTruckAndDate(Truck truck, LocalDate date);

        Optional<CompanySmallTruck> findByTruckAndDate(Truck truck, LocalDate date);

        List<CompanySmallTruck> findAllByDateAndTruck_IdAndTotalDestinationAndTotalKmAndStatus(
                        LocalDate date,
                        Long truckId,
                        String totalDestination,
                        Double totalKm,
                        Status status);

        @Query("""
                        SELECT c FROM CompanySmallTruck c
                        JOIN FETCH c.truck t
                        WHERE c.reviseStatus = :reviseStatus
                          AND (:status IS NULL OR c.status = :status)
                          AND (:query IS NULL OR :query = ''
                               OR LOWER(t.licensePlate) LIKE LOWER(CONCAT('%', :query, '%'))
                               OR LOWER(c.totalDestination) LIKE LOWER(CONCAT('%', :query, '%')))
                        ORDER BY c.date DESC, t.licensePlate, c.id DESC
                        """)
        List<CompanySmallTruck> findRevisions(
                        @Param("reviseStatus") ReviseStatus reviseStatus,
                        @Param("status") Status status,
                        @Param("query") String query);

        @Query(value = """
                        SELECT c FROM CompanySmallTruck c
                        JOIN FETCH c.truck t
                        WHERE c.reviseStatus = :reviseStatus
                          AND (:status IS NULL OR c.status = :status)
                          AND (:query IS NULL OR :query = ''
                               OR LOWER(t.licensePlate) LIKE LOWER(CONCAT('%', :query, '%'))
                               OR LOWER(c.totalDestination) LIKE LOWER(CONCAT('%', :query, '%')))
                          AND (:startDate IS NULL OR c.date >= :startDate)
                          AND (:endDate IS NULL OR c.date <= :endDate)
                        """, countQuery = """
                        SELECT COUNT(c) FROM CompanySmallTruck c
                        JOIN c.truck t
                        WHERE c.reviseStatus = :reviseStatus
                          AND (:status IS NULL OR c.status = :status)
                          AND (:query IS NULL OR :query = ''
                               OR LOWER(t.licensePlate) LIKE LOWER(CONCAT('%', :query, '%'))
                               OR LOWER(c.totalDestination) LIKE LOWER(CONCAT('%', :query, '%')))
                          AND (:startDate IS NULL OR c.date >= :startDate)
                          AND (:endDate IS NULL OR c.date <= :endDate)
                        """)
        Page<CompanySmallTruck> findRevisionsPage(
                        @Param("reviseStatus") ReviseStatus reviseStatus,
                        @Param("status") Status status,
                        @Param("query") String query,
                        @Param("startDate") LocalDate startDate,
                        @Param("endDate") LocalDate endDate,
                        Pageable pageable);

        List<CompanySmallTruck> findByStatus(Status status);

        Page<CompanySmallTruck> findByStatus(Status status, Pageable pageable);

        @Query("""
                                SELECT c
                                FROM CompanySmallTruck c
                                JOIN FETCH c.truck t
                                WHERE LOWER(t.licensePlate) LIKE LOWER(CONCAT('%', :licensePlate, '%'))
                                AND c.status = :status
                        """)
        List<CompanySmallTruck> findByLicensePlateContainingAndStatus(
                        @Param("licensePlate") String licensePlate,
                        @Param("status") Status status);

        @Query("""
                                SELECT c
                                FROM CompanySmallTruck c
                                JOIN c.truck t
                                WHERE LOWER(t.licensePlate) LIKE LOWER(CONCAT('%', :licensePlate, '%'))
                                AND c.status = :status
                        """)
        Page<CompanySmallTruck> findByLicensePlateContainingAndStatus(
                        @Param("licensePlate") String licensePlate,
                        @Param("status") Status status,
                        Pageable pageable);

        @Query("""
                                SELECT c
                                FROM CompanySmallTruck c
                                JOIN c.truck t
                                WHERE LOWER(t.licensePlate) LIKE LOWER(CONCAT('%', :licensePlate, '%'))
                                AND c.status IN :statuses
                        """)
        Page<CompanySmallTruck> findByLicensePlateContainingAndStatusIn(
                        @Param("licensePlate") String licensePlate,
                        @Param("statuses") List<Status> statuses,
                        Pageable pageable);

        @Query("""
                                SELECT c
                                FROM CompanySmallTruck c
                                WHERE (:startDate IS NULL OR c.date >= :startDate)
                                AND (:endDate IS NULL OR c.date <= :endDate)
                                AND (
                                        :query IS NULL
                                        OR LOWER(c.truck.licensePlate) LIKE LOWER(CONCAT('%', :query, '%'))
                                        OR LOWER(c.totalDestination) LIKE LOWER(CONCAT('%', :query, '%'))
                                )
                        """)
        Page<CompanySmallTruck> findByFilterQueriesPage(
                        @Param("startDate") LocalDate startDate,
                        @Param("endDate") LocalDate endDate,
                        @Param("query") String query,
                        Pageable pageable);

        @Query("""
                                SELECT c
                                FROM CompanySmallTruck c
                                WHERE (:startDate IS NULL OR DATE(c.deductedAt) >= :startDate)
                                AND (:endDate IS NULL OR DATE(c.deductedAt) <= :endDate)
                                AND (
                                        :query IS NULL
                                        OR LOWER(c.truck.licensePlate) LIKE LOWER(CONCAT('%', :query, '%'))
                                        OR LOWER(c.totalDestination) LIKE LOWER(CONCAT('%', :query, '%'))
                                )
                                AND (:status IS NULL OR c.status = :status)
                                AND (:status <> sv.timdev.dto.Status.PENDING OR c.clearStatus = sv.timdev.enums.ClearStatus.PENDING OR :status IS NULL)
                        """)
        Page<CompanySmallTruck> findByFilterQueriesPageAndStatus(
                        @Param("startDate") LocalDate startDate,
                        @Param("endDate") LocalDate endDate,
                        @Param("query") String query,
                        Pageable pageable,
                        @Param("status") Status status);

        @Query("""
                                SELECT c
                                FROM CompanySmallTruck c
                                LEFT JOIN FuelDistanceDelivery d ON d.recordKey = CONCAT('SMALL-', c.id)
                                    AND d.lastAttemptAt IS NOT NULL
                                WHERE (:startDate IS NULL OR DATE(c.deductedAt) >= :startDate)
                                AND (:endDate IS NULL OR DATE(c.deductedAt) <= :endDate)
                                AND (
                                        :query IS NULL
                                        OR LOWER(c.truck.licensePlate) LIKE LOWER(CONCAT('%', :query, '%'))
                                        OR LOWER(c.totalDestination) LIKE LOWER(CONCAT('%', :query, '%'))
                                )
                                AND (:status IS NULL OR c.status = :status)
                                AND (:syncStatus = 'NOT_SYNCED' OR :clearStatus IS NOT NULL OR :status <> sv.timdev.dto.Status.PENDING OR c.clearStatus = sv.timdev.enums.ClearStatus.PENDING OR c.clearStatus IS NULL OR :status IS NULL)
                                AND (:reviseStatus IS NULL OR COALESCE(c.reviseStatus, sv.timdev.enums.ReviseStatus.PENDING) = :reviseStatus)
                                AND (:clearStatus IS NULL OR COALESCE(c.clearStatus, sv.timdev.enums.ClearStatus.PENDING) = :clearStatus)
                                AND (:syncStatus IS NULL
                                    OR (:syncStatus = 'NOT_SYNCED' AND c.status = sv.timdev.dto.Status.PENDING AND d.recordKey IS NULL)
                                    OR (:syncStatus = 'NONE' AND c.status = sv.timdev.dto.Status.DEDUCTED AND d.recordKey IS NULL)
                                    OR (:syncStatus = 'SYNCED' AND d.distanceId IS NOT NULL)
                                    OR (:syncStatus = 'FAILED' AND d.recordKey IS NOT NULL AND d.distanceId IS NULL)
                                )
                        """)
        Page<CompanySmallTruck> findIndexFiltered(
                        @Param("startDate") LocalDate startDate,
                        @Param("endDate") LocalDate endDate,
                        @Param("query") String query,
                        Pageable pageable,
                        @Param("status") Status status,
                        @Param("reviseStatus") sv.timdev.enums.ReviseStatus reviseStatus,
                        @Param("clearStatus") sv.timdev.enums.ClearStatus clearStatus,
                        @Param("syncStatus") String syncStatus);

        @Query("""
                                SELECT c
                                FROM CompanySmallTruck c
                                WHERE (:startDate IS NULL OR c.date >= :startDate)
                                AND (:endDate IS NULL OR c.date <= :endDate)
                                AND (
                                        :query IS NULL
                                        OR LOWER(c.truck.licensePlate) LIKE LOWER(CONCAT('%', :query, '%'))
                                        OR LOWER(c.totalDestination) LIKE LOWER(CONCAT('%', :query, '%'))
                                )
                        """)
        List<CompanySmallTruck> findByFilterQueriesList(
                        @Param("startDate") LocalDate startDate,
                        @Param("endDate") LocalDate endDate,
                        @Param("query") String query,
                        Pageable pageable);

        @Query("""
                                SELECT c
                                FROM CompanySmallTruck c
                                WHERE (:startDate IS NULL OR c.date >= :startDate)
                                AND (:endDate IS NULL OR c.date <= :endDate)
                                AND (
                                        :query IS NULL
                                        OR LOWER(c.truck.licensePlate) LIKE LOWER(CONCAT('%', :query, '%'))
                                        OR LOWER(c.totalDestination) LIKE LOWER(CONCAT('%', :query, '%'))
                                )
                        """)
        List<CompanySmallTruck> findByFilterQueriesListAndSort(
                        @Param("startDate") LocalDate startDate,
                        @Param("endDate") LocalDate endDate,
                        @Param("query") String query,
                        Sort sort);

        String ENTRY_DATE_QUERY = """
                                SELECT c
                                FROM CompanySmallTruck c
                                WHERE (:startDate IS NULL OR c.date >= :startDate)
                                AND (:endDate IS NULL OR c.date <= :endDate)
                                AND (
                                        :query IS NULL
                                        OR LOWER(c.truck.licensePlate) LIKE LOWER(CONCAT('%', :query, '%'))
                                        OR LOWER(c.totalDestination) LIKE LOWER(CONCAT('%', :query, '%'))
                                )
                                AND (:status IS NULL OR c.status = :status)
                                AND (:status <> sv.timdev.dto.Status.PENDING OR c.clearStatus = sv.timdev.enums.ClearStatus.PENDING OR :status IS NULL)
                        """;

        @Query(ENTRY_DATE_QUERY)
        Page<CompanySmallTruck> findPageByEntryDateAndStatus(
                        @Param("startDate") LocalDate startDate,
                        @Param("endDate") LocalDate endDate,
                        @Param("query") String query,
                        Pageable pageable,
                        @Param("status") Status status);

        @Query(ENTRY_DATE_QUERY)
        List<CompanySmallTruck> findByFilterQueriesListAndSortAndStatus(
                        @Param("startDate") LocalDate startDate,
                        @Param("endDate") LocalDate endDate,
                        @Param("query") String query,
                        Sort sort,
                        @Param("status") Status status);

        // Optional (Update case – ignore same record)
        boolean existsByDateAndTruck_IdAndTotalDestinationAndIdNot(
                        LocalDate date,
                        Long truckId,
                        String totalDestination,
                        Long id);

        @Query("""
                        SELECT d FROM CompanySmallTruck d
                        LEFT JOIN d.truck t
                        WHERE d.status = :status
                        AND (
                        :q IS NULL
                        OR LOWER(t.licensePlate) LIKE LOWER(CONCAT('%', :q, '%'))
                        OR LOWER(d.totalDestination) LIKE LOWER(CONCAT('%', :q, '%'))
                        )
                        AND (:companySmallTruckId IS NULL OR d.id <> :companySmallTruckId)
                        ORDER BY d.id DESC
                        """)
        List<CompanySmallTruck> searchPending(
                        @Param("status") Status status,
                        @Param("q") String q,
                        @Param("companySmallTruckId") Long companySmallTruckId);

}
