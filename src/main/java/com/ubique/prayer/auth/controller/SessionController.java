package com.ubique.prayer.auth.controller;

import com.ubique.prayer.auth.service.JwtTokenService;
import com.ubique.prayer.prayer.PrayerPrincipal;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
class SessionController {
    private final JwtTokenService tokens;

    SessionController(JwtTokenService tokens) { this.tokens=tokens; }

    @PostMapping("/logout")
    ResponseEntity<Void> logout(@AuthenticationPrincipal PrayerPrincipal principal,
            @CookieValue(name="ubique_refresh",required=false) String refresh) {
        tokens.logout(principal.userId(),refresh);
        return clearCookie();
    }

    @DeleteMapping("/me")
    ResponseEntity<Void> withdraw(@AuthenticationPrincipal PrayerPrincipal principal) {
        tokens.withdraw(principal.userId());
        return clearCookie();
    }

    private ResponseEntity<Void> clearCookie() {
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE,tokens.expiredCookie()).build();
    }
}
