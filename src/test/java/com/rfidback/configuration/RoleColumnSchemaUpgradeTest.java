package com.rfidback.configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

/** The startup fix that lets app_user.role hold every Role value (spec 019, research R2). */
class RoleColumnSchemaUpgradeTest {

    @Test
    void widensTheRoleColumn_keepsRowsAndNotNull_andCanRunAgain() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:role-upgrade-" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1");
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        // The column as ddl-auto created it on H2 before spec 019.
        jdbcTemplate.execute(
                "create table app_user (id uuid primary key, role enum('ADMINISTRATEUR','OPERATEUR') not null)");
        jdbcTemplate.update("insert into app_user (id, role) values (random_uuid(), 'OPERATEUR')");
        RoleColumnSchemaUpgrade upgrade = new RoleColumnSchemaUpgrade(jdbcTemplate,
                new TransactionTemplate(new DataSourceTransactionManager(dataSource)));

        upgrade.run(null);

        assertThatCode(() -> jdbcTemplate.update(
                "insert into app_user (id, role) values (random_uuid(), 'CHEF_EQUIPE')")).doesNotThrowAnyException();
        assertThat(jdbcTemplate.queryForObject("select count(*) from app_user where role = 'OPERATEUR'", Integer.class))
                .isEqualTo(1);
        assertThatThrownBy(() -> jdbcTemplate.update("insert into app_user (id, role) values (random_uuid(), null)"))
                .isInstanceOf(DataAccessException.class);
        assertThatCode(() -> upgrade.run(null)).doesNotThrowAnyException();
    }
}
