package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.*;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.ContextConfiguration;
import sv.timdev.entity.*;
import sv.timdev.enums.RoleType;
import sv.timdev.repository.*;

@DataJpaTest(showSql=false, properties={
    "spring.datasource.url=jdbc:h2:mem:user-admin;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE",
    "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=",
    "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect", "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.docker.compose.enabled=false", "logging.level.root=WARN", "debug=false"})
@AutoConfigureTestDatabase(replace=AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes=UserAdministrationPersistenceTest.Config.class)
class UserAdministrationPersistenceTest {
    @Configuration @EntityScan(basePackageClasses=User.class)
    @EnableJpaRepositories(basePackageClasses=UserRepository.class)
    @Import({UserAdministrationService.class,PermissionDeletionService.class,AccountProfileService.class}) static class Config {
        @Bean org.springframework.security.crypto.password.PasswordEncoder encoder(){return new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder();}
    }
    @Autowired UserAdministrationService service;
    @Autowired PermissionDeletionService deletion;
    @Autowired AccountProfileService profiles;
    @Autowired org.springframework.security.crypto.password.PasswordEncoder encoder;
    @Autowired UserRepository users;
    @Autowired PermissionRepository permissions;
    @Autowired jakarta.persistence.EntityManager em;
    private User user(String name, RoleType role, boolean active) {
        var user = new User(); user.setUsername(name); user.setEmail(name + "@example.com"); user.setRole(role); user.setActive(active);
        user.setFirstName("Sok"); user.setLastName("Chan"); user.setPhoneNumber("0123456"); return users.saveAndFlush(user);
    }
    private Permission permission(String name) { var p = new Permission(); p.setName(name); p.setDisplayName(name); return permissions.saveAndFlush(p); }
    @Test void ownCredentialUpdatePersistsHashAndVersionWithoutChangingPrivileges() {
        var account=user("profile-owner",RoleType.USER,true);account.setPassword(encoder.encode("old-password"));var access=permission("COMPANY_TRUCK_VIEW");account.setPermissions(new HashSet<>(Set.of(access)));users.saveAndFlush(account);
        var oldPrincipal=new sv.timdev.dto.CustomUserDetails(account);
        var form=profiles.form(account.getId());form.setUsername("updated-owner");form.setCurrentPassword("old-password");form.setNewPassword("new-password");form.setConfirmPassword("new-password");
        var errors=new org.springframework.validation.BeanPropertyBindingResult(form,"profile");assertTrue(profiles.update(account.getId(),form,errors));assertFalse(errors.hasErrors());em.flush();em.clear();
        var saved=users.findById(account.getId()).orElseThrow();assertEquals("updated-owner",saved.getUsername());assertTrue(encoder.matches("new-password",saved.getPassword()));assertFalse(encoder.matches("old-password",saved.getPassword()));
        assertEquals(0,oldPrincipal.getPermissionVersion());assertEquals(1,saved.getPermissionVersion());assertEquals(RoleType.USER,saved.getRole());assertTrue(saved.isActive());assertEquals(Set.of(access.getId()),saved.getPermissions().stream().map(sv.timdev.entity.Permission::getId).collect(java.util.stream.Collectors.toSet()));
    }
    @Test void deleteChecksActualUserAssignmentsAndAllowsUnassignedPermissions() {
        var assigned=permission("ASSIGNED");var free=permission("FREE");var account=user("permission-holder",RoleType.USER,false);
        account.setPermissions(new HashSet<>(Set.of(assigned)));users.saveAndFlush(account);
        assertEquals(Set.of(assigned.getId()),permissions.findAssignedIds(List.of(assigned.getId(),free.getId())));
        assertEquals(1L,permissions.countAssignedUsers(assigned.getId()));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->deletion.deleteUnassigned(assigned.getId()));
        assertTrue(permissions.existsById(assigned.getId()));
    }
    @Test void deleteUnassignedPersistsRemoval() {
        var free=permission("FREE");var id=free.getId();deletion.deleteUnassigned(id);em.clear();assertFalse(permissions.existsById(id));
    }
    @Test void permissionSourcesArePagedAndSnapshotContainsOnlyExplicitPermissionsWithoutSaving() {
        for (int index=0;index<23;index++) user("template-"+index,RoleType.USER,true);
        var admin=user("template-admin",RoleType.ADMIN,true); var p=permission("Read");
        admin.setPermissions(new HashSet<>(Set.of(p))); users.saveAndFlush(admin);
        var first=service.permissionSources("template",0); var second=service.permissionSources("template",1);
        assertEquals(20,first.results().size()); assertTrue(first.more()); assertEquals(4,second.results().size()); assertFalse(second.more());
        assertEquals(admin.getId(),first.results().get(0).id());
        var snapshot=service.permissionSelection(admin.getId()); assertEquals(Set.of(p.getId()),snapshot.permissionIds());
        assertEquals(24,users.count()); assertEquals(RoleType.ADMIN,admin.getRole());
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->service.permissionSelection(999999L));
    }

    @Test void filtersCombineAndPaginationDoesNotDropOrRepeatAccounts() {
        for (int index=0; index<13; index++) user("operator-"+index,RoleType.USER,true);
        user("manager",RoleType.MANAGER,false); user("admin",RoleType.ADMIN,true);
        var first = service.search("operator",RoleType.USER,"ACTIVE",0,10);
        var second = service.search("operator",RoleType.USER,"ACTIVE",1,10);
        assertEquals(13,first.getTotalElements()); assertEquals(10,first.getNumberOfElements()); assertEquals(3,second.getNumberOfElements());
        assertTrue(Collections.disjoint(first.getContent().stream().map(UserAdministrationService.UserRow::id).toList(),second.getContent().stream().map(UserAdministrationService.UserRow::id).toList()));
        assertEquals(1,service.search("",RoleType.MANAGER,"INACTIVE",0,20).getTotalElements());
        assertEquals(15,service.search("sok chan",null,"ALL",0,20).getTotalElements());
        assertEquals(15,service.search("0123456",null,"ALL",0,20).getTotalElements());
        assertEquals(0,service.search("%",null,"ALL",0,20).getTotalElements());
        assertEquals(0,service.search("manager",RoleType.USER,"ALL",0,20).getTotalElements());
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->service.search("",null,"invalid",0,20));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->service.search("",null,"ALL",0,1000));
    }
    @Test void permissionOnlySavePreservesAllOtherAccountFieldsAndSupportsClearAll() {
        var user = user("operator",RoleType.USER,true); user.setPassword("password-hash");
        user.setFuelCabinetNos(Set.of(2,3)); user.setFuelShiftPhotosAllowed(true); user.setFuelShiftSetupConfirmed(true);
        var p1=permission("First"); var p2=permission("Second"); user.setPermissions(new HashSet<>(Set.of(p1))); users.saveAndFlush(user);
        var editor=service.editor(user.getId()); assertEquals(Set.of(p1.getId()),editor.selectedIds());
        assertEquals(2,editor.options().size());
        var result=service.updatePermissions(user.getId(),new UserAdministrationService.PermissionChange(List.of(p2.getId()),List.of(p1.getId())));
        assertEquals(1L,users.findPermissionVersionById(user.getId()).orElseThrow());
        assertEquals(1,result.permissionCount()); em.flush(); em.clear();
        var saved=users.findById(user.getId()).orElseThrow(); assertEquals(Set.of(p2.getId()),saved.getPermissions().stream().map(Permission::getId).collect(java.util.stream.Collectors.toSet()));
        assertEquals("password-hash",saved.getPassword()); assertEquals(RoleType.USER,saved.getRole()); assertTrue(saved.isActive());
        assertEquals("operator@example.com",saved.getEmail()); assertEquals(Set.of(2,3),saved.getFuelCabinetNos());
        assertTrue(saved.isFuelShiftPhotosAllowed()); assertTrue(saved.isFuelShiftSetupConfirmed());
        service.updatePermissions(saved.getId(),new UserAdministrationService.PermissionChange(List.of(),List.of(p2.getId()))); em.flush(); em.clear();
        assertEquals(2L,users.findPermissionVersionById(saved.getId()).orElseThrow());
        assertTrue(users.findById(user.getId()).orElseThrow().getPermissions().isEmpty());
    }
    @Test void staleUnknownAndMissingPermissionUpdatesAreRejectedWithoutChangingTheAccount() {
        var user=user("operator",RoleType.USER,true); var p=permission("Read"); user.setPermissions(new HashSet<>(Set.of(p))); users.saveAndFlush(user);
        var stale=assertThrows(org.springframework.web.server.ResponseStatusException.class,()->service.updatePermissions(user.getId(),new UserAdministrationService.PermissionChange(List.of(),List.of())));
        assertEquals(409,stale.getStatusCode().value());
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->service.updatePermissions(user.getId(),new UserAdministrationService.PermissionChange(List.of(999999L),List.of(p.getId()))));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->service.updatePermissions(user.getId(),new UserAdministrationService.PermissionChange(null,List.of())));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->service.editor(99999L));
        assertEquals(Set.of(p),user.getPermissions());
    }
}
