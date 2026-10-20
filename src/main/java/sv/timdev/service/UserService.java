package sv.timdev.service;

import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import sv.timdev.entity.User;
import sv.timdev.enums.ApprovalLevel;
import sv.timdev.enums.RoleType;
import sv.timdev.enums.UserType;
import sv.timdev.repository.UserRepository;

@Service
public class UserService {


    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private org.springframework.context.ApplicationEventPublisher events;


    public void assignApprovalLevel(User user, ApprovalLevel approvalLevel) {
        // This would typically update a field in the User entity
        // For demonstration, we'll assume there's an approvalLevel field
        user.setApprovalLevel(approvalLevel);
        userRepository.save(user);
    }


  
    public User saveUser(User user) {
        user.setPassword(passwordEncoder.encode(user.getPassword()));
        return userRepository.save(user);
    }

    public Optional<User> findByUsername(String username) {
        return userRepository.findByUsername(username);
    }


    public Optional<User> findByEmail(String email) {
        return userRepository.findByEmail(email);
    }

    public Optional<User> findById(Long id) {
        return userRepository.findById(id);
    }


    public List<User> findAllUsers() {
        return userRepository.findAll();
    }

  
    public List<User> findByUserType(UserType userType) {
        return userRepository.findByUserType(userType);
    }

    public List<User> findByRole(RoleType role) {
        return userRepository.findByRole(role);
    }

    public List<User> getUsersNotInRoles(List<RoleType> excludedRoles) {
        return userRepository.findByRoleNotIn(excludedRoles);
    }

    @org.springframework.transaction.annotation.Transactional
    public User updateUser(User user) {
        User saved = userRepository.lockForPermissionUpdate(user.getId()).orElseThrow();
        user.setPermissionVersion(userRepository.findPermissionVersionById(user.getId()).orElse(saved.getPermissionVersion()));
        user.setPermissions(new java.util.HashSet<>(userRepository.findPermissionsByUserId(user.getId())));
        user.setFuelCabinetNos(saved.getFuelCabinetNos());
        user.setFuelShiftPhotosAllowed(saved.isFuelShiftPhotosAllowed());
        user.setFuelShiftSetupConfirmed(saved.isFuelShiftSetupConfirmed());
        return userRepository.save(user);
    }


    @org.springframework.transaction.annotation.Transactional
    public User updateUserWithPermissions(User user, java.util.Set<sv.timdev.entity.Permission> requestedPermissions) {
        User saved = userRepository.lockForPermissionUpdate(user.getId()).orElseThrow();
        var previous = userRepository.findPermissionsByUserId(user.getId()).stream().map(sv.timdev.entity.Permission::getId).collect(java.util.stream.Collectors.toSet());
        var requested = requestedPermissions.stream().map(sv.timdev.entity.Permission::getId).collect(java.util.stream.Collectors.toSet());
        boolean changed = !previous.equals(requested);
        long version = userRepository.findPermissionVersionById(user.getId()).orElse(saved.getPermissionVersion());
        user.setPermissionVersion(changed ? Math.incrementExact(version) : version);
        user.setPermissions(new java.util.HashSet<>(requestedPermissions));
        user.setFuelCabinetNos(saved.getFuelCabinetNos());
        user.setFuelShiftPhotosAllowed(saved.isFuelShiftPhotosAllowed());
        user.setFuelShiftSetupConfirmed(saved.isFuelShiftSetupConfirmed());
        User result = userRepository.save(user);
        if (changed) events.publishEvent(new UserPermissionsChanged(user.getId()));
        return result;
    }

    public void deleteUser(Long id) {
        userRepository.deleteById(id);
    }


    public boolean existsByUsername(String username) {
        return userRepository.existsByUsername(username);
    }


    public boolean existsByEmail(String email) {
        return userRepository.existsByEmail(email);
    }


    public User getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null || !authentication.isAuthenticated()) {
            throw new RuntimeException("No authenticated user found");
        }

        String username = authentication.getName();
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new RuntimeException("User not found: " + username));
    }
}
