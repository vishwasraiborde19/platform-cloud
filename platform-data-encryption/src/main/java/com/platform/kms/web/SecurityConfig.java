package com.platform.kms.web;

import com.platform.kms.config.KmsProperties;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Stateless HTTP Basic for service clients. Roles are deliberately separate: KEY_ADMIN manages the key lifecycle but
 * cannot encrypt/decrypt; KEY_USER uses keys but cannot rotate/disable/delete them (separation of duties).
 * Serve this over TLS (server.ssl.*) - credentials and plaintext cross the wire.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    UserDetailsService users(KmsProperties props, PasswordEncoder encoder) {
        List<org.springframework.security.core.userdetails.UserDetails> list = props.getClients().stream()
                .map(c -> User.withUsername(c.getId()).password(c.getSecret())
                        .roles(c.getRoles().toArray(String[]::new)).build()).toList();
        return new InMemoryUserDetailsManager(list);
    }

    @Bean
    SecurityFilterChain chain(HttpSecurity http) throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/actuator/health/**").permitAll()
                        .requestMatchers("/api/v1/crypto/**").hasRole("KEY_USER")
                        .requestMatchers("/api/v1/keys/**", "/api/v1/master/**").hasRole("KEY_ADMIN")
                        .anyRequest().denyAll())
                .httpBasic(Customizer.withDefaults());
        return http.build();
    }
}
