package com.ubique.prayer.auth.repository;

import java.util.List;

import com.ubique.prayer.auth.domain.UserRoleRosterRecord;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class UserRoleRosterRepository {
    private static final String FIND_BY_USER_NAME_AND_SUFFIX_AND_UNIT_ID = """
            SELECT unit_id, code
              FROM public.user_roles_roster
             WHERE user_name = ? 
               AND user_name_suffix IS NOT DISTINCT FROM ?
               AND unit_id = ?
             ORDER BY unit_id, code
            """;

    private final JdbcTemplate jdbcTemplate;

    public UserRoleRosterRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<UserRoleRosterRecord> findByUserNameAndSuffixAndUnitId(String userName
                                                                     , String userNameSuffix
                                                                     , Long UnitId ) {
        return jdbcTemplate.query(FIND_BY_USER_NAME_AND_SUFFIX_AND_UNIT_ID,
                (resultSet, rowNumber) -> new UserRoleRosterRecord(
                        resultSet.getLong("unit_id"),
                        resultSet.getString("code")
                )
              , userName
              , userNameSuffix
              , UnitId);
    }
}
