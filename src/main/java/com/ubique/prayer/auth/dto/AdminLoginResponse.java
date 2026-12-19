package com.ubique.prayer.auth.dto;

public record AdminLoginResponse(
        String tokenType,
        String accessToken,
        long expiresIn
) { }
