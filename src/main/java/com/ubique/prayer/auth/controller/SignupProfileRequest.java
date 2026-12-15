package com.ubique.prayer.auth.controller;

import jakarta.validation.constraints.NotBlank;

public record SignupProfileRequest(@NotBlank String signupTicket) { }
