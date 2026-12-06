package com.ecommerce.complaints.config;

import com.ecommerce.complaints.service.jwt.filter.JwtAuthenticationFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthFilter;

    @Bean
    public Argon2PasswordEncoder argon2PasswordEncoder() {
        return  Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    }


    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/auth/register").permitAll()
                        .requestMatchers(HttpMethod.POST, "/auth/login").permitAll()
                        .requestMatchers(HttpMethod.DELETE, "/complaints/**").hasAnyRole("MANAGER", "ADMIN", "EMPLOYEE")
                        .requestMatchers(HttpMethod.PUT, "/complaints/*/status").hasAnyRole("MANAGER", "ADMIN", "EMPLOYEE")
                        .requestMatchers(HttpMethod.GET, "/complaints/responses/pending").hasAnyRole("MANAGER", "ADMIN", "EMPLOYEE")
                        .requestMatchers(HttpMethod.GET, "/complaints/responses/pending/count").hasAnyRole("MANAGER", "ADMIN", "EMPLOYEE")
                        .requestMatchers(HttpMethod.POST, "/complaints/responses/review").hasAnyRole("MANAGER", "ADMIN", "EMPLOYEE")
                        .anyRequest().authenticated()
                )
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                )
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }

}
