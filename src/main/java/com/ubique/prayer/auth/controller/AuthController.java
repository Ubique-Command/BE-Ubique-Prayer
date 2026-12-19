package com.ubique.prayer.auth.controller;

import java.net.URI;

import com.ubique.prayer.auth.dto.SignupRequest;
import com.ubique.prayer.auth.service.AuthService;
import com.ubique.prayer.auth.service.JwtTokenService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService authService;
    private final JwtTokenService jwtTokenService;

    public AuthController(AuthService authService, JwtTokenService jwtTokenService) {
        this.authService = authService;
        this.jwtTokenService = jwtTokenService;
    }

    @GetMapping("/kakao")
    public ResponseEntity<Void> startKakaoLogin() {
        URI authorizationUri = URI.create("/oauth2/authorization/kakao");
        return ResponseEntity.status(HttpStatus.FOUND).location(authorizationUri).build();
    }

    @PostMapping("/signup")
    public ResponseEntity<AuthTokenResponse> signup(@Valid @RequestBody SignupRequest request) {
        AuthService.RegisteredMember member = authService.completeSignup(request);
        return tokenResponse(jwtTokenService.issueForUser(member.userId()));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthTokenResponse> refresh(
            @CookieValue(name = "ubique_refresh", required = false) String refreshToken
    ) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh token is required");
        }
        return tokenResponse(jwtTokenService.rotateRefreshToken(refreshToken));
    }

    private ResponseEntity<AuthTokenResponse> tokenResponse(JwtTokenService.IssuedTokens tokens) {
        AuthTokenResponse body = new AuthTokenResponse(
                tokens.userId(), tokens.name(), tokens.role(), "Bearer", tokens.accessToken(), tokens.expiresIn()
        );
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, jwtTokenService.refreshCookie(tokens.refreshToken()))
                .body(body);
    }
}
