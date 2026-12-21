package com.ubique.prayer.communityunit.dto;

import com.ubique.prayer.communityunit.domain.CellCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ModifyCellRequest(
        @NotNull @Positive Long unitId,
        @NotBlank @Size(max = 100) String name,
        @NotNull CellCategory cellCategory,
        String description
) { }