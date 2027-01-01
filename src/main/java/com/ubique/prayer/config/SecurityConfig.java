package com.ubique.prayer.config;

import java.util.List;

import com.ubique.prayer.auth.oauth.KakaoOAuth2User;
import com.ubique.prayer.auth.oauth.KakaoOAuth2UserService;
import com.ubique.prayer.auth.service.AuthService;
import com.ubique.prayer.auth.service.JwtTokenService;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.config.Customizer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import com.ubique.prayer.prayer.PrayerPrincipal;
import java.util.List;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

    @Bean
    @Order(1)
    @ConditionalOnProperty(name = "app.admin.enabled", havingValue = "true")
    SecurityFilterChain adminSecurityFilterChain(HttpSecurity http,
            @Qualifier("adminJwtDecoder") JwtDecoder adminJwtDecoder) throws Exception {
        http
            .securityMatcher(request -> {
                String path = request.getServletPath();
                boolean adminApi = path.startsWith("/api/admin/") && !"/api/admin/login".equals(path);
                boolean cellWrite = "POST".equals(request.getMethod())
                        && ("/api/community-units/cells/create".equals(path)
                        || "/api/community-units/cells/modify".equals(path));
                boolean cellDelete = "DELETE".equals(request.getMethod())
                        && path.matches("/api/community-units/cells/[0-9]+");
                return adminApi || cellWrite || cellDelete;
            })
            .cors(Customizer.withDefaults())
            .csrf(AbstractHttpConfigurer::disable)
            .authorizeHttpRequests(authorize -> authorize
                    .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                    .anyRequest().hasAuthority("ROLE_ADMIN"))
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .oauth2ResourceServer(resourceServer -> resourceServer.jwt(jwt -> jwt
                    .decoder(adminJwtDecoder)
                    .jwtAuthenticationConverter(jwtAuthenticationConverter())))
            .exceptionHandling(exceptions -> exceptions
                    .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)));
        return http.build();
    }
    @Bean
    @Order(2)
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            ClientRegistrationRepository clientRegistrationRepository,
            KakaoOAuth2UserService kakaoOAuth2UserService,
            AuthService authService,
            JwtTokenService jwtTokenService,
            @Qualifier("jwtDecoder") JwtDecoder jwtDecoder,
            @Value("${app.frontend.base-url}") String frontendBaseUrl
    ) throws Exception {
        String frontendUrl = frontendBaseUrl.replaceAll("/+$", "");
        http
            .cors(Customizer.withDefaults())
            .csrf(AbstractHttpConfigurer::disable)
            .authorizeHttpRequests(authorize -> authorize
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .requestMatchers(HttpMethod.GET,
                    "/actuator/health",
                    "/actuator/health/**",
                    "/oauth2/**",
                    "/api/auth/kakao",
                    "/api/community-units/cells",
                    "/api/community-units/ministries",
                    "/api/community-units/teams",
                    "/login/oauth2/**",
                    "/v3/api-docs",
                    "/v3/api-docs/**",
                    "/v3/api-docs.yaml",
                    "/swagger-ui.html",
                    "/swagger-ui/**",
                    "/api/auth/dev/signup-ticket"
                ).permitAll()
                .requestMatchers(HttpMethod.POST
                        , "/api/admin/login"
                        , "/api/auth/signup-profile"
                        , "/api/auth/signup"
                        , "/api/auth/refresh"
                        , "/api/prayers"
                        , "/api/prayers/**").permitAll()
                .anyRequest().authenticated())
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .requestCache(AbstractHttpConfigurer::disable)
            .oauth2ResourceServer(resourceServer -> resourceServer.jwt(jwt ->
                jwt.decoder(jwtDecoder).jwtAuthenticationConverter(prayerJwtAuthenticationConverter())
            ))
            .oauth2Login(oauth2 -> oauth2
                // 카카오 응답을 KakaoOAuth2User로 변환
                .userInfoEndpoint(userInfo -> userInfo.userService(kakaoOAuth2UserService))
                // OAuth 인증을 시작하는 주소와 인가 요청 방식을 설정
                .authorizationEndpoint(authorization -> authorization
                    .authorizationRequestResolver(
                        kakaoAuthorizationRequestResolver(clientRegistrationRepository)
                    )
                )
                // 카카오 인증과 사용자 정보 조회 성공
                .successHandler((request, response, authentication) -> {
                    KakaoOAuth2User kakaoUser = (KakaoOAuth2User) authentication.getPrincipal();
                    AuthService.KakaoLoginDecision decision =
                        authService.processKakaoLogin(kakaoUser.userInfo());

                    var session = request.getSession(false);
                    if (session != null) {
                        session.invalidate();
                    }

                    // 신규 회원인 경우 - 약관동의 화면으로 redirect
                    if (decision.signupRequired()) {
                        response.sendRedirect(
                            frontendUrl + "/consent#signupTicket=" + decision.signupTicket()
                        );
                        return;
                    }
                    // 기존 회원인 경우
                    else {
                        // JWT Token 발급
                        JwtTokenService.IssuedTokens tokens = jwtTokenService.issueForUser(decision.userId());
                        response.addHeader("Set-Cookie", jwtTokenService.refreshCookie(tokens.refreshToken()));
                        response.sendRedirect(frontendUrl + "/prayer-posts#accessToken=" + tokens.accessToken());
                    }
                })
                .failureHandler((request, response, exception) -> {
                    System.err.println("Kakao OAuth2 login failed: " + exception.getMessage());
                    var session = request.getSession(false);
                    if (session != null) {
                        session.invalidate();
                    }
                    response.sendRedirect(frontendUrl + "/?error=kakao");
                })
            )
            .formLogin(AbstractHttpConfigurer::disable)
            .httpBasic(AbstractHttpConfigurer::disable)
            .logout(AbstractHttpConfigurer::disable)
            .exceptionHandling(exceptions -> exceptions
                .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)));
        return http.build();
    }

    private JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter authoritiesConverter = new JwtGrantedAuthoritiesConverter();
        authoritiesConverter.setAuthoritiesClaimName("authorities");
        authoritiesConverter.setAuthorityPrefix("");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authoritiesConverter);
        return converter;
    }

    private Converter<Jwt, ? extends AbstractAuthenticationToken> prayerJwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter authoritiesConverter = new JwtGrantedAuthoritiesConverter();
        authoritiesConverter.setAuthoritiesClaimName("authorities");
        authoritiesConverter.setAuthorityPrefix("");
        return jwt -> UsernamePasswordAuthenticationToken.authenticated(
                new PrayerPrincipal(Long.parseLong(jwt.getSubject())),
                jwt,
                authoritiesConverter.convert(jwt)
        );
    }

    private OAuth2AuthorizationRequestResolver kakaoAuthorizationRequestResolver(
            ClientRegistrationRepository clientRegistrationRepository
    ) {
        var resolver = new DefaultOAuth2AuthorizationRequestResolver(
            clientRegistrationRepository,
            "/oauth2/authorization"
        );
        resolver.setAuthorizationRequestCustomizer(builder ->
            builder.authorizationRequestUri(uriBuilder ->
                uriBuilder.queryParam("prompt", "login").build()
            )
        );
        return resolver;
    }
}
