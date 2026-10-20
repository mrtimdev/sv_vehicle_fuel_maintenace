package sv.timdev.util;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import sv.timdev.entity.User;
import sv.timdev.enums.RoleType;
import sv.timdev.repository.UserRepository;
class JwtPermissionRevocationTest {
    @Test void tokenRequiresCurrentPermissionRevisionAndNewLoginGetsFreshToken() {
        var users=mock(UserRepository.class);var jwt=new JwtUtil();
        ReflectionTestUtils.setField(jwt,"users",users);ReflectionTestUtils.setField(jwt,"secret","a-test-secret-that-is-at-least-thirty-two-characters");ReflectionTestUtils.setField(jwt,"expiration",60000L);jwt.init();
        var user=new User();user.setId(7L);user.setUsername("target");user.setRole(RoleType.USER);
        when(users.findPermissionVersionById(7L)).thenReturn(Optional.of(0L));String old=jwt.generateToken(user);assertTrue(jwt.validateToken(old));
        when(users.findPermissionVersionById(7L)).thenReturn(Optional.of(1L));assertFalse(jwt.validateToken(old));
        user.setPermissionVersion(1);assertTrue(jwt.validateToken(jwt.generateToken(user)));
    }
}
