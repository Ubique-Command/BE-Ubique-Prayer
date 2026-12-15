package com.ubique.prayer;

import java.sql.Connection;
import javax.sql.DataSource;

import jakarta.validation.Validator;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Disabled;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Disabled("skip")
@SpringBootTest(properties = {
	"spring.config.import=",
	"spring.datasource.url=",
	"spring.datasource.username=",
	"spring.datasource.password=",
	"springdoc.api-docs.enabled=true",
	"springdoc.swagger-ui.enabled=true"
})
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
class PrayerApplicationTests {

	@Autowired
	private DataSource dataSource;

	@Autowired
	private PostgreSQLContainer postgres;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private Flyway flyway;

	@Autowired
	private MockMvc mvc;

	@Autowired
	private Validator validator;

	@Test
	void connectsToIsolatedPostgres() throws Exception {
		try (Connection connection = dataSource.getConnection()) {
			assertThat(connection.getMetaData().getURL())
				.contains(":" + postgres.getMappedPort(5432) + "/ubique_prayer_test");
		}
		assertThat(jdbc.queryForObject("SELECT current_database()", String.class))
			.isEqualTo("ubique_prayer_test");
	}

	@Test
	void flywayInitializesTheTestDatabase() throws Exception {
		try (Connection connection = flyway.getConfiguration().getDataSource().getConnection()) {
			assertThat(connection.getCatalog()).isEqualTo("ubique_prayer_test");
		}
		assertThat(jdbc.queryForObject("SELECT to_regclass('public.flyway_schema_history')::text", String.class))
			.isEqualTo("flyway_schema_history");
		assertThat(flyway.validateWithResult().validationSuccessful).isTrue();
	}

	@Test
	void migrationsCreateTheUnifiedBusinessTablesAndPrayerFeatures() {
		assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("3");
		assertThat(jdbc.queryForList("""
			SELECT table_name FROM information_schema.tables
			WHERE table_schema = 'public' AND table_type = 'BASE TABLE'
			AND table_name <> 'flyway_schema_history'
			""", String.class)).containsExactlyInAnyOrder(
			"users", "social_accounts", "roles", "user_roles", "clergy_profiles",
			"community_units", "unit_memberships", "prayer_posts", "prayer_comments",
			"prayer_reactions", "refresh_tokens", "prayer_post_categories", "prayer_hearts", "prayer_updates");
	}

	@Test
	void schemaAllowsMultipleAssistantsButRejectsDuplicateLeadersAndRoleOverlap() throws Exception {
		try (Connection connection = dataSource.getConnection()) {
			connection.setAutoCommit(false);
			try {
				try (var statement = connection.createStatement()) {
					statement.executeUpdate("""
						INSERT INTO community_units(unit_id, unit_type, name, cell_category, status)
						VALUES (-1, 'CELL', 'test cell', 'A', 'ACTIVE')
						""");
					for (int id = -1; id >= -4; id--) {
						statement.executeUpdate("""
							INSERT INTO users(user_id, name, email, birth, base_role_id, status)
							SELECT %d, 'test member', 'member%s@example.com', DATE '2000-01-01', role_id, 'ACTIVE'
							FROM roles WHERE code = 'LAY'
							""".formatted(id, id));
					}
					statement.executeUpdate("""
						INSERT INTO user_roles(user_id, unit_id, role_id)
						SELECT -1, -1, role_id FROM roles WHERE code = 'CELL_LEADER'
						""");
					for (int id = -2; id >= -3; id--) {
						statement.executeUpdate("""
							INSERT INTO user_roles(user_id, unit_id, role_id)
							SELECT %d, -1, role_id FROM roles WHERE code = 'CELL_ASSISTANT'
							""".formatted(id));
					}
				}

				try (var statement = connection.createStatement()) {
					statement.executeUpdate("""
						INSERT INTO prayer_posts(author_id, title, content, visibility, target_unit_id, ends_on)
						VALUES (-1, 'private', 'test', 'PRIVATE', NULL, CURRENT_DATE),
						       (-1, 'members', 'test', 'UNIT_MEMBERS', -1, CURRENT_DATE)
						""");
					statement.executeUpdate("""
						INSERT INTO unit_memberships(unit_id, user_id) VALUES (-1, -1)
						""");
				}
				assertRejected(connection,
					"INSERT INTO unit_memberships(unit_id, user_id) VALUES (-1, -1)", "23505");
				assertRejected(connection, """
					INSERT INTO users(name, email, birth, base_role_id, status)
					SELECT 'duplicate', 'MEMBER-1@EXAMPLE.COM', DATE '2000-01-01', role_id, 'ACTIVE'
					FROM roles WHERE code = 'LAY'
					""", "23505");
				assertRejected(connection, """
					INSERT INTO user_roles(user_id, unit_id, role_id)
					SELECT -4, -1, role_id FROM roles WHERE code = 'CELL_LEADER'
					""", "23505");
				assertRejected(connection, """
					INSERT INTO user_roles(user_id, unit_id, role_id)
					SELECT -1, -1, role_id FROM roles WHERE code = 'CELL_ASSISTANT'
					""", "23505");
				assertRejected(connection, """
					INSERT INTO community_units(unit_type, name, status)
					VALUES ('CELL', 'missing category', 'ACTIVE')
					""", "23514");
				assertRejected(connection, """
					INSERT INTO prayer_posts(author_id, title, content, visibility, ends_on)
					VALUES (-1, 'test', 'test', 'UNIT_MEMBERS', CURRENT_DATE)
					""", "23514");
				assertRejected(connection, """
					INSERT INTO prayer_posts(author_id, title, content, visibility, ends_on)
					VALUES (-1, 'test', 'test', 'INTERCESSION', CURRENT_DATE)
					""", "23514");
				assertRejected(connection, """
					UPDATE users SET base_role_id = (SELECT role_id FROM roles WHERE code = 'CELL_LEADER')
					WHERE user_id = -1
					""", "23514");
			} finally {
				connection.rollback();
			}
		}
	}

	private void assertRejected(Connection connection, String sql, String sqlState) throws Exception {
		var savepoint = connection.setSavepoint();
		try {
			assertThatThrownBy(() -> {
				try (var statement = connection.createStatement()) {
					statement.executeUpdate(sql);
				}
			}).isInstanceOf(java.sql.SQLException.class)
				.satisfies(error -> assertThat(((java.sql.SQLException) error).getSQLState()).isEqualTo(sqlState));
		} finally {
			connection.rollback(savepoint);
			connection.releaseSavepoint(savepoint);
		}
	}

	@Test
	void healthIsAvailableWithoutAuthentication() throws Exception {
		mvc.perform(get("/actuator/health"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("UP"));
	}

	@Test
	void openApiDocumentIsGenerated() throws Exception {
		mvc.perform(get("/v3/api-docs"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.openapi").exists())
			.andExpect(jsonPath("$.info.title").value("Ubique Prayer API"));
	}

	@Test
	void swaggerUiAssetsAreAvailableWithoutAuthentication() throws Exception {
		mvc.perform(get("/swagger-ui/index.html"))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("Swagger UI")));
	}

	@Test
	void anonymousApiRequestsAreRejectedWithoutLoginRedirect() throws Exception {
		mvc.perform(get("/api/private/probe"))
			.andExpect(status().isUnauthorized())
			.andExpect(header().doesNotExist("Location"));
	}

	@Test
	void bootstrapPolicyDoesNotGrantAccessToBusinessApis() throws Exception {
		mvc.perform(get("/api/private/probe").with(user("test-user")))
			.andExpect(status().isForbidden());
	}

	@Test
	void beanValidationAcceptsValidInputAndRejectsInvalidInput() {
		assertThat(validator.validate(new ValidationInput("invalid-email"))).isNotEmpty();
		assertThat(validator.validate(new ValidationInput(""))).isNotEmpty();
		assertThat(validator.validate(new ValidationInput("developer@example.com"))).isEmpty();
	}

	private record ValidationInput(@NotBlank @Email String email) {
	}

}
