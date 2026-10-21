package sv.timdev.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import sv.timdev.repository.PermissionRepository;

@Service
@RequiredArgsConstructor
public class PermissionDeletionService {
    private final PermissionRepository permissions;
    @Transactional
    public void deleteUnassigned(Long id) {
        var permission=permissions.lockById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"Permission no longer exists."));
        if(permissions.countAssignedUsers(id)>0) throw new ResponseStatusException(HttpStatus.CONFLICT,"This permission is assigned to users and cannot be deleted.");
        permissions.delete(permission);
        permissions.flush();
    }
}
