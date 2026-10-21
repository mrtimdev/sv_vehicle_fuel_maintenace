package sv.timdev.service;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import sv.timdev.entity.Permission;
import sv.timdev.repository.PermissionRepository;
class PermissionDeletionServiceTest {
    private final PermissionRepository repository=mock(PermissionRepository.class);
    private final PermissionDeletionService service=new PermissionDeletionService(repository);
    @Test void assignedPermissionCannotBeDeleted() {
        var p=new Permission();when(repository.lockById(1L)).thenReturn(Optional.of(p));when(repository.countAssignedUsers(1L)).thenReturn(1L);
        var error=assertThrows(ResponseStatusException.class,()->service.deleteUnassigned(1L));assertEquals(409,error.getStatusCode().value());verify(repository,never()).delete(any());
    }
    @Test void unassignedPermissionIsDeletedAndFlushed() {
        var p=new Permission();when(repository.lockById(1L)).thenReturn(Optional.of(p));service.deleteUnassigned(1L);verify(repository).delete(p);verify(repository).flush();
    }
    @Test void missingPermissionReturnsNotFound() {
        when(repository.lockById(1L)).thenReturn(Optional.empty());assertEquals(404,assertThrows(ResponseStatusException.class,()->service.deleteUnassigned(1L)).getStatusCode().value());verify(repository,never()).delete(any());
    }
}
