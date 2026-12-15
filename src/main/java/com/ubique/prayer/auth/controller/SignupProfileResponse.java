package com.ubique.prayer.auth.controller;

public record SignupProfileResponse(
        String name,
        String phoneNumber,
        boolean hasEmail
) { }
