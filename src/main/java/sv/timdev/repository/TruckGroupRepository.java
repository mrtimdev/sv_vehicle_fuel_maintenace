package sv.timdev.repository;


import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import sv.timdev.entity.TruckGroup;

@Repository
public interface TruckGroupRepository extends JpaRepository<TruckGroup, Long> {
    boolean existsByName(String name);
}