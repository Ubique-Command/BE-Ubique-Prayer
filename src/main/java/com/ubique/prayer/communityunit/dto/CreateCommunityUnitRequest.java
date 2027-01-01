package com.ubique.prayer.communityunit.dto;

import com.ubique.prayer.communityunit.domain.CellCategory;
import com.ubique.prayer.communityunit.domain.UnitType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "커뮤니티 조직 추가 요청")
public record CreateCommunityUnitRequest(
        @Schema(description = "NEWCOMER, CELL, MINISTRY, INTERCESSION, TEAM 중 하나", example = "CELL", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull UnitType unitType,
        @Schema(description = "조직 이름(최대 100자)", example = "은혜 셀", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 100) String name,
        @Schema(description = "CELL일 때 S/A/B/C 필수, 그 외 유형은 null", example = "S", nullable = true)
        CellCategory cellCategory,
        @Schema(description = "조직 설명", example = "함께 예배하고 기도하는 조직")
        String description
) { }
