package sv.timdev.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import sv.timdev.entity.FuelLoan;
import sv.timdev.enums.FuelLoanStatus;
import java.util.List;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;

public interface FuelLoanRepository extends JpaRepository<FuelLoan, Long> {
    @EntityGraph(attributePaths = "truck")
    Page<FuelLoan> findByTruck_LicensePlateContainingIgnoreCase(String licensePlate, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<FuelLoan> findByTruck_IdAndStatusNotOrderByIdAsc(Long truckId, FuelLoanStatus status);
}
