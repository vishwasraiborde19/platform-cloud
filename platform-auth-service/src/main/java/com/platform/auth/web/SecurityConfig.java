package com.platform.auth.web;

import com.platform.auth.core.SecurityContributor;
import com.platform.auth.jwt.JwtBearerFilter;
import com.platform.auth.jwt.JwtService;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, JwtService jwt, List<SecurityContributor> contributors) throws Exception {
        http
                // Token/exchange endpoints authenticate with client credentials, not cookies, so CSRF does not apply.
                .csrf(c -> c.ignoringRequestMatchers("/api/**"))
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/login", "/login/**", "/saml2/**", "/api/v1/auth/**", "/.well-known/**",
                                "/actuator/health/**", "/error", "/css/**").permitAll()
                        .requestMatchers("/admin/**").hasRole(LoginCompletion.ADMIN_ROLE)
                        .anyRequest().authenticated())
                .exceptionHandling(e -> e.authenticationEntryPoint(new LoginInterceptorEntryPoint()))
                .addFilterBefore(new JwtBearerFilter(jwt), UsernamePasswordAuthenticationFilter.class)
                .logout(l -> l.logoutSuccessUrl("/login?logout"));
        for (SecurityContributor c : contributors) {
            c.contribute(http);
        }
        return http.build();
    }
}
