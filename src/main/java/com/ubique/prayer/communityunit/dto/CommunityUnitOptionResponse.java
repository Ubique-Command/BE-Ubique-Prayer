package com.ubique.prayer.communityunit.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "셀 또는 사역팀 선택 항목")
public record CommunityUnitOptionResponse(
        @Schema(description = "조직 식별자", example = "10")
        Long unitId,
        @Schema(description = "조직 이름", example = "은혜 셀")
        String name,
        @Schema(description = "셀 분류. 셀 선택 항목에서만 제공", example = "S", nullable = true)
        String cellCategory
) {}
