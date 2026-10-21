package sv.timdev.repository;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.repository.query.Param;
import sv.timdev.entity.SmallTruckFuelLoanUsage;
import sv.timdev.dto.Status;
import sv.timdev.enums.FuelLoanStatus;

public interface SmallTruckFuelLoanUsageRepository extends JpaRepository<SmallTruckFuelLoanUsage, Long> {
    List<SmallTruckFuelLoanUsage> findByFuelLoan_Id(Long loanId);
    boolean existsByCompanySmallTruck_Id(Long companySmallTruckId);

    @EntityGraph(attributePaths = {"fuelLoan", "fuelLoan.truck"})
    List<SmallTruckFuelLoanUsage> findByCompanySmallTruck_IdOrderByFuelLoan_IdAsc(Long companySmallTruckId);

    @EntityGraph(attributePaths = {"companySmallTruck", "companySmallTruck.truck"})
    List<SmallTruckFuelLoanUsage> findByFuelLoan_IdOrderByCompanySmallTruck_IdAscIdAsc(Long loanId);

    @Query("""
            SELECT DISTINCT u.fuelLoan.id FROM SmallTruckFuelLoanUsage u
            WHERE u.fuelLoan.id IN :loanIds AND u.companySmallTruck.status = :status
            """)
    List<Long> findLoanIdsByCompanySmallTruckStatus(@Param("loanIds") List<Long> loanIds, @Param("status") Status status);

    @Query("""
            SELECT DISTINCT u.companySmallTruck.id FROM SmallTruckFuelLoanUsage u
            WHERE u.companySmallTruck.id IN :recordIds AND u.fuelLoan.status = :status
            """)
    List<Long> findCompanySmallTruckIdsByLoanStatus(@Param("recordIds") List<Long> recordIds,
            @Param("status") FuelLoanStatus status);

    @Query("""
            SELECT u.companySmallTruck.id AS companySmallTruckId, SUM(u.quantity) AS quantity
            FROM SmallTruckFuelLoanUsage u WHERE u.companySmallTruck.id IN :recordIds
            GROUP BY u.companySmallTruck.id
            """)
    List<UsedQuantity> sumByCompanySmallTruckIds(@Param("recordIds") List<Long> recordIds);

    @EntityGraph(attributePaths = {"fuelLoan", "fuelLoan.truck", "companySmallTruck"})
    @Query("SELECT u FROM SmallTruckFuelLoanUsage u WHERE u.companySmallTruck.truck.id = :truckId AND u.companySmallTruck.clearStatus = sv.timdev.enums.ClearStatus.CLEARED")
    List<SmallTruckFuelLoanUsage> findClearedUsageByTruckId(@Param("truckId") Long truckId);

    @Query("SELECT DISTINCT u.companySmallTruck.truck.id FROM SmallTruckFuelLoanUsage u WHERE u.companySmallTruck.clearStatus = sv.timdev.enums.ClearStatus.CLEARED")
    List<Long> findTruckIdsWithClearedUsage();

    interface UsedQuantity {
        Long getCompanySmallTruckId();
        BigDecimal getQuantity();
    }
}
