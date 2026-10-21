package sv.timdev.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import sv.timdev.entity.Permission;
import java.util.Optional;

public interface PermissionRepository extends JpaRepository<Permission, Long> {

    org.springframework.data.domain.Page<Permission> findByNameContainingIgnoreCaseOrDisplayNameContainingIgnoreCase(
            String name, String displayName, org.springframework.data.domain.Pageable pageable);

    @org.springframework.data.jpa.repository.Query("select distinct p.id from User u join u.permissions p where p.id in :ids")
    java.util.Set<Long> findAssignedIds(@org.springframework.data.repository.query.Param("ids") java.util.Collection<Long> ids);

    @org.springframework.data.jpa.repository.Query("select count(u) from User u join u.permissions p where p.id = :id")
    long countAssignedUsers(@org.springframework.data.repository.query.Param("id") Long id);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select p from Permission p where p.id = :id")
    Optional<Permission> lockById(@org.springframework.data.repository.query.Param("id") Long id);

    Optional<Permission> findFirstByName(String name);
}
