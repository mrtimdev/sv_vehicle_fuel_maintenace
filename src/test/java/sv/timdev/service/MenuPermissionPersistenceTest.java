package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Profile;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import sv.timdev.config.MenuPermissionInitializer;
import sv.timdev.dto.CustomUserDetails;
import sv.timdev.entity.Permission;
import sv.timdev.entity.User;
import sv.timdev.enums.MenuPermission;
import sv.timdev.enums.RoleType;
import sv.timdev.repository.PermissionRepository;
import sv.timdev.repository.UserRepository;

@DataJpaTest(showSql = false, properties = {
    "spring.datasource.url=jdbc:h2:mem:menu-permissions;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE",
    "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=",
    "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
    "spring.jpa.hibernate.ddl-auto=create-drop", "spring.docker.compose.enabled=false",
    "logging.level.root=WARN", "debug=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes = MenuPermissionPersistenceTest.Config.class)
@ActiveProfiles("menu-permission-test")
class MenuPermissionPersistenceTest {
    @Configuration @Profile("menu-permission-test")
    @EntityScan(basePackageClasses = Permission.class)
    @EnableJpaRepositories(basePackageClasses = PermissionRepository.class)
    @Import({PermissionService.class, MenuPermissionInitializer.class})
    static class Config {}

    @Autowired PermissionRepository permissions;
    @Autowired UserRepository users;
    @Autowired PermissionService service;
    @Autowired MenuPermissionInitializer initializer;
    @Autowired jakarta.persistence.EntityManager entityManager;

    @Test
    void startupAddsMissingPermissionsIdempotentlyWithoutGrantingAccess() {
        initializer.run(null);
        var revision = permissions.findFirstByName(MenuPermission.TRUCK_REVISION_ACCESS.name()).orElseThrow();
        Long originalId = revision.getId();
        revision.setDisplayName("Custom revision label"); permissions.saveAndFlush(revision);
        var user = new User(); user.setUsername("permission-test"); user.setRole(RoleType.USER); users.saveAndFlush(user);
        initializer.run(null); initializer.run(null);
        entityManager.flush(); entityManager.clear();
        assertEquals(MenuPermission.values().length, permissions.count());
        var saved = permissions.findFirstByName(MenuPermission.TRUCK_REVISION_ACCESS.name()).orElseThrow();
        assertEquals(originalId, saved.getId()); assertEquals("Custom revision label", saved.getDisplayName());
        assertTrue(users.findById(user.getId()).orElseThrow().getPermissions().isEmpty());
        for (var menu : MenuPermission.values()) assertTrue(permissions.findFirstByName(menu.name()).isPresent());
    }

    @Test
    void assignedPermissionsBecomeAuthoritiesAndCanBeRemoved() {
        initializer.run(null);
        var permission = permissions.findFirstByName(MenuPermission.TEMPORARY_COMPANY_TRUCK_ACCESS.name()).orElseThrow();
        var user = new User(); user.setUsername("assigned-test"); user.setRole(RoleType.USER);
        user.setPermissions(service.findByIds(java.util.List.of(permission.getId()))); users.saveAndFlush(user);
        entityManager.clear(); user = users.findById(user.getId()).orElseThrow();
        assertTrue(new CustomUserDetails(user).getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals(MenuPermission.TEMPORARY_COMPANY_TRUCK_ACCESS.name())));
        user.setPermissions(service.findByIds(null)); users.saveAndFlush(user); entityManager.clear();
        assertEquals(Set.of(), users.findById(user.getId()).orElseThrow().getPermissions());
        assertEquals(MenuPermission.values().length, permissions.count());
    }
}
