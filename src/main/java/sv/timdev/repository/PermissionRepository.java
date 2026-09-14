package sv.timdev.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import sv.timdev.entity.Permission;
import java.util.Optional;

public interface PermissionRepository extends JpaRepository<Permission, Long> {

    Optional<Permission> findFirstByName(String name);
}
