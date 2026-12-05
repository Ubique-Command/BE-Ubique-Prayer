package com.ubique.prayer.config;

import org.springframework.context.annotation.Bean;
import org.springframework.security.config.Customizer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import com.ubique.prayer.prayer.PrayerPrincipal;
import java.util.List;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;

@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, ObjectProvider<JwtDecoder> decoders) throws Exception {
		http
            .cors(Customizer.withDefaults())
			.authorizeHttpRequests(authorize -> authorize
				.requestMatchers(HttpMethod.GET,
					"/actuator/health", "/actuator/health/**",
					"/v3/api-docs", "/v3/api-docs/**", "/v3/api-docs.yaml",
					"/swagger-ui.html", "/swagger-ui/**").permitAll()
				// Authentication adapters supply a verified PrayerPrincipal; no user-id header bypass.
				.requestMatchers("/api/prayers", "/api/prayers/**").authenticated()
				.anyRequest().denyAll())
			.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.requestCache(AbstractHttpConfigurer::disable)
			.formLogin(AbstractHttpConfigurer::disable)
			.httpBasic(AbstractHttpConfigurer::disable)
			.logout(AbstractHttpConfigurer::disable)
			.exceptionHandling(exceptions -> exceptions
				.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)));
		JwtDecoder decoder=decoders.getIfAvailable();
        if(decoder!=null) {
            http.oauth2ResourceServer(resource -> resource.jwt(jwt -> jwt.decoder(decoder)
                .jwtAuthenticationConverter(token -> UsernamePasswordAuthenticationToken.authenticated(
                    new PrayerPrincipal(Long.parseLong(token.getSubject())), null, List.of()))));
        }
        return http.build();
	}

}
