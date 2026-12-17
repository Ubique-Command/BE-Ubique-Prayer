package com.ubique.prayer.auth.controller;

import java.time.LocalDate;

public record SignupProfileResponse(
        String name,
        String phoneNumber,
        LocalDate birth,
        boolean hasEmail
) { }
