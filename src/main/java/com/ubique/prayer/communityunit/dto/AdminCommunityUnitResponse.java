package com.ubique.prayer.communityunit.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "관리자 커뮤니티 조직 상세 항목")
public record AdminCommunityUnitResponse(
        @Schema(description = "조직 식별자", example = "10")
        Long unitId,
        @Schema(description = "조직 이름", example = "은혜 셀")
        String name,
        @Schema(description = "셀 분류. 셀이 아니면 null", example = "S", nullable = true)
        String cellCategory,
        @Schema(description = "조직 유형", example = "CELL", allowableValues = {"NEWCOMER", "CELL", "MINISTRY", "INTERCESSION", "TEAM"})
        String unitType,
        @Schema(description = "활성 상태", example = "ACTIVE", allowableValues = {"ACTIVE", "INACTIVE"})
        String status,
        @Schema(description = "조직 설명", example = "함께 예배하고 기도하는 셀", nullable = true)
        String description
) { }
