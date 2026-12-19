package com.ubique.prayer.communityunit.dto;

public record AdminCommunityUnitResponse(
        Long unitId,
        String name,
        String cellCategory,
        String unitType,
        String status,
        String description
) { }
