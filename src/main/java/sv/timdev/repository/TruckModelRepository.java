package sv.timdev.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import sv.timdev.entity.TruckModel;

public interface TruckModelRepository extends JpaRepository<TruckModel,Long> {
    Optional<TruckModel> findFirstByNameIgnoreCase(String name);
}
