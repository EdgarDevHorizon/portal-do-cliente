package br.com.qwerty.portal.support;

import java.sql.Connection;
import java.sql.SQLException;

import org.h2.api.Trigger;

/** Gatilho H2 usado apenas nos testes para reproduzir o bloqueio append-only do PostgreSQL. */
public class H2AppendOnlyTrigger implements Trigger {

    private String tableName;

    @Override
    public void init(Connection conn, String schemaName, String triggerName, String tableName,
                     boolean before, int type) {
        this.tableName = tableName;
    }

    @Override
    public void fire(Connection conn, Object[] oldRow, Object[] newRow) throws SQLException {
        throw new SQLException("A tabela " + tableName + " e append-only", "42501");
    }
}
