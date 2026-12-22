package com.ubique.prayer.auth.repository;

import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class UnitMembershipRosterRepository {
    private static final String FIND_UNIT_IDS = """
            SELECT unit_id
            FROM public.unit_memberships_roster
            WHERE user_name = ? AND user_name_suffix IS NOT DISTINCT FROM ?
            ORDER BY unit_id
            """;

    private final JdbcTemplate jdbcTemplate;

    public UnitMembershipRosterRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<Long> findUnitIds(String userName, String userNameSuffix) {
        return jdbcTemplate.query(FIND_UNIT_IDS,
                (resultSet, rowNumber) -> resultSet.getLong("unit_id"),
                userName,
                userNameSuffix);
    }
}
