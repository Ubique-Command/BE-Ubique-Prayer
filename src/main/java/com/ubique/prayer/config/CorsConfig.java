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
        @Value("${prayer.cors.allowed-origins:}") String allowedOrigins,
        @Value("${app.frontend.base-url}") String frontendBaseUrl) {
        var configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(Arrays.stream((allowedOrigins + "," + frontendBaseUrl.replaceAll("/+$", "")).split(","))
            .map(String::trim).filter(origin -> !origin.isEmpty()).distinct().toList());
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        configuration.setExposedHeaders(List.of("Location"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/prayers", configuration);
        source.registerCorsConfiguration("/api/prayers/**", configuration);
        source.registerCorsConfiguration("/api/auth/**", configuration);
        source.registerCorsConfiguration("/api/community-units/**", configuration);
        return source;
    }
}
