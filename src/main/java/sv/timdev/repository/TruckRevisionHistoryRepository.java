package sv.timdev.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import sv.timdev.entity.TruckRevisionHistory;

public interface TruckRevisionHistoryRepository extends JpaRepository<TruckRevisionHistory, Long> {
    List<TruckRevisionHistory> findByTruckTypeAndRecordIdOrderByRevisedAtDescIdDesc(String truckType, Long recordId);
}
