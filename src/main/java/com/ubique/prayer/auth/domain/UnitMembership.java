package com.ubique.prayer.auth.domain;

import java.time.OffsetDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "unit_memberships")
public class UnitMembership {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "unit_membership_id")
    private Long unitMembershipId;

    @Column(name = "unit_id", nullable = false)
    private Long unitId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "joined_at", nullable = false, updatable = false)
    private OffsetDateTime joinedAt;

    @Column(name = "ended_at", nullable = false, updatable = false)
    private OffsetDateTime endedAt;

    protected UnitMembership() { }

    public UnitMembership(Long userId, Long unitId, String membershipType) {
        this.userId = userId;
        this.unitId = unitId;
        this.joinedAt = OffsetDateTime.now();
    }

    public Long getUnitId() { return unitId; }
}
