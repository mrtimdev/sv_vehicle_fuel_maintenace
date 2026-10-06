package sv.timdev.repository;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import sv.timdev.entity.FuelShiftStation;
public interface FuelShiftStationRepository extends JpaRepository<FuelShiftStation,Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select s from FuelShiftStation s where s.id=1")
    Optional<FuelShiftStation> lockStation();
}
