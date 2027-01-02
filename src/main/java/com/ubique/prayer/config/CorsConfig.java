package com.ubique.prayer.config;

import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration(proxyBeanMethods = false)
public class CorsConfig {
    @Bean
    UrlBasedCorsConfigurationSource corsConfigurationSource(
        @Value("${prayer.cors.allowed-origins:}") String allowedOrigins) {
        var origins = Arrays.stream(allowedOrigins.split(","))
            .map(String::trim).filter(origin -> !origin.isEmpty()).toList();
        var source = new UrlBasedCorsConfigurationSource();

        // Browser API requests use credentials from the explicitly allowed origins.
        var prayerConfiguration = new CorsConfiguration();
        prayerConfiguration.setAllowedOrigins(origins);
        prayerConfiguration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        prayerConfiguration.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        prayerConfiguration.setExposedHeaders(List.of("Location"));
        prayerConfiguration.setAllowCredentials(true);
        prayerConfiguration.setMaxAge(3600L);
        source.registerCorsConfiguration("/api/prayers", prayerConfiguration);
        source.registerCorsConfiguration("/api/prayers/**", prayerConfiguration);

        // Shared Axios requests include cookies for auth and community-unit APIs.
        var browserApiConfiguration = new CorsConfiguration();
        browserApiConfiguration.setAllowedOrigins(origins);
        browserApiConfiguration.setAllowedMethods(List.of("GET", "POST", "DELETE", "OPTIONS"));
        browserApiConfiguration.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        browserApiConfiguration.setExposedHeaders(List.of("Location"));
        browserApiConfiguration.setAllowCredentials(true);
        browserApiConfiguration.setMaxAge(3600L);
        source.registerCorsConfiguration("/api/auth", browserApiConfiguration);
        source.registerCorsConfiguration("/api/auth/**", browserApiConfiguration);
        source.registerCorsConfiguration("/api/admin/**", browserApiConfiguration);
        source.registerCorsConfiguration("/api/community-units/**", browserApiConfiguration);
        return source;
    }
}

