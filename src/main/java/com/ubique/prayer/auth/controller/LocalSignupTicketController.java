package com.ubique.prayer.auth.controller;

import java.util.UUID;

import com.ubique.prayer.auth.oauth.KakaoUserInfo;
import com.ubique.prayer.auth.service.PendingSignupTicketService;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Local-only helper to exercise the signup UI without completing Kakao OAuth. */
@RestController
@Profile("local")
@RequestMapping("/api/auth/dev")
public class LocalSignupTicketController {
    private final PendingSignupTicketService tickets;

    public LocalSignupTicketController(PendingSignupTicketService tickets) {
        this.tickets = tickets;
    }

    @GetMapping("/signup-ticket")
    public ResponseEntity<Void> createSignupTicket() {
        String testId = UUID.randomUUID().toString();
        String ticket = tickets.create(new KakaoUserInfo(
                "local-test-" + testId,
                "테스트 사용자",
                "010-1234-5678",
                "local-" + testId + "@example.com",
                "1990",
                "0515"
        ));
        return ResponseEntity.status(HttpStatus.FOUND)
                .header(HttpHeaders.LOCATION, "http://localhost:3000/consent#signupTicket=" + ticket)
                .build();
    }
}


