package com.ubique.prayer.communityunit.dto;

import com.ubique.prayer.communityunit.domain.CellCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "활성 셀 수정 요청")
public record ModifyCellRequest(
        @Schema(description = "수정할 셀 ID", example = "10", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Positive Long unitId,
        @Schema(description = "셀 이름(최대 100자)", example = "은혜 셀", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 100) String name,
        @Schema(description = "셀 분류", example = "A", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull CellCategory cellCategory,
        @Schema(description = "셀 설명", example = "함께 예배하고 기도하는 셀")
        String description
) { }
