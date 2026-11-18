package sv.timdev.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import sv.timdev.entity.DriverAppStatusHistory;

public interface DriverAppStatusHistoryRepository extends JpaRepository<DriverAppStatusHistory, Long> {
    void deleteByBlockingId(Long id);

    Page<DriverAppStatusHistory> findByBlockingIdOrderByIdDesc(Long id, Pageable pageable);
}
