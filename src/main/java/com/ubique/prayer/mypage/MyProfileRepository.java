package com.ubique.prayer.mypage;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Repository;

@Repository
class MyProfileRepository {
    private static final String FIND_PROFILE = """
            SELECT account.name AS user_name, base.code AS base_role,
                   unit.unit_id, unit.name AS unit_name, unit.unit_type,
                   ARRAY(
                       SELECT role.code
                       FROM user_roles assignment
                       JOIN roles role ON role.role_id = assignment.role_id
                       WHERE assignment.user_id = account.user_id
                         AND assignment.unit_id = unit.unit_id
                         AND assignment.ended_at IS NULL
                         AND assignment.assigned_at <= CURRENT_TIMESTAMP
                       ORDER BY role.code
                   ) AS role_codes
            FROM users account
            JOIN roles base ON base.role_id = account.base_role_id
            LEFT JOIN (
                SELECT membership.user_id, community.unit_id, community.name, community.unit_type,
                       membership.joined_at
                FROM unit_memberships membership
                JOIN community_units community ON community.unit_id = membership.unit_id
                WHERE membership.user_id = :userId
                  AND membership.ended_at IS NULL
                  AND membership.joined_at <= CURRENT_TIMESTAMP
                  AND community.status = 'ACTIVE'
            ) unit ON unit.user_id = account.user_id
            WHERE account.user_id = :userId AND account.status = 'ACTIVE' AND account.deleted_at IS NULL
            ORDER BY CASE WHEN unit.unit_type IN ('NEWCOMER', 'CELL') THEN 0 ELSE 1 END,
                     unit.joined_at, unit.unit_id
            """;

    @PersistenceContext
    private EntityManager entityManager;

    Optional<MyProfile> findActiveProfile(long userId) {
        List<?> rows = entityManager.createNativeQuery(FIND_PROFILE)
                .setParameter("userId", userId)
                .getResultList();
        if (rows.isEmpty()) {
            return Optional.empty();
        }

        var members = new ArrayList<MyProfile.Membership>();
        for (Object result : rows) {
            var row = (Object[]) result;
            if (row[2] != null) {
                members.add(new MyProfile.Membership(row[2].toString(), (String) row[3],
                        (String) row[4], List.of((String[]) row[5])));
            }
        }

        var first = (Object[]) rows.getFirst();
        return Optional.of(new MyProfile((String) first[0], (String) first[1], List.copyOf(members)));
    }
}
