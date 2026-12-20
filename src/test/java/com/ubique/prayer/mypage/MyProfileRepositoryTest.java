package com.ubique.prayer.mypage;

import java.sql.SQLException;
import java.util.List;

import org.flywaydb.core.Flyway;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;

class MyProfileRepositoryTest {
    @Test
    void readsActiveMembershipsAndRolesThroughHibernate() throws SQLException {
        try (var postgres = new PostgreSQLContainer("postgres:18.6-bookworm")) {
            postgres.start();
            Flyway.configure()
                    .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                    .load().migrate();
            seedProfiles(postgres);

            try (var factory = new Configuration()
                    .setProperty("hibernate.connection.url", postgres.getJdbcUrl())
                    .setProperty("hibernate.connection.username", postgres.getUsername())
                    .setProperty("hibernate.connection.password", postgres.getPassword())
                    .buildSessionFactory();
                 var session = factory.openSession()) {
                var repository = new MyProfileRepository();
                ReflectionTestUtils.setField(repository, "entityManager", session);

                assertThat(repository.findActiveProfile(101L)).contains(new MyProfile("Member", "LAY", List.of(
                        new MyProfile.Membership("201", "Cell A", "CELL", List.of("CELL_ASSISTANT")),
                        new MyProfile.Membership("202", "Team A", "MINISTRY", List.of())
                )));
                assertThat(repository.findActiveProfile(102L))
                        .contains(new MyProfile("Clergy", "CLERGY", List.of()));
                assertThat(repository.findActiveProfile(103L)).isEmpty();
            }
        }
    }

    private void seedProfiles(PostgreSQLContainer postgres) throws SQLException {
        try (var connection = postgres.createConnection("");
             var columns = connection.getMetaData().getColumns(null, "public", "users", "phone_number");
             var statement = connection.createStatement()) {
            // Flyway V4 requires a phone number. The main branch still uses V1–V3.
            boolean hasPhoneNumber = columns.next();
            statement.execute("""
                    INSERT INTO users(user_id, name, email, birth, base_role_id, status%s)
                    SELECT sample.id, sample.name, sample.email, DATE '2000-01-01', roles.role_id, sample.status%s
                    FROM (VALUES
                        (101, 'Member', 'member@example.test', 'LAY', 'ACTIVE'),
                        (102, 'Clergy', 'clergy@example.test', 'CLERGY', 'ACTIVE'),
                        (103, 'Inactive', 'inactive@example.test', 'LAY', 'INACTIVE')
                    ) sample(id, name, email, role, status)
                    JOIN roles ON roles.code = sample.role;

                    INSERT INTO community_units(unit_id, unit_type, name, cell_category, status) VALUES
                    (201, 'CELL', 'Cell A', 'A', 'ACTIVE'),
                    (202, 'MINISTRY', 'Team A', NULL, 'ACTIVE'),
                    (203, 'MINISTRY', 'Ended team', NULL, 'ACTIVE'),
                    (204, 'MINISTRY', 'Inactive team', NULL, 'INACTIVE');
                    INSERT INTO unit_memberships(user_id, unit_id, joined_at, ended_at) VALUES
                    (101, 201, '2020-01-01', NULL), (101, 202, '2020-01-01', NULL),
                    (101, 203, '2020-01-01', '2021-01-01'), (101, 204, '2020-01-01', NULL);

                    INSERT INTO user_roles(user_id, unit_id, role_id, assigned_at, ended_at)
                    SELECT 101, 201, role_id, '2020-01-01', NULL FROM roles WHERE code = 'CELL_ASSISTANT';
                    INSERT INTO user_roles(user_id, unit_id, role_id, assigned_at, ended_at)
                    SELECT 101, 202, role_id, '2020-01-01', '2021-01-01'
                    FROM roles WHERE code = 'MINISTRY_LEADER';
                    """.formatted(hasPhoneNumber ? ", phone_number" : "",
                            hasPhoneNumber ? ", CONCAT('01000000', sample.id::text)" : ""));
        }
    }
}
