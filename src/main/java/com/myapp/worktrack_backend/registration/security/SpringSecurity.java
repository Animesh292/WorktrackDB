package com.myapp.worktrack_backend.registration.security;

import com.myapp.worktrack_backend.registration.auth.ClientRateLimitFilter;
import com.myapp.worktrack_backend.registration.auth.JWTAuthFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import com.myapp.worktrack_backend.registration.auth.SecurityErrorWriter;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.Filter;

import java.util.List;

@Configuration
@EnableWebSecurity
public class SpringSecurity {

    private final JWTAuthFilter jwtAuthFilter;
    private final ClientRateLimitFilter clientRateLimitFilter;

    /**
     * Comma-separated list of allowed frontend origins, e.g.:
     *   WORKTRACK_CORS_ORIGINS=https://app.worktrack.io,http://localhost:5173
     *
     * Set via environment variable — never hardcode production URLs here.
     */
    @Value("${cors.allowed-origins:http://localhost:5173}")
    private String allowedOriginsRaw;

    public SpringSecurity(JWTAuthFilter jwtAuthFilter, ClientRateLimitFilter clientRateLimitFilter) {
        this.jwtAuthFilter = jwtAuthFilter;
        this.clientRateLimitFilter = clientRateLimitFilter;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .csrf(csrf -> csrf.disable())
            .sessionManagement(session ->
                session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(exceptions ->
                exceptions.authenticationEntryPoint(
                    (request, response, e) -> SecurityErrorWriter.write(request, response,
                        HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Authentication is required")))
            .authorizeHttpRequests(auth -> auth
                // Internal error dispatch: without this every unhandled error is reported as an empty 401
                .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                // Public — registration flow (unauthenticated users apply)
                .requestMatchers(HttpMethod.POST, "/register").permitAll()
                .requestMatchers(HttpMethod.GET,  "/register/*").permitAll()
                // Public — login
                .requestMatchers(HttpMethod.POST, "/login").permitAll()
                // Public — workspace and department dropdowns for registration form
                .requestMatchers(HttpMethod.GET, "/workspaces/active").permitAll()
                .requestMatchers(HttpMethod.GET, "/workspace/*/departments").permitAll()
                // Public — OpenAPI & Swagger UI
                .requestMatchers("/api-docs", "/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                // Everything else requires a valid JWT
                .anyRequest().authenticated()
            )
            .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
            .addFilterBefore(clientRateLimitFilter, JWTAuthFilter.class); // after CORS, so that browsers can read the 429

        return http.build();
    }

    // Spring Boot also registers every Filter bean with the servlet container, outside the security chain. Both filters
    // belong only to the chain above, so that registration is switched off.
    @Bean
    public static FilterRegistrationBean<JWTAuthFilter> jwtAuthFilterRegistration(JWTAuthFilter filter) {
        return inSecurityChainOnly(filter);
    }

    @Bean
    public static FilterRegistrationBean<ClientRateLimitFilter> clientRateLimitFilterRegistration(ClientRateLimitFilter filter) {
        return inSecurityChainOnly(filter);
    }

    private static <T extends Filter> FilterRegistrationBean<T> inSecurityChainOnly(T filter) {
        FilterRegistrationBean<T> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();

        // Parse comma-separated allowed origins from env/properties
        List<String> origins = List.of(allowedOriginsRaw.split(","))
                .stream()
                .map(String::trim)
                .toList();
        config.setAllowedOrigins(origins);

        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept"));
        config.setExposedHeaders(List.of("Authorization", "Retry-After"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
