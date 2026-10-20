package sv.timdev.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import sv.timdev.entity.User;
import sv.timdev.enums.RoleType;
import sv.timdev.enums.UserType;

public interface UserRepository extends JpaRepository<User, Long> {
    @org.springframework.data.jpa.repository.Query("""
        select u from User u where (:role is null or u.role = :role)
        and (:active is null or u.active = :active)
        and (lower(coalesce(u.username,'')) like :pattern escape '!'
          or lower(coalesce(u.firstName,'')) like :pattern escape '!'
          or lower(coalesce(u.lastName,'')) like :pattern escape '!'
          or lower(concat(concat(coalesce(u.firstName,''), ' '), coalesce(u.lastName,''))) like :pattern escape '!'
          or lower(coalesce(u.email,'')) like :pattern escape '!'
          or lower(coalesce(u.phoneNumber,'')) like :pattern escape '!')
        """)
    org.springframework.data.domain.Page<User> searchAdministration(
        @org.springframework.data.repository.query.Param("pattern") String pattern,
        @org.springframework.data.repository.query.Param("role") RoleType role,
        @org.springframework.data.repository.query.Param("active") Boolean active,
        org.springframework.data.domain.Pageable pageable);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select u from User u where u.id = :id")
    Optional<User> lockForPermissionUpdate(@org.springframework.data.repository.query.Param("id") Long id);

    @org.springframework.data.jpa.repository.Query("select p from User u join u.permissions p where u.id = :id")
    List<sv.timdev.entity.Permission> findPermissionsByUserId(@org.springframework.data.repository.query.Param("id") Long id);

    @org.springframework.data.jpa.repository.Query("select coalesce(u.permissionVersion, 0) from User u where u.id = :id")
    Optional<Long> findPermissionVersionById(@org.springframework.data.repository.query.Param("id") Long id);

    @org.springframework.data.jpa.repository.Query("select coalesce(u.permissionVersion, 0) from User u where u.username = :username")
    Optional<Long> findPermissionVersionByUsername(@org.springframework.data.repository.query.Param("username") String username);

    Optional<User> findByUsername(String username);
    Optional<User> findByEmail(String email);
    
    @SuppressWarnings("null")
    @Override
    Optional<User> findById(Long id);

    Optional<User> findByUsernameOrEmail(String username, String email);

    List<User> findByRole(RoleType role);
    List<User> findByUserType(UserType userType);

    List<User> findByRoleNotIn(List<RoleType> roles);


    boolean existsByUsername(String username);
    boolean existsByEmail(String email);

}