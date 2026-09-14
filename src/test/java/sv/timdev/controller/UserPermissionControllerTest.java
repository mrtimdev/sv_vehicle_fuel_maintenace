package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BeanPropertyBindingResult;
import sv.timdev.dto.CustomUserDetails;
import sv.timdev.entity.Permission;
import sv.timdev.entity.User;
import sv.timdev.enums.MenuPermission;
import sv.timdev.enums.RoleType;
import sv.timdev.service.PermissionService;
import sv.timdev.service.UserService;

class UserPermissionControllerTest {
    @Configuration @EnableMethodSecurity
    static class Config {
        @Bean UserController controller() { return new UserController(); }
        @Bean UserService users() { return mock(UserService.class); }
        @Bean sv.timdev.repository.UserRepository userRepository() { return mock(sv.timdev.repository.UserRepository.class); }
        @Bean PermissionService permissions() { return mock(PermissionService.class); }
        @Bean PasswordEncoder encoder() { return mock(PasswordEncoder.class); }
    }
    private AnnotationConfigApplicationContext context;
    private MockMvc mvc;
    private UserService users;
    private PermissionService permissionService;
    private List<Permission> permissions;
    private User existing;

    @BeforeEach void setup() {
        context = new AnnotationConfigApplicationContext(Config.class);
        users = context.getBean(UserService.class); permissionService = context.getBean(PermissionService.class);
        permissions = new ArrayList<>();
        for (var menu : MenuPermission.values()) {
            var permission = new Permission(); permission.setId((long) permissions.size() + 1);
            permission.setName(menu.name()); permission.setDisplayName(menu.getDisplayName()); permissions.add(permission);
        }
        when(permissionService.findAll()).thenReturn(permissions);
        when(permissionService.findByIds(any())).thenAnswer(invocation -> {
            List<Long> ids = invocation.getArgument(0);
            return new HashSet<>(permissions.stream().filter(p -> ids != null && ids.contains(p.getId())).toList());
        });
        existing = new User(); existing.setId(7L); existing.setUsername("existing"); existing.setEmail("existing@example.com");
        existing.setRole(RoleType.USER); existing.setPassword("unchanged-password");
        existing.setPermissions(new HashSet<>(Set.of(permissions.get(0))));
        when(users.findById(7L)).thenReturn(Optional.of(existing));
        authenticate("ADMIN");
        mvc = MockMvcBuilders.standaloneSetup(context.getBean(UserController.class))
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();
    }
    @AfterEach void cleanup() { SecurityContextHolder.clearContext(); context.close(); }

    @Test void bothFormsOfferAllNewPermissionsAndCreationSavesTheSelection() throws Exception {
        for (String url : List.of("/admin/users/create", "/admin/users/edit/7")) {
            mvc.perform(get(url)).andExpect(status().isOk()).andExpect(view().name("admin/users/form"))
                    .andExpect(model().attribute("permissions", permissions)).andExpect(model().attributeExists("menuPermissionNames"));
        }
        mvc.perform(post("/admin/users/create").param("username", "new-user").param("email", "new@example.com")
                .param("role", "USER").param("password", "new-password").param("permissionIds", "1", "3").param("id", "99"))
                .andExpect(redirectedUrl("/admin/users?success=created"));
        verify(users).saveUser(argThat(user -> user.getId() == null && ids(user).equals(Set.of(1L, 3L))));
    }

    @Test void editingAddsAndRemovesPermissionsWithoutChangingThePassword() throws Exception {
        mvc.perform(post("/admin/users/edit/7").param("username", "existing").param("email", "existing@example.com")
                .param("role", "USER").param("permissionIds", "2", "3").param("id", "99"))
                .andExpect(redirectedUrl("/admin/users?success=updated"));
        assertEquals(Set.of(2L, 3L), ids(existing)); assertEquals(7L, existing.getId());
        assertEquals("unchanged-password", existing.getPassword());
        mvc.perform(post("/admin/users/edit/7").param("username", "existing").param("email", "existing@example.com").param("role", "USER"))
                .andExpect(redirectedUrl("/admin/users?success=updated"));
        assertTrue(existing.getPermissions().isEmpty());
    }

    @ParameterizedTest @ValueSource(strings = {"/admin/users/create", "/admin/users/edit/7"})
    void validationErrorsKeepSelectionsAndTheCorrectFormAction(String url) throws Exception {
        var result = mvc.perform(post(url).param("username", "new").param("role", "INVALID").param("permissionIds", "2", "3"))
                .andExpect(view().name("admin/users/form")).andExpect(model().attributeHasFieldErrors("user", "role"))
                .andReturn();
        var formUser = (User) result.getModelAndView().getModel().get("user");
        assertEquals(Set.of(2L, 3L), ids(formUser));
        assertEquals(url.endsWith("/7") ? 7L : null, formUser.getId());
        verify(users, never()).saveUser(any()); verify(users, never()).updateUser(any());
        assertEquals(Set.of(1L), ids(existing));
    }

    @ParameterizedTest @ValueSource(strings = {"/admin/users/create", "/admin/users/edit/7"})
    void duplicateUsernameKeepsSelectionsWithoutSaving(String url) throws Exception {
        when(users.existsByUsername("taken")).thenReturn(true);
        var result = mvc.perform(post(url).param("username", "taken").param("role", "USER").param("permissionIds", "2"))
                .andExpect(view().name("admin/users/form")).andExpect(model().attributeExists("usernameError")).andReturn();
        assertEquals(Set.of(2L), ids((User) result.getModelAndView().getModel().get("user")));
        verify(users, never()).saveUser(any()); verify(users, never()).updateUser(any());
    }

    @ParameterizedTest @ValueSource(strings = {"USER", "MANAGER"})
    void nonAdministratorsCannotGrantPermissionsButCanOpenTheirProfile(String role) throws Exception {
        authenticate(role);
        var controller = context.getBean(UserController.class);
        var input = new User(); var binding = new BeanPropertyBindingResult(input, "user"); var model = new ExtendedModelMap();
        assertThrows(AccessDeniedException.class, () -> controller.showCreateForm(model));
        assertThrows(AccessDeniedException.class, () -> controller.showEditForm(7L, model));
        assertThrows(AccessDeniedException.class, () -> controller.createUser(input, binding, List.of(1L), model));
        assertThrows(AccessDeniedException.class, () -> controller.updateUser(7L, input, binding, List.of(1L), model));
        verifyNoInteractions(users, permissionService);
        mvc.perform(get("/admin/users/profile")).andExpect(status().isOk()).andExpect(view().name("admin/users/profile"));
    }

    private Set<Long> ids(User user) { return user.getPermissions().stream().map(Permission::getId).collect(java.util.stream.Collectors.toSet()); }
    private void authenticate(String role) {
        var user = new User(); user.setId(1L); user.setUsername("actor"); user.setRole(RoleType.valueOf(role));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new CustomUserDetails(user), null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }
}
