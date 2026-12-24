package com.example.auth_service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.auth_service.support.AuthIntegrationBase;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** V8 has to protect addresses that were given up before it existed. */
class ReleasedEmailMigrationTest extends AuthIntegrationBase {

    @Test
    void earlierEmailChangesAreReservedUnlessSomebodyAlreadyTookTheAddress() {
        String url = postgres.getJdbcUrl() + (postgres.getJdbcUrl().contains("?") ? "&" : "?") + "currentSchema=before_v8";
        var source = new DriverManagerDataSource(url, postgres.getUsername(), postgres.getPassword());
        var config = Flyway.configure().dataSource(source).schemas("before_v8").baselineOnMigrate(true).baselineVersion("0");
        config.target("7").load().migrate();

        var db = new JdbcTemplate(source);
        for (int id = 1; id <= 3; id++) {
            db.update("INSERT INTO user_auth (id, name, email, password, role, created_at) VALUES (?, 'P', ?, 'x', 'ROLE_USER', now())",
                    id, Map.of(1, "asha.now@example.com", 2, "ravi.now@example.com", 3, "taken@example.com").get(id));
        }
        String audit = "INSERT INTO user_audit (user_id, actor_id, actor_email, action, details) VALUES (?, ?, 'x', ?, ?)";
        db.update(audit, 1, 1, "EMAIL_CHANGED", "Asha.Old@example.com -> asha.now@example.com");
        db.update(audit, 2, 2, "EMAIL_CHANGED", "taken@example.com -> ravi.now@example.com");
        db.update(audit, 2, 2, "PASSWORD_CHANGED", null);

        config.target("latest").load().migrate();

        assertThat(db.queryForList("SELECT email, user_id FROM released_email"))
                .containsExactly(Map.of("email", "asha.old@example.com", "user_id", 1L));
    }
}
