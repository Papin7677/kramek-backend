package cz.kramek;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;

@Configuration
class SecurityConfig {
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            // SPA setup: a JavaScript-readable XSRF-TOKEN cookie, echoed back in the X-XSRF-TOKEN header.
            .csrf(csrf -> csrf.spa())
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/error").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/csrf", "/api/products/**", "/api/orders/by-token/**",
                                 "/api/shipping/**", "/api/checkout/shipping-options", "/api/payments/gopay/notify", "/feeds/**",
                                 "/actuator/health/**", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                .requestMatchers("/api/cart/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/checkout", "/api/orders/by-token/*/pay").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/admin/**").hasAnyRole("ADMIN", "ADMIN_READONLY")
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .anyRequest().denyAll())                 // a new endpoint stays closed until someone opens it
            // Status codes instead of redirects: the React app decides what to show.
            .formLogin(form -> form
                .loginProcessingUrl("/api/admin/login")
                .successHandler((req, res, auth) -> res.setStatus(HttpStatus.NO_CONTENT.value()))
                .failureHandler((req, res, ex) -> res.setStatus(HttpStatus.UNAUTHORIZED.value()))
                .permitAll())
            .logout(logout -> logout
                .logoutUrl("/api/admin/logout")
                .logoutSuccessHandler((req, res, auth) -> res.setStatus(HttpStatus.NO_CONTENT.value())))
            .exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)));
        return http.build();
    }

    /** Stores hashes as {bcrypt}..., so the algorithm can change later without breaking old passwords. */
    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    UserDetailsService users(JdbcClient jdbc) {
        return email -> jdbc.sql("select email, password_hash, role from app_user where email = ?").param(email)
            .query((rs, n) -> User.withUsername(rs.getString("email"))
                .password(rs.getString("password_hash"))
                .roles(rs.getString("role"))
                .build())
            .optional()
            .orElseThrow(() -> new UsernameNotFoundException(email));
    }
}
