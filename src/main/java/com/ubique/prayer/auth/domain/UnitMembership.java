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

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "unit_id", nullable = false)
    private Long unitId;

    @Column(name = "membership_type", nullable = false, length = 20)
    private String membershipType;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected UnitMembership() { }

    public UnitMembership(Long userId, Long unitId, String membershipType) {
        this.userId = userId;
        this.unitId = unitId;
        this.membershipType = membershipType;
        this.status = "ACTIVE";
        this.createdAt = OffsetDateTime.now();
    }
}
