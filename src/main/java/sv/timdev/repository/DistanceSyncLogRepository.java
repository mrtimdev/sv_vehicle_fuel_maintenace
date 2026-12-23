package sv.timdev.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import sv.timdev.entity.DistanceSyncLog;

public interface DistanceSyncLogRepository extends JpaRepository<DistanceSyncLog, Long> {}
