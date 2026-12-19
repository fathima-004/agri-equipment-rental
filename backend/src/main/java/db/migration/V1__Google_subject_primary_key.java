package db.migration;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Locale;

public class V1__Google_subject_primary_key extends BaseJavaMigration {
    @Override
    public void migrate(Context context) throws SQLException {
        var connection = context.getConnection();
        execute(connection, """
                CREATE TABLE IF NOT EXISTS account_invitations (
                    email VARCHAR(254) PRIMARY KEY,
                    id UUID NOT NULL UNIQUE,
                    name VARCHAR(100) NOT NULL,
                    role VARCHAR(255) NOT NULL CHECK (role IN ('FARMER','SARPANCH','OPERATOR','STAFF','ADMIN'))
                )
                """);

        String tableName = findAccountTable(connection);
        if (tableName == null) {
            execute(connection, """
                    CREATE TABLE user_accounts (
                        google_subject VARCHAR(255) PRIMARY KEY,
                        id UUID NOT NULL UNIQUE,
                        name VARCHAR(100) NOT NULL,
                        email VARCHAR(254) NOT NULL UNIQUE,
                        role VARCHAR(255) NOT NULL CHECK (role IN ('FARMER','SARPANCH','OPERATOR','STAFF','ADMIN'))
                    )
                    """);
            return;
        }

        String oldKey;
        try (var keys = connection.getMetaData().getPrimaryKeys(null, connection.getSchema(), tableName)) {
            if (!keys.next()) throw new SQLException("Existing user_accounts table has no primary key");
            if (!"id".equalsIgnoreCase(keys.getString("COLUMN_NAME"))) {
                throw new SQLException("Unexpected previous user_accounts primary key");
            }
            oldKey = keys.getString("PK_NAME");
        }

        // Preserve unclaimed invitations and the public UUIDs before making Google identities mandatory.
        execute(connection, """
                INSERT INTO account_invitations (email, id, name, role)
                SELECT email, id, name, CAST(role AS VARCHAR(255))
                FROM user_accounts WHERE google_subject IS NULL
                """);
        execute(connection, "DELETE FROM user_accounts WHERE google_subject IS NULL");
        boolean h2 = connection.getMetaData().getDatabaseProductName().toLowerCase(Locale.ROOT).contains("h2");
        execute(connection, "ALTER TABLE user_accounts ALTER COLUMN google_subject SET NOT NULL");
        if (h2) {
            execute(connection, "ALTER TABLE user_accounts DROP PRIMARY KEY");
        } else {
            execute(connection, "ALTER TABLE user_accounts DROP CONSTRAINT " + quoteIdentifier(oldKey));
        }
        execute(connection, "ALTER TABLE user_accounts ADD CONSTRAINT pk_user_accounts_google_subject PRIMARY KEY (google_subject)");
        execute(connection, "ALTER TABLE user_accounts ADD CONSTRAINT uq_user_accounts_public_id UNIQUE (id)");
        if (h2) {
            execute(connection, "ALTER TABLE user_accounts ALTER COLUMN role SET DATA TYPE VARCHAR(255)");
        }        execute(connection, "ALTER TABLE user_accounts DROP COLUMN IF EXISTS password_hash");
    }

    private String findAccountTable(Connection connection) throws SQLException {
        try (var tables = connection.getMetaData().getTables(null, connection.getSchema(), null, null)) {
            while (tables.next()) {
                String name = tables.getString("TABLE_NAME");
                if ("user_accounts".equalsIgnoreCase(name)) return name;
            }
            return null;
        }
    }

    private String quoteIdentifier(String value) {
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    private void execute(Connection connection, String sql) throws SQLException {
        try (var statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }
}
