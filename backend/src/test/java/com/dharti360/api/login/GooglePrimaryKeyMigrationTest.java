package com.dharti360.api.login;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import java.sql.DriverManager;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class GooglePrimaryKeyMigrationTest {
    @Test
    void migratesLegacyAccountsWithoutLosingRegisteredFarmersOrInvitations() throws Exception {
        String url = "jdbc:h2:mem:legacy-migration;DB_CLOSE_DELAY=-1";
        UUID farmerId = UUID.randomUUID();
        UUID staffId = UUID.randomUUID();
        try (var connection = DriverManager.getConnection(url, "sa", "");
             var statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE user_accounts (
                        id UUID PRIMARY KEY, name VARCHAR(100) NOT NULL,
                        email VARCHAR(254) NOT NULL UNIQUE, google_subject VARCHAR(255) UNIQUE,
                        role ENUM('FARMER','SARPANCH','OPERATOR','STAFF','ADMIN') NOT NULL,
                        password_hash VARCHAR(255)
                    )
                    """);
            try (var insert = connection.prepareStatement("INSERT INTO user_accounts (id,name,email,google_subject,role) VALUES (?,?,?,?,?)")) {
                insert.setObject(1, farmerId);
                insert.setString(2, "Farmer");
                insert.setString(3, "farmer@gmail.com");
                insert.setString(4, "google-farmer");
                insert.setString(5, "FARMER");
                insert.executeUpdate();
                insert.setObject(1, staffId);
                insert.setString(2, "Staff");
                insert.setString(3, "staff@gmail.com");
                insert.setString(4, null);
                insert.setString(5, "STAFF");
                insert.executeUpdate();
            }
        }
        Flyway.configure().dataSource(url, "sa", "").baselineOnMigrate(true).baselineVersion("0").load().migrate();
        try (var connection = DriverManager.getConnection(url, "sa", "");
             var statement = connection.createStatement()) {
            try (var keys = connection.getMetaData().getPrimaryKeys(null, connection.getSchema(), "USER_ACCOUNTS")) {
                assertTrue(keys.next());
                assertEquals("GOOGLE_SUBJECT", keys.getString("COLUMN_NAME"));
                assertFalse(keys.next());
            }
            try (var rows = statement.executeQuery("SELECT id, role FROM user_accounts WHERE google_subject='google-farmer'")) {
                assertTrue(rows.next());
                assertEquals(farmerId, rows.getObject("id", UUID.class));
                assertEquals("FARMER", rows.getString("role"));
                assertFalse(rows.next());
            }
            try (var rows = statement.executeQuery("SELECT id, role FROM account_invitations WHERE email='staff@gmail.com'")) {
                assertTrue(rows.next());
                assertEquals(staffId, rows.getObject("id", UUID.class));
                assertEquals("STAFF", rows.getString("role"));
            }
            try (var rows = statement.executeQuery("SELECT farmer_id, account_id, phone, farm_area_acres FROM farmers")) {
                assertTrue(rows.next());
                assertTrue(rows.getLong("farmer_id") > 0);
                assertEquals(farmerId, rows.getObject("account_id", UUID.class));
                assertNull(rows.getString("phone"));
                assertNull(rows.getBigDecimal("farm_area_acres"));
                assertFalse(rows.next());
            }            try (var rows = statement.executeQuery("SELECT COUNT(*) FROM user_accounts")) {
                assertTrue(rows.next());
                assertEquals(1, rows.getInt(1));
            }
        }
    }
}
