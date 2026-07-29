package sv.timdev.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import sv.timdev.entity.Permission;

public interface PermissionRepository extends JpaRepository<Permission, Long> {

    
}
