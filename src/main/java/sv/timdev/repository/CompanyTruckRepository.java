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
import sv.timdev.entity.CompanyTruck;
import sv.timdev.entity.Truck;
import sv.timdev.enums.ReviseStatus;

@Repository
public interface CompanyTruckRepository extends JpaRepository<CompanyTruck, Long> {
        @Query("select c.truck.id from CompanyTruck c where c.id=:id")
        Optional<Long> findGarageArrivalTruckId(@Param("id") Long id);
        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select c from CompanyTruck c join fetch c.truck where c.id=:id")
        Optional<CompanyTruck> lockForGarageArrival(@Param("id") Long id);

        @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"truck"})
        List<CompanyTruck> findByFuelShift_IdOrderByIdAsc(Long shiftId);


        @Query("""
                SELECT c FROM CompanyTruck c JOIN FETCH c.truck
                WHERE c.date = :date
                  AND COALESCE(c.truck.licensePlate, '') = COALESCE(:licensePlate, '')
                  AND NOT EXISTS (SELECT t.id FROM TemporaryCompanyTruck t WHERE t.companyTruck = c)
                ORDER BY c.id
                """)
        List<CompanyTruck> findSyncPreviewCandidatesByDate(
                @Param("licensePlate") String licensePlate, @Param("date") LocalDate date);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("""
                SELECT c FROM CompanyTruck c
                WHERE c.date = :date
                  AND COALESCE(c.truck.licensePlate, '') = COALESCE(:licensePlate, '')
                  AND NOT EXISTS (SELECT t.id FROM TemporaryCompanyTruck t WHERE t.companyTruck = c)
                ORDER BY c.id
                """)
        List<CompanyTruck> findUnlinkedByLicensePlateAndDate(
                @Param("licensePlate") String licensePlate, @Param("date") LocalDate date);


        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("SELECT c FROM CompanyTruck c WHERE c.id = :id")
        Optional<CompanyTruck> findForDeliveryOrderUpdate(@Param("id") Long id);

        List<CompanyTruck> findByTruck_LicensePlateContaining(String licensePlate, Sort sort);

        // Non-paginated search by Truck License Plate
        List<CompanyTruck> findByTruck_LicensePlateContainingIgnoreCase(String licensePlate);

        // Paginated search by Truck License Plate
        Page<CompanyTruck> findByTruck_LicensePlateContainingIgnoreCase(String licensePlate, Pageable pageable);

        @Query("SELECT c FROM CompanyTruck c JOIN FETCH c.truck")
        List<CompanyTruck> findAllWithTruck();

        @Query("SELECT c FROM CompanyTruck c JOIN FETCH c.truck WHERE LOWER(c.truck.licensePlate) LIKE LOWER(CONCAT('%', :licensePlate, '%'))")
        Page<CompanyTruck> findByTruckLicensePlateWithTruck(@Param("licensePlate") String licensePlate,
                        Pageable pageable);

        boolean existsByTruckAndDate(Truck truck, LocalDate date);

        Optional<CompanyTruck> findByTruckAndDate(Truck truck, LocalDate date);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        List<CompanyTruck> findAllByDateAndTruck_Id(LocalDate date, Long truckId);

        List<CompanyTruck> findAllByDateAndTruck_IdAndTotalDestinationAndTotalKmAndStatus(
                        LocalDate date,
                        Long truckId,
                        String totalDestination,
                        Double totalKm,
                        Status status);

        @Query("""
                        SELECT c FROM CompanyTruck c
                        JOIN FETCH c.truck t
                        WHERE c.reviseStatus = :reviseStatus
                          AND (:status IS NULL OR c.status = :status)
                          AND (:query IS NULL OR :query = ''
                               OR LOWER(t.licensePlate) LIKE LOWER(CONCAT('%', :query, '%'))
                               OR LOWER(c.totalDestination) LIKE LOWER(CONCAT('%', :query, '%')))
                        ORDER BY c.date DESC, t.licensePlate, c.id DESC
                        """)
        List<CompanyTruck> findRevisions(
                        @Param("reviseStatus") ReviseStatus reviseStatus,
                        @Param("status") Status status,
                        @Param("query") String query);

        @Query(value = """
                        SELECT c FROM CompanyTruck c
                        JOIN FETCH c.truck t
                        WHERE c.reviseStatus = :reviseStatus
                          AND (:status IS NULL OR c.status = :status)
                          AND (:query IS NULL OR :query = ''
                               OR LOWER(t.licensePlate) LIKE LOWER(CONCAT('%', :query, '%'))
                               OR LOWER(c.totalDestination) LIKE LOWER(CONCAT('%', :query, '%')))
                          AND (:startDate IS NULL OR c.date >= :startDate)
                          AND (:endDate IS NULL OR c.date <= :endDate)
                        """, countQuery = """
                        SELECT COUNT(c) FROM CompanyTruck c
                        JOIN c.truck t
                        WHERE c.reviseStatus = :reviseStatus
                          AND (:status IS NULL OR c.status = :status)
                          AND (:query IS NULL OR :query = ''
                               OR LOWER(t.licensePlate) LIKE LOWER(CONCAT('%', :query, '%'))
                               OR LOWER(c.totalDestination) LIKE LOWER(CONCAT('%', :query, '%')))
                          AND (:startDate IS NULL OR c.date >= :startDate)
                          AND (:endDate IS NULL OR c.date <= :endDate)
                        """)
        Page<CompanyTruck> findRevisionsPage(
                        @Param("reviseStatus") ReviseStatus reviseStatus,
                        @Param("status") Status status,
                        @Param("query") String query,
                        @Param("startDate") LocalDate startDate,
                        @Param("endDate") LocalDate endDate,
                        Pageable pageable);

        List<CompanyTruck> findByStatus(Status status);

        @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
        List<CompanyTruck> findByTruck_IdAndStatusOrderByIdAsc(Long truckId, Status status);

        @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
        @Query("""
                        SELECT c FROM CompanyTruck c
                        WHERE c.id IN (SELECT u.companyTruck.id FROM FuelLoanUsage u WHERE u.fuelLoan.id = :loanId)
                        ORDER BY c.id
                        """)
        List<CompanyTruck> findUsedByFuelLoanForUpdate(@Param("loanId") Long loanId);

        Page<CompanyTruck> findByStatus(Status status, Pageable pageable);

        @Query("""
                                SELECT c
                                FROM CompanyTruck c
                                JOIN FETCH c.truck t
                                WHERE LOWER(t.licensePlate) LIKE LOWER(CONCAT('%', :licensePlate, '%'))
                                AND c.status = :status
                        """)
        List<CompanyTruck> findByLicensePlateContainingAndStatus(
                        @Param("licensePlate") String licensePlate,
                        @Param("status") Status status);

        @Query("""
                                SELECT c
                                FROM CompanyTruck c
                                JOIN c.truck t
                                WHERE LOWER(t.licensePlate) LIKE LOWER(CONCAT('%', :licensePlate, '%'))
                                AND c.status = :status
                        """)
        Page<CompanyTruck> findByLicensePlateContainingAndStatus(
                        @Param("licensePlate") String licensePlate,
                        @Param("status") Status status,
                        Pageable pageable);

        @Query("""
                                SELECT c
                                FROM CompanyTruck c
                                JOIN c.truck t
                                WHERE LOWER(t.licensePlate) LIKE LOWER(CONCAT('%', :licensePlate, '%'))
                                AND c.status IN :statuses
                        """)
        Page<CompanyTruck> findByLicensePlateContainingAndStatusIn(
                        @Param("licensePlate") String licensePlate,
                        @Param("statuses") List<Status> statuses,
                        Pageable pageable);

        @Query("""
                                SELECT c
                                FROM CompanyTruck c
                                WHERE (:startDate IS NULL OR c.date >= :startDate)
                                AND (:endDate IS NULL OR c.date <= :endDate)
                                AND (
                                        :query IS NULL
                                        OR LOWER(c.truck.licensePlate) LIKE LOWER(CONCAT('%', :query, '%'))
                                        OR LOWER(c.totalDestination) LIKE LOWER(CONCAT('%', :query, '%'))
                                )
                        """)
        Page<CompanyTruck> findByFilterQueriesPage(
                        @Param("startDate") LocalDate startDate,
                        @Param("endDate") LocalDate endDate,
                        @Param("query") String query,
                        Pageable pageable);

        @Query("""
                                SELECT c
                                FROM CompanyTruck c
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
        Page<CompanyTruck> findByFilterQueriesPageAndStatus(
                        @Param("startDate") LocalDate startDate,
                        @Param("endDate") LocalDate endDate,
                        @Param("query") String query,
                        Pageable pageable,
                        @Param("status") Status status);

        @Query("""
                                SELECT c
                                FROM CompanyTruck c
                                WHERE (:startDate IS NULL OR DATE(c.deductedAt) >= :startDate)
                                AND (:endDate IS NULL OR DATE(c.deductedAt) <= :endDate)
                                AND (
                                        :query IS NULL
                                        OR LOWER(c.truck.licensePlate) LIKE LOWER(CONCAT('%', :query, '%'))
                                        OR LOWER(c.totalDestination) LIKE LOWER(CONCAT('%', :query, '%'))
                                )
                                AND (:licensePlate IS NULL OR :licensePlate = '' OR LOWER(c.truck.licensePlate) LIKE LOWER(CONCAT('%', :licensePlate, '%')))
                                AND (:status IS NULL OR c.status = :status)
                                AND (:status <> sv.timdev.dto.Status.PENDING OR c.clearStatus = sv.timdev.enums.ClearStatus.PENDING OR :status IS NULL)
                        """)
        Page<CompanyTruck> findReportWithLicensePlate(
                        @Param("startDate") LocalDate startDate,
                        @Param("endDate") LocalDate endDate,
                        @Param("query") String query,
                        @Param("licensePlate") String licensePlate,
                        Pageable pageable,
                        @Param("status") Status status);

        @Query("""
                                SELECT c
                                FROM CompanyTruck c
                                LEFT JOIN FuelDistanceDelivery d ON d.recordKey = CONCAT('BIG-', c.id)
                                    AND d.lastAttemptAt IS NOT NULL
                                WHERE (:startDate IS NULL OR DATE(c.deductedAt) >= :startDate)
                                AND (:endDate IS NULL OR DATE(c.deductedAt) <= :endDate)
                                AND (
                                        :query IS NULL
                                        OR LOWER(c.truck.licensePlate) LIKE LOWER(CONCAT('%', :query, '%'))
                                        OR LOWER(c.totalDestination) LIKE LOWER(CONCAT('%', :query, '%'))
                                )
                                AND (:licensePlate IS NULL OR :licensePlate = '' OR LOWER(c.truck.licensePlate) LIKE LOWER(CONCAT('%', :licensePlate, '%')))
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
        Page<CompanyTruck> findIndexFiltered(
                        @Param("startDate") LocalDate startDate,
                        @Param("endDate") LocalDate endDate,
                        @Param("query") String query,
                        @Param("licensePlate") String licensePlate,
                        Pageable pageable,
                        @Param("status") Status status,
                        @Param("reviseStatus") sv.timdev.enums.ReviseStatus reviseStatus,
                        @Param("clearStatus") sv.timdev.enums.ClearStatus clearStatus,
                        @Param("syncStatus") String syncStatus);

        @Query("""
                                SELECT c
                                FROM CompanyTruck c
                                WHERE (:startDate IS NULL OR c.date >= :startDate)
                                AND (:endDate IS NULL OR c.date <= :endDate)
                                AND (
                                        :query IS NULL
                                        OR LOWER(c.truck.licensePlate) LIKE LOWER(CONCAT('%', :query, '%'))
                                        OR LOWER(c.totalDestination) LIKE LOWER(CONCAT('%', :query, '%'))
                                )
                        """)
        List<CompanyTruck> findByFilterQueriesList(
                        @Param("startDate") LocalDate startDate,
                        @Param("endDate") LocalDate endDate,
                        @Param("query") String query,
                        Pageable pageable);

        @Query("""
                                SELECT c
                                FROM CompanyTruck c
                                WHERE (:startDate IS NULL OR c.date >= :startDate)
                                AND (:endDate IS NULL OR c.date <= :endDate)
                                AND (
                                        :query IS NULL
                                        OR LOWER(c.truck.licensePlate) LIKE LOWER(CONCAT('%', :query, '%'))
                                        OR LOWER(c.totalDestination) LIKE LOWER(CONCAT('%', :query, '%'))
                                )
                        """)
        List<CompanyTruck> findByFilterQueriesListAndSort(
                        @Param("startDate") LocalDate startDate,
                        @Param("endDate") LocalDate endDate,
                        @Param("query") String query,
                        Sort sort);

        String ENTRY_DATE_QUERY = """
                                SELECT c
                                FROM CompanyTruck c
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
        Page<CompanyTruck> findPageByEntryDateAndStatus(
                        @Param("startDate") LocalDate startDate,
                        @Param("endDate") LocalDate endDate,
                        @Param("query") String query,
                        Pageable pageable,
                        @Param("status") Status status);

        @Query(ENTRY_DATE_QUERY)
        List<CompanyTruck> findByFilterQueriesListAndSortAndStatus(
                        @Param("startDate") LocalDate startDate,
                        @Param("endDate") LocalDate endDate,
                        @Param("query") String query,
                        Sort sort,
                        @Param("status") Status status);

}
