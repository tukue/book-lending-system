package se.lexicon.springboot_practice.config;

import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                .authorizeHttpRequests(authorize -> authorize
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, "/").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/csrf").authenticated()
                        // Intentional first-match policy: any authenticated user may read the catalog.
                        .requestMatchers(HttpMethod.GET, "/api/books", "/api/books/**").authenticated()
                        // Remaining catalog methods and all member/lending access are staff-only.
                        .requestMatchers("/api/books", "/api/books/**",
                                "/api/members", "/api/members/**",
                                "/api/borrow", "/api/borrow/**").hasRole("LIBRARIAN")
                        .anyRequest().denyAll())
                .httpBasic(Customizer.withDefaults())
                .requestCache(cache -> cache.disable())
                .build();
    }
}
