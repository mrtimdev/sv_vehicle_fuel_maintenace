package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.*;
import org.springframework.transaction.annotation.*;
import org.springframework.transaction.support.TransactionTemplate;
import sv.timdev.entity.*;
import sv.timdev.repository.*;

class PermissionRevocationTransactionTest {
    @Configuration @EnableTransactionManagement @Import({UserAdministrationService.class,PermissionSessionRevocation.class})
    static class Config {
        @Bean UserRepository users() { return mock(UserRepository.class); }
        @Bean PermissionRepository permissions() { return mock(PermissionRepository.class); }
        @Bean PlatformTransactionManager transactionManager() { return new DataSourceTransactionManager(new DriverManagerDataSource("jdbc:h2:mem:permission-events;DB_CLOSE_DELAY=-1","sa","")); }
    }
    AnnotationConfigApplicationContext context;
    User user; Permission permission; UserAdministrationService service; SessionTerminationService sessions;
    @BeforeEach void setup() {
        context = new AnnotationConfigApplicationContext();
        context.getBeanFactory().registerSingleton("sessions",mock(SessionTerminationService.class));
        context.register(Config.class); context.refresh();
        user = new User(); user.setId(7L); user.setUsername("target"); permission = new Permission(); permission.setId(1L);
        when(context.getBean(UserRepository.class).findPermissionsByUserId(7L)).thenAnswer(i -> new ArrayList<>(user.getPermissions()));
        when(context.getBean(UserRepository.class).lockForPermissionUpdate(7L)).thenReturn(Optional.of(user));
        when(context.getBean(PermissionRepository.class).findAllById(Set.of(1L))).thenReturn(List.of(permission));
        service = context.getBean(UserAdministrationService.class); sessions = context.getBean(SessionTerminationService.class);
    }
    @AfterEach void close() { context.close(); }
    @Test void changedPermissionsRevokeOnlyAfterCommit() {
        new TransactionTemplate(context.getBean(PlatformTransactionManager.class)).executeWithoutResult(status -> {
            service.updatePermissions(7L,new UserAdministrationService.PermissionChange(List.of(1L),List.of()));
            assertEquals(1,user.getPermissionVersion()); verifyNoInteractions(sessions);
        });
        verify(sessions).terminateAllUserSessions(7L);
    }
    @Test void rollbackAndUnchangedSelectionDoNotEndSessions() {
        new TransactionTemplate(context.getBean(PlatformTransactionManager.class)).executeWithoutResult(status -> {
            service.updatePermissions(7L,new UserAdministrationService.PermissionChange(List.of(1L),List.of())); status.setRollbackOnly();
        });
        verifyNoInteractions(sessions);
        new TransactionTemplate(context.getBean(PlatformTransactionManager.class)).executeWithoutResult(status -> service.updatePermissions(7L,new UserAdministrationService.PermissionChange(List.of(1L),List.of(1L))));
        verifyNoInteractions(sessions); assertEquals(1,user.getPermissionVersion());
    }
}
