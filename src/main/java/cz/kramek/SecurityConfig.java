package cz.kramek;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
class SecurityConfig {
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            // SPA setup: a JavaScript-readable XSRF-TOKEN cookie, echoed back in the X-XSRF-TOKEN header.
            .csrf(csrf -> csrf.spa())
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/error").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/csrf", "/api/products/**", "/api/orders/by-token/**", "/api/payments/gopay/notify", "/actuator/health/**",
                                 "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                .requestMatchers("/api/cart/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/checkout", "/api/orders/by-token/*/pay").permitAll()
                .anyRequest().authenticated())
            .httpBasic(Customizer.withDefaults());   // temporary, replaced by the admin login in Part 7
        return http.build();
    }
}
