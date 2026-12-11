package br.com.qwerty.portal.shared.db;

import java.sql.Connection;
import java.sql.SQLException;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * No PostgreSQL, confere se a API conecta com uma role que NAO e superusuario nem dona de
 * approvals/audit_log (o dono pode desligar os gatilhos append-only). Com
 * portal.db.require-non-owner=true (padrao em prod), a API nao sobe nessa situacao; senao, so avisa.
 */
@Component
public class DatabaseRoleCheck implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DatabaseRoleCheck.class);

    private final DataSource dataSource;
    private final JdbcTemplate jdbc;
    private final boolean required;

    public DatabaseRoleCheck(DataSource dataSource, JdbcTemplate jdbc,
                             @Value("${portal.db.require-non-owner:false}") boolean required) {
        this.dataSource = dataSource;
        this.jdbc = jdbc;
        this.required = required;
    }

    @Override
    public void run(ApplicationArguments args) throws SQLException {
        try (Connection c = dataSource.getConnection()) {
            if (!"PostgreSQL".equalsIgnoreCase(c.getMetaData().getDatabaseProductName())) {
                return;
            }
        }
        Boolean superuser = jdbc.queryForObject("SELECT rolsuper FROM pg_roles WHERE rolname = current_user",
                Boolean.class);
        Integer owned = jdbc.queryForObject("""
                SELECT COUNT(*) FROM pg_tables
                WHERE schemaname = 'public' AND tablename IN ('approvals', 'audit_log')
                  AND pg_has_role(current_user, tableowner, 'USAGE')
                """, Integer.class);
        boolean unsafe = Boolean.TRUE.equals(superuser) || (owned != null && owned > 0);
        if (!unsafe) {
            log.info("Banco: a API conecta com uma role sem posse das tabelas append-only");
            return;
        }
        String msg = "A API esta conectada ao PostgreSQL como superusuario ou dona de approvals/audit_log: "
                + "os gatilhos append-only podem ser desligados. Use DB_USERNAME com a role da aplicacao "
                + "(veja backend/db/criar-role-da-aplicacao.sql)";
        if (required) {
            throw new IllegalStateException(msg);
        }
        log.warn(msg);
    }
}
