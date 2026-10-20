package sv.timdev.config;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.util.Optional;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.web.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.web.servlet.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import sv.timdev.controller.SessionStatusController;
import sv.timdev.dto.CustomUserDetails;
import sv.timdev.entity.User;
import sv.timdev.enums.RoleType;
import sv.timdev.listener.SessionTracker;
import sv.timdev.repository.UserRepository;
import sv.timdev.service.CustomUserDetailsService;
import sv.timdev.util.JwtUtil;

class PermissionLogoutFilterChainTest {
    @Configuration @EnableWebMvc static class Mvc {}
    @RestController static class ProtectedEndpoint {
        int writes;
        @PostMapping("/protected-write") public String write() { writes++; return "saved"; }
    }
    AnnotationConfigWebApplicationContext context;
    MockMvc mvc;
    UserRepository users;
    @BeforeEach void setup() {
        users=mock(UserRepository.class);
        var details=mock(CustomUserDetailsService.class);
        context=new AnnotationConfigWebApplicationContext();context.setServletContext(new MockServletContext());
        context.addBeanFactoryPostProcessor(factory -> {
            factory.registerSingleton("users",users);
            factory.registerSingleton("details",details);
            factory.registerSingleton("jwtFilter",new JwtAuthenticationFilter(mock(JwtUtil.class),details));
            factory.registerSingleton("failure",new CustomAuthenticationFailureHandler());
            factory.registerSingleton("expired",new CustomSessionInformationExpiredStrategy());
            factory.registerSingleton("tracker",mock(SessionTracker.class));
            factory.registerSingleton("success",mock(MenuAuthenticationSuccessHandler.class));
        });
        context.register(Mvc.class,SecurityConfig.class,SessionValidationFilter.class,SessionStatusController.class,ProtectedEndpoint.class);
        context.refresh();mvc=org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }
    @AfterEach void close() { SecurityContextHolder.clearContext();context.close(); }
    @Test void actualSecurityChainChecksRevisionBeforeControllerAndHeartbeatRequiresLogin() throws Exception {
        var user=new User();user.setId(7L);user.setUsername("target");user.setRole(RoleType.USER);user.setActive(true);
        var principal=new CustomUserDetails(user);var security=SecurityContextHolder.createEmptyContext();security.setAuthentication(new UsernamePasswordAuthenticationToken(principal,null,principal.getAuthorities()));
        var session=new MockHttpSession();session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,security);
        when(users.findPermissionVersionById(7L)).thenReturn(Optional.of(0L));
        mvc.perform(get("/auth/session-status").session(session)).andExpect(status().isNoContent());
        when(users.findPermissionVersionById(7L)).thenReturn(Optional.of(1L));
        mvc.perform(post("/protected-write").session(session).with(csrf()).header("X-Requested-With","XMLHttpRequest"))
                .andExpect(status().isUnauthorized()).andExpect(cookie().maxAge("remember-me",0));
        assertEquals(0,context.getBean(ProtectedEndpoint.class).writes);assertTrue(session.isInvalid());
        mvc.perform(get("/auth/session-status")).andExpect(status().is3xxRedirection());
    }
}
