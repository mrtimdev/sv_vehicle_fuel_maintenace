package sv.timdev.repository;
import java.util.*;
import org.springframework.data.jpa.repository.*;
import sv.timdev.entity.FuelShiftMeter;
import sv.timdev.enums.FuelShiftStatus;
public interface FuelShiftMeterRepository extends JpaRepository<FuelShiftMeter,Long> {
    @EntityGraph(attributePaths="shift")
    Optional<FuelShiftMeter> findFirstByCabinetNoAndMeterNoAndShift_StatusInOrderByShift_ClosedAtDescIdDesc(
        int cabinetNo,int meterNo,Collection<FuelShiftStatus> statuses);
}
