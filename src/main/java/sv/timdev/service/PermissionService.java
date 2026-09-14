package sv.timdev.service;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import sv.timdev.entity.Permission;
import sv.timdev.enums.MenuPermission;
import sv.timdev.repository.PermissionRepository;

@Service
@RequiredArgsConstructor
public class PermissionService {

    private final PermissionRepository permissionRepository;

    @Transactional
    public void ensureMenuPermissions() {
        for (MenuPermission menu : MenuPermission.values()) {
            if (permissionRepository.findFirstByName(menu.name()).isEmpty()) {
                var permission = new Permission();
                permission.setName(menu.name());
                permission.setDisplayName(menu.getDisplayName());
                permissionRepository.save(permission);
            }
        }
    }
  
    public List<Permission> findAll() {
        return permissionRepository.findAll();
    }

    public Set<Permission> findByIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) return new HashSet<>();
        return new HashSet<>(permissionRepository.findAllById(ids));
    }
}
