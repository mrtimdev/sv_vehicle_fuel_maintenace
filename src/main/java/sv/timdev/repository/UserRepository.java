package sv.timdev.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import sv.timdev.entity.User;
import sv.timdev.enums.RoleType;
import sv.timdev.enums.UserType;

public interface UserRepository extends JpaRepository<User, Long> {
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