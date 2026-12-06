package com.rfidback.configuration;

import java.util.Arrays;
import java.util.stream.Collectors;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import com.rfidback.entity.Role;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// app_user.role only accepts the roles that existed when Hibernate created it: a native ENUM on H2, a check
// constraint on PostgreSQL. ddl-auto: update never widens either, so a new Role value (CHEF_EQUIPE, spec 019,
// research R2) would fail on insert. This rebuilds the allowed list from Role.values() at every startup; idempotent.
// Remove this class once a migration tool (Flyway/Liquibase) manages the schema.
@Slf4j
@Component
@RequiredArgsConstructor
public class RoleColumnSchemaUpgrade implements ApplicationRunner {

    private static final String CONSTRAINT = "app_user_role_check";

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;

    @Override
    public void run(ApplicationArguments args) {
        String values = Arrays.stream(Role.values())
                .map(role -> "'" + role.name() + "'")
                .collect(Collectors.joining(","));
        String product = jdbcTemplate.execute(
                (ConnectionCallback<String>) connection -> connection.getMetaData().getDatabaseProductName());
        // A failure must stop startup rather than answer 500 when the first Chef d'équipe is created.
        switch (product) {
            case "H2" ->
                jdbcTemplate.execute("ALTER TABLE app_user ALTER COLUMN role SET DATA TYPE ENUM(" + values + ")");
            case "PostgreSQL" -> transactionTemplate.executeWithoutResult(status -> {
                jdbcTemplate.execute("ALTER TABLE app_user DROP CONSTRAINT IF EXISTS " + CONSTRAINT);
                jdbcTemplate.execute(
                        "ALTER TABLE app_user ADD CONSTRAINT " + CONSTRAINT + " CHECK (role IN (" + values + "))");
            });
            default -> {
                log.warn("app_user.role not upgraded: unsupported database {} (spec 019)", product);
                return;
            }
        }
        log.info("app_user.role accepts {} (spec 019)", values);
    }
}
