package com.ubique.prayer.communityunit.dto;

import com.ubique.prayer.communityunit.domain.CellCategory;
import com.ubique.prayer.communityunit.domain.UnitType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateCommunityUnitRequest(
        @NotNull UnitType unitType,
        @NotBlank @Size(max = 100) String name,
        CellCategory cellCategory,
        String description
) { }
