package sv.timdev.repository;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.repository.query.Param;
import sv.timdev.entity.FuelLoanUsage;
import sv.timdev.dto.Status;
import sv.timdev.enums.FuelLoanStatus;

public interface FuelLoanUsageRepository extends JpaRepository<FuelLoanUsage, Long> {
    List<FuelLoanUsage> findByFuelLoan_Id(Long loanId);
    boolean existsByCompanyTruck_Id(Long companyTruckId);

    @EntityGraph(attributePaths = {"fuelLoan", "fuelLoan.truck"})
    List<FuelLoanUsage> findByCompanyTruck_IdOrderByFuelLoan_IdAsc(Long companyTruckId);

    @EntityGraph(attributePaths = {"companyTruck", "companyTruck.truck"})
    List<FuelLoanUsage> findByFuelLoan_IdOrderByCompanyTruck_IdAscIdAsc(Long loanId);

    @Query("""
            SELECT DISTINCT u.fuelLoan.id FROM FuelLoanUsage u
            WHERE u.fuelLoan.id IN :loanIds AND u.companyTruck.status = :status
            """)
    List<Long> findLoanIdsByCompanyTruckStatus(@Param("loanIds") List<Long> loanIds, @Param("status") Status status);

    @Query("""
            SELECT DISTINCT u.companyTruck.id FROM FuelLoanUsage u
            WHERE u.companyTruck.id IN :recordIds AND u.fuelLoan.status = :status
            """)
    List<Long> findCompanyTruckIdsByLoanStatus(@Param("recordIds") List<Long> recordIds,
            @Param("status") FuelLoanStatus status);

    @Query("""
            SELECT u.companyTruck.id AS companyTruckId, SUM(u.quantity) AS quantity
            FROM FuelLoanUsage u WHERE u.companyTruck.id IN :recordIds
            GROUP BY u.companyTruck.id
            """)
    List<UsedQuantity> sumByCompanyTruckIds(@Param("recordIds") List<Long> recordIds);

    @EntityGraph(attributePaths = {"fuelLoan", "fuelLoan.truck", "companyTruck"})
    @Query("SELECT u FROM FuelLoanUsage u WHERE u.companyTruck.truck.id = :truckId AND u.companyTruck.clearStatus = sv.timdev.enums.ClearStatus.CLEARED")
    List<FuelLoanUsage> findClearedUsageByTruckId(@Param("truckId") Long truckId);

    @Query("SELECT DISTINCT u.companyTruck.truck.id FROM FuelLoanUsage u WHERE u.companyTruck.clearStatus = sv.timdev.enums.ClearStatus.CLEARED")
    List<Long> findTruckIdsWithClearedUsage();

    interface UsedQuantity {
        Long getCompanyTruckId();
        BigDecimal getQuantity();
    }
}
