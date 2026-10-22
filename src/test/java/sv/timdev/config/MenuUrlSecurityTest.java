package sv.timdev.config;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.bind.annotation.*;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import sv.timdev.repository.UserRepository;
import sv.timdev.service.*;
import sv.timdev.listener.SessionTracker;

@SpringJUnitConfig(MenuUrlSecurityTest.Config.class) @WebAppConfiguration
class MenuUrlSecurityTest {
    @Configuration @EnableWebMvc @Import(SecurityConfig.class)
    static class Config {
        @Bean MenuAccessService menuAccess(){return new MenuAccessService();}
        @Bean JwtAuthenticationFilter jwt(){return new JwtAuthenticationFilter(mock(sv.timdev.util.JwtUtil.class),details());}
        @Bean CustomUserDetailsService details(){return mock(CustomUserDetailsService.class);}
        @Bean CustomAuthenticationFailureHandler failure(){return mock(CustomAuthenticationFailureHandler.class);}
        @Bean CustomSessionInformationExpiredStrategy expired(){return mock(CustomSessionInformationExpiredStrategy.class);}
        @Bean SessionTracker tracker(){return mock(SessionTracker.class);}
        @Bean MenuAuthenticationSuccessHandler success(){return mock(MenuAuthenticationSuccessHandler.class);}
        @Bean UserRepository users(){return mock(UserRepository.class);}
        @Bean SessionValidationFilter validation(org.springframework.security.core.session.SessionRegistry registry){return new SessionValidationFilter(registry,users());}
        @Bean Routes routes(){return new Routes();}
    }
    @RestController static class Routes {
        @GetMapping({"/account","/admin/users","/temporary/company-trucks","/settings","/auth/login"}) String page(){return "ok";}
        @PostMapping("/account") String save(){return "ok";}
        @PostMapping("/auth/login") String login(){return "never reached without CSRF";}
    }
    @Autowired WebApplicationContext context;
    MockMvc mvc;
    @BeforeEach void setup(){mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();}
    @Test void adminRoleCannotOpenMenusWithoutPermissionsButAnyRoleCanEditOwnAccount() throws Exception {
        mvc.perform(get("/admin/users").servletPath("/admin/users").with(user("admin").roles("ADMIN"))).andExpect(status().isForbidden());
        mvc.perform(get("/account").servletPath("/account").with(user("user").roles("USER"))).andExpect(status().isOk());
        mvc.perform(get("/account").servletPath("/account")).andExpect(status().is3xxRedirection());
    }
    @Test void explicitPermissionAllowsNonAdminAndCannotOpenAnotherModule() throws Exception {
        var account=user("entry").authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("TEMPORARY_COMPANY_TRUCK_ACCESS"));
        mvc.perform(get("/temporary/company-trucks").servletPath("/temporary/company-trucks").with(account)).andExpect(status().isOk());
        mvc.perform(get("/settings").servletPath("/settings").with(account)).andExpect(status().isForbidden());
        mvc.perform(get("/admin/users").servletPath("/admin/users").with(user("viewer").authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("USER_VIEW")))).andExpect(status().isOk());
    }
    @Test void accountPostsStillRequireCsrf() throws Exception {
        mvc.perform(post("/account").servletPath("/account").with(user("user").roles("USER"))).andExpect(status().isForbidden());
        mvc.perform(post("/account").servletPath("/account").with(user("user").roles("USER")).with(csrf())).andExpect(status().isOk());
    }
    @Test void actualChainRecoversLoginCsrfWithoutAcceptingInvalidForm() throws Exception {
        mvc.perform(post("/auth/login").servletPath("/auth/login")).andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/auth/login?formExpired=true"));
    }
}
