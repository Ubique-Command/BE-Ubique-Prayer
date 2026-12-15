package com.ubique.prayer.auth.controller;

public record AuthTokenResponse(
        Long userId,
        String name,
        String role,
        String tokenType,
        String accessToken,
        long expiresIn
) { }
