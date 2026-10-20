package sv.timdev.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import sv.timdev.repository.UserRepository;
import org.springframework.security.web.session.HttpSessionEventPublisher;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import sv.timdev.enums.RoleType;
import sv.timdev.listener.SessionTracker;
import sv.timdev.service.CustomUserDetailsService;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final CustomUserDetailsService customUserDetailsService;
    private final CustomAuthenticationFailureHandler customAuthenticationFailureHandler;
    private final CustomSessionInformationExpiredStrategy customSessionInformationExpiredStrategy;
    private final SessionTracker sessionTracker;
    private final MenuAuthenticationSuccessHandler menuAuthenticationSuccessHandler;

    @Lazy
    @Autowired
    private SessionValidationFilter sessionValidationFilter;

    @Autowired
    private UserRepository users;

    public SecurityConfig(
            JwtAuthenticationFilter jwtAuthenticationFilter,
            CustomUserDetailsService customUserDetailsService,
            CustomAuthenticationFailureHandler customAuthFailureHandler,
            CustomSessionInformationExpiredStrategy customSessionInformationExpiredStrategy,
            SessionTracker sessionTracker,
            MenuAuthenticationSuccessHandler menuAuthenticationSuccessHandler) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.customUserDetailsService = customUserDetailsService;
        this.customAuthenticationFailureHandler = customAuthFailureHandler;
        this.customSessionInformationExpiredStrategy = customSessionInformationExpiredStrategy;
        this.sessionTracker = sessionTracker;
        this.menuAuthenticationSuccessHandler = menuAuthenticationSuccessHandler;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/",
                                "/auth/login",
                                "/auth/logout",
                                "/auth/register",
                                "/css/**",
                                "/js/**",
                                "/images/**",
                                "/webjars/**",
                                "/error")
                        .permitAll()

                        // Match restricted pages before the catch-all role rule.
                        .requestMatchers("/admin/**").hasRole("ADMIN")
                        .requestMatchers("/fuel-shifts", "/fuel-shifts/**",
                                "/company-trucks/user-record", "/company-trucks/user-record/**",
                                "/company-small-trucks/user-record", "/company-small-trucks/user-record/**")
                        .hasAnyAuthority("ROLE_ADMIN", "ROLE_MANAGER", "COMPANY_TRUCK_VIEW")

                        // API endpoints
                        .requestMatchers("/api/v1/auth/**").permitAll()
                        .requestMatchers("/api/v1/**").authenticated()
                        .requestMatchers("/api/v1/**")
                        .hasAnyRole(
                                RoleType.ADMIN.toString(),
                                RoleType.MANAGER.toString(),
                                RoleType.USER.toString()

                        )

                        // Web endpoints
                        .requestMatchers("/**")
                        .hasAnyRole(
                                RoleType.ADMIN.toString(),
                                RoleType.MANAGER.toString(),
                                RoleType.USER.toString()

                        )
                        .requestMatchers("/api/v1/auth/**").permitAll()
                        .requestMatchers("/api/v1/**").authenticated()

                        .requestMatchers("/ws/**").permitAll()

                        .anyRequest().authenticated())

                .csrf(csrf -> csrf
                        .ignoringRequestMatchers("/auth/logout", "/api/v1/**", "/api/destination-invoices/**", "/ws/**"))

                // Form login
                .formLogin(form -> form
                        .loginPage("/auth/login")
                        .loginProcessingUrl("/auth/login")
                        .failureHandler(customAuthenticationFailureHandler)
                        .successHandler(menuAuthenticationSuccessHandler)
                        .permitAll())

                // Logout
                .logout(logout -> logout
                        .logoutRequestMatcher(new OrRequestMatcher(
                                new AntPathRequestMatcher("/auth/logout", "GET"),
                                new AntPathRequestMatcher("/auth/logout", "POST")))
                        .logoutSuccessUrl("/auth/login?logout=true")
                        .invalidateHttpSession(true)
                        .clearAuthentication(true)
                        .deleteCookies("JSESSIONID", "remember-me")
                        .permitAll())

                // Session management
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED)
                        .maximumSessions(1)
                        .maxSessionsPreventsLogin(false)
                        .expiredSessionStrategy(customSessionInformationExpiredStrategy)
                        .sessionRegistry(sessionRegistry()))

                // Remember me
                .rememberMe(rememberMe -> rememberMe
                        .key("uniqueAndSecretKey")
                        .rememberMeServices(new PermissionRememberMeServices("uniqueAndSecretKey", customUserDetailsService, users)))

                // Add filters
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(sessionValidationFilter, AuthorizationFilter.class)

                .addFilterAfter((request, response, chain) -> {
                    HttpSession session = ((HttpServletRequest) request).getSession(false);
                    if (session != null && sessionTracker != null) {
                        sessionTracker.updateActivity(session.getId());
                    }
                    chain.doFilter(request, response);
                }, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public org.springframework.boot.web.servlet.FilterRegistrationBean<SessionValidationFilter> sessionValidationRegistration() {
        var registration = new org.springframework.boot.web.servlet.FilterRegistrationBean<>(sessionValidationFilter);
        registration.setEnabled(false); // Run only inside Spring Security, after authentication has loaded.
        return registration;
    }

    @Bean
    public SessionRegistry sessionRegistry() {
        return new SessionRegistryImpl();
    }

    @Bean
    public HttpSessionEventPublisher httpSessionEventPublisher() {
        return new HttpSessionEventPublisher();
    }

    @Bean
    public AuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider authProvider = new DaoAuthenticationProvider();
        authProvider.setUserDetailsService(customUserDetailsService);
        authProvider.setPasswordEncoder(passwordEncoder());
        return authProvider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authConfig) throws Exception {
        return authConfig.getAuthenticationManager();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}