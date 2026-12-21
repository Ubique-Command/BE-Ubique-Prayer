package com.ubique.prayer.auth.repository;

import java.util.List;

import com.ubique.prayer.auth.domain.UserRosterRecord;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class UserRosterRepository {
    private static final String FIND_BY_USER_NAME = """
            SELECT user_name, user_name_suffix, phone_number, birth, gender
            FROM public.users_roster
            WHERE user_name = ?
            """;
    private final JdbcTemplate jdbcTemplate;

    public UserRosterRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<UserRosterRecord> findAllByUserName(String userName) {
        return jdbcTemplate.query(FIND_BY_USER_NAME, (resultSet, rowNumber) ->
                new UserRosterRecord(
                        resultSet.getString("user_name"),
                        resultSet.getString("user_name_suffix"),
                        resultSet.getString("phone_number"),
                        resultSet.getObject("birth", java.time.LocalDate.class),
                        resultSet.getString("gender")
                ), userName);
    }

}
