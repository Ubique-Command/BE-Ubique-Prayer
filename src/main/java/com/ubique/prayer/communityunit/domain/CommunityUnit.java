package com.ubique.prayer.communityunit.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "community_units")
public class CommunityUnit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "unit_id")
    private Long unitId;

    @Enumerated(EnumType.STRING)
    @Column(name = "unit_type", nullable = false, length = 30)
    private UnitType unitType;

    @Column(name = "name", nullable = false, length = 100)
    private String unitName;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "cell_category", length = 1)
    private CellCategory unitCategory;

    @Column(name = "description", columnDefinition = "text")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private UnitStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    protected CommunityUnit() {
    }

    public static CommunityUnit createActiveCell(
            String name,
            CellCategory category,
            String description
    ) {
        return createActive(UnitType.CELL, name, category, description);
    }

    public static CommunityUnit createActive(
            UnitType type,
            String name,
            CellCategory category,
            String description
    ) {
        if (type == UnitType.CELL && category == null) {
            throw new IllegalArgumentException("Cell category is required for cells");
        }
        if (type != UnitType.CELL && category != null) {
            throw new IllegalArgumentException("Cell category is only allowed for cells");
        }
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        CommunityUnit unit = new CommunityUnit();
        unit.unitType = type;
        unit.unitName = name.trim();
        unit.unitCategory = category;
        unit.description = normalizeDescription(description);
        unit.status = UnitStatus.ACTIVE;
        unit.createdAt = now;
        unit.updatedAt = now;
        return unit;
    }

    public void modifyCell(String name, CellCategory category, String description) {
        if (unitType != UnitType.CELL || status != UnitStatus.ACTIVE) {
            throw new IllegalStateException("Only active cells can be modified");
        }
        unitName = name.trim();
        unitCategory = category;
        this.description = normalizeDescription(description);
        updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public void deactivateCell() {
        if (unitType != UnitType.CELL) {
            throw new IllegalStateException("Only cells can be deactivated");
        }
        status = UnitStatus.INACTIVE;
        updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    private static String normalizeDescription(String description) {
        return description == null || description.isBlank() ? null : description.trim();
    }

    public Long getUnitId() {
        return unitId;
    }

    public UnitType getUnitType() {
        return unitType;
    }

    public UnitStatus getStatus() {
        return status;
    }

    public String getUnitName() {
        return unitName;
    }

    public String getUnitCategory() {
        return unitCategory == null ? null : unitCategory.name();
    }

    public String getDescription() { return description; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
}
