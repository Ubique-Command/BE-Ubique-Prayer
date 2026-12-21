package com.ubique.prayer.auth.dto;

import java.time.LocalDate;
import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record SignupRequest(
        @NotBlank String signupTicket,
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Size(max = 11) String phoneNumber,
        @Past LocalDate birth,
        @NotNull @Positive Long cellId,
        List<@NotNull @Positive Long> teamIds
) { }

