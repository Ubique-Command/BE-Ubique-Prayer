package com.ubique.prayer.auth.controller;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record SignupRequest(
        @NotBlank String signupTicket,
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Size(max = 11) String phone,
        @NotNull @Positive Long unitId,
        List<@NotBlank String> teamNames
) { }

