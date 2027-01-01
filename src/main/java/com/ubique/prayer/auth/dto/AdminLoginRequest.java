package com.ubique.prayer.auth.dto;

import jakarta.validation.constraints.NotBlank;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "관리자 로그인 요청")
public record AdminLoginRequest(
        @Schema(description = "관리자 아이디", example = "admin", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank String username,
        @Schema(description = "관리자 비밀번호", example = "••••••••", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank String password
) { }
