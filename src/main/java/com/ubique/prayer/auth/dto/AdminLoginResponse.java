package com.ubique.prayer.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "관리자 로그인 결과")
public record AdminLoginResponse(
        @Schema(description = "토큰 유형", example = "Bearer")
        String tokenType,
        @Schema(description = "관리자 API Authorization 헤더에 사용할 JWT")
        String accessToken,
        @Schema(description = "토큰 유효 시간(초)", example = "900")
        long expiresIn
) { }
