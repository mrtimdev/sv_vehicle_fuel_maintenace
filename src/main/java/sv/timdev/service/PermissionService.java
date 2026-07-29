package sv.timdev.service;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import lombok.RequiredArgsConstructor;
import sv.timdev.entity.Permission;
import sv.timdev.repository.PermissionRepository;

@Service
@RequiredArgsConstructor
public class PermissionService {

    private final PermissionRepository permissionRepository;

  
    public List<Permission> findAll() {
        return permissionRepository.findAll();
    }

    public Set<Permission> findByIds(List<Long> ids) {
        return new HashSet<>(permissionRepository.findAllById(ids));
    }
}
