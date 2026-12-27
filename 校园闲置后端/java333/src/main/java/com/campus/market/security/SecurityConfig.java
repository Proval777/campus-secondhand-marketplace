package com.campus.market.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.core.annotation.Order;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.config.Customizer;

@Configuration
@RequiredArgsConstructor
public class SecurityConfig {
    private final JwtAuthenticationFilter jwtFilter;
    @Bean PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }
    @Bean FilterRegistrationBean<JwtAuthenticationFilter> jwtRegistration(JwtAuthenticationFilter filter) {
        var registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }
    @Bean @Order(1)
    SecurityFilterChain staffSecurityFilterChain(HttpSecurity http, PasswordEncoder encoder,
            @Value("${app.staff.username:support}") String username,
            @Value("${app.staff.password:}") String password) throws Exception {
        boolean configured = username.matches("[A-Za-z0-9_.-]{1,80}")
                && password.length() >= 16 && password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= 72;
        AuthenticationEntryPoint entryPoint = (request, response, cause) -> {
            response.setStatus(configured ? 401 : 503);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write(configured
                    ? "{\"code\":401,\"message\":\"请输入有效的客服账号和密码\"}"
                    : "{\"code\":503,\"message\":\"工作台尚未配置登录凭据\"}");
        };
        http.securityMatcher("/api/staff/**").csrf(c -> c.disable()).cors(Customizer.withDefaults())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(e -> e.authenticationEntryPoint(entryPoint));
        if (configured) {
            var account = User.withUsername(username).password(encoder.encode(password)).roles("SUPPORT_STAFF").build();
            var provider = new DaoAuthenticationProvider();
            provider.setUserDetailsService(new InMemoryUserDetailsManager(account));
            provider.setPasswordEncoder(encoder);
            http.authenticationProvider(provider)
                    .httpBasic(basic -> basic.authenticationEntryPoint(entryPoint))
                    .authorizeHttpRequests(a -> a.anyRequest().hasRole("SUPPORT_STAFF"));
        } else {
            http.authorizeHttpRequests(a -> a.anyRequest().denyAll());
        }
        return http.build();
    }
    @Bean @Order(2)
    SecurityFilterChain securityFilterChain(HttpSecurity http, PilotAccess pilot) throws Exception {
        return http.csrf(c -> c.disable()).cors(Customizer.withDefaults()).sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> {
                    var docs = a.requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs", "/v3/api-docs/**");
                    if (pilot.enabled()) docs.denyAll(); else docs.permitAll();
                    a.requestMatchers("/api/auth/login", "/api/auth/register", "/error").permitAll()
                            .requestMatchers(HttpMethod.GET, "/api/auth/config").permitAll()
                            .requestMatchers(HttpMethod.GET, "/api/products/**", "/api/categories/**", "/api/schools", "/uploads/**").permitAll()
                            .anyRequest().authenticated();
                })
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((request, response, cause) -> {
                            response.setStatus(401);
                            response.setContentType("application/json;charset=UTF-8");
                            response.getWriter().write("{\"code\":401,\"message\":\"请先登录\"}");
                        })
                        .accessDeniedHandler((request, response, cause) -> {
                            response.setStatus(403);
                            response.setContentType("application/json;charset=UTF-8");
                            response.getWriter().write("{\"code\":403,\"message\":\"无权访问\"}");
                        }))
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class).build();
    }
}
