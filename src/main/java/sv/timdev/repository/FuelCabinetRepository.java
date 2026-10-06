package sv.timdev.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import sv.timdev.entity.FuelCabinet;

public interface FuelCabinetRepository extends JpaRepository<FuelCabinet,Integer> {
    List<FuelCabinet> findAllByOrderByIdAsc();
    Optional<FuelCabinet> findFirstByOrderByIdDesc();
    boolean existsByNameIgnoreCaseAndIdNot(String name,Integer id);
}
