package com.dharti360.api.equipment;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.sql.DriverManager;
import static org.junit.jupiter.api.Assertions.*;

class EquipmentSerialMigrationTest {
    @Test
    void preservesExistingSerialsAndStartsNewEquipmentAfterThem(@TempDir Path directory) throws Exception {
        String url = "jdbc:h2:file:" + directory.resolve("equipment-serial-migration").toAbsolutePath();
        Flyway.configure().dataSource(url, "sa", "").target("7").load().migrate();
        try (var connection = DriverManager.getConnection(url, "sa", "");
             var statement = connection.createStatement()) {
            statement.executeUpdate("INSERT INTO temp_machines (id,type) VALUES ('T1','Tractor'), ('SD1','Seed drill'), ('T2','Tractor')");
            statement.executeUpdate("""
                    INSERT INTO operator_equipment (serial_id,machine_id,condition_status,created_at,updated_at)
                    VALUES (42,'T1','GOOD',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)
                    """);
        }
        Flyway.configure().dataSource(url, "sa", "").load().migrate();
        try (var connection = DriverManager.getConnection(url, "sa", "");
             var statement = connection.createStatement()) {
            try (var row = statement.executeQuery("SELECT serial_id FROM operator_equipment WHERE machine_id='T1'")) {
                assertTrue(row.next());
                assertEquals(42, row.getLong(1));
            }
            try (var row = statement.executeQuery("SELECT serial_id FROM non_operator_equipment WHERE machine_id='SD1'")) {
                assertTrue(row.next());
                assertEquals(43, row.getLong(1));
            }
            statement.executeUpdate("""
                    INSERT INTO operator_equipment (machine_id,condition_status,created_at,updated_at)
                    VALUES ('T2','UNKNOWN',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)
                    """);
            try (var row = statement.executeQuery("SELECT serial_id FROM operator_equipment WHERE machine_id='T2'")) {
                assertTrue(row.next());
                assertEquals(44, row.getLong(1));
            }
        }
    }
}
