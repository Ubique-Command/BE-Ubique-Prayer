package com.ubique.prayer.auth.controller;

import com.ubique.prayer.auth.service.PendingSignupTicketService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class SignupProfileController {
    private final PendingSignupTicketService pendingSignupTicketService;

    public SignupProfileController(PendingSignupTicketService pendingSignupTicketService) {
        this.pendingSignupTicketService = pendingSignupTicketService;
    }

    /** Exchanges the short-lived signup ticket for profile fields and Kakao-required-data availability. */
    @PostMapping("/signup-profile")
    public ResponseEntity<SignupProfileResponse> getSignupProfile(
            @Valid @RequestBody SignupProfileRequest request
    ) {
        var profile = pendingSignupTicketService.getProfile(request.signupTicket());
        return ResponseEntity.ok(new SignupProfileResponse(
                profile.name(),
                profile.phoneNumber(),
                profile.birthDate(),
                profile.email() != null && !profile.email().isBlank()
        ));
    }
}

