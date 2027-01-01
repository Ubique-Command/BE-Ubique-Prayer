package com.ubique.prayer.communityunit.dto;

import com.ubique.prayer.communityunit.domain.CellCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "활성 셀 등록 요청")
public record CreateActiveCellRequest(
        @Schema(description = "셀 이름(최대 100자)", example = "은혜 셀", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 100) String name,
        @Schema(description = "셀 분류", example = "S", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull CellCategory cellCategory,
        @Schema(description = "셀 설명", example = "함께 예배하고 기도하는 셀")
        String description
) { }
