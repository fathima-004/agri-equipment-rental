package db.migration;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Locale;

public class V8__equipment_usage_and_non_operator extends BaseJavaMigration {
    @Override
    public void migrate(Context context) throws SQLException {
        Connection connection = context.getConnection();
        long firstSerial;
        try (var query = connection.createStatement(); var result = query.executeQuery(
                "SELECT COALESCE(MAX(serial_id), 0) + 1 FROM operator_equipment")) {
            result.next();
            firstSerial = result.getLong(1);
        }
        execute(connection, "CREATE SEQUENCE equipment_serial_sequence START WITH " + firstSerial + " INCREMENT BY 1");
        execute(connection, "ALTER TABLE operator_equipment ALTER COLUMN serial_id DROP IDENTITY");
        boolean h2 = connection.getMetaData().getDatabaseProductName().toLowerCase(Locale.ROOT).contains("h2");
        String nextSerial = h2 ? "NEXT VALUE FOR equipment_serial_sequence" : "nextval('equipment_serial_sequence')";
        execute(connection, "ALTER TABLE operator_equipment ALTER COLUMN serial_id SET DEFAULT " + nextSerial);
        execute(connection, "ALTER TABLE operator_equipment ADD COLUMN hours_used DECIMAL(12,2) CHECK (hours_used >= 0)");

        // Match the stored equipment type to the inventory unit using a composite foreign key.
        execute(connection, "ALTER TABLE temp_machines ADD CONSTRAINT uq_temp_machine_id_type UNIQUE (id, type)");
        execute(connection, """
                CREATE TABLE non_operator_equipment (
                    serial_id BIGINT DEFAULT %s PRIMARY KEY,
                    machine_id VARCHAR(10) NOT NULL UNIQUE,
                    equipment_type VARCHAR(40) NOT NULL REFERENCES equipment_types(type),
                    equipment_category VARCHAR(20) NOT NULL CHECK (equipment_category IN ('TOOL','ATTACHMENT','OTHER')),
                    manufacturer_serial VARCHAR(80) UNIQUE,
                    manufacturer VARCHAR(100),
                    model VARCHAR(100),
                    manufacture_year INTEGER CHECK (manufacture_year >= 1900),
                    condition_status VARCHAR(20) NOT NULL CHECK (condition_status IN ('UNKNOWN','EXCELLENT','GOOD','FAIR','POOR','UNSAFE')),
                    condition_notes VARCHAR(500),
                    specifications VARCHAR(300),
                    compatibility_notes VARCHAR(200),
                    hours_used DECIMAL(12,2) CHECK (hours_used >= 0),
                    last_service_date DATE,
                    next_service_due_date DATE,
                    last_inspected_at TIMESTAMP(6) WITH TIME ZONE,
                    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
                    updated_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
                    CONSTRAINT non_operator_unit_type FOREIGN KEY (machine_id, equipment_type) REFERENCES temp_machines(id, type),
                    CONSTRAINT non_operator_service_order CHECK (last_service_date IS NULL OR next_service_due_date IS NULL OR next_service_due_date >= last_service_date)
                )
                """.formatted(nextSerial));
        execute(connection, """
                INSERT INTO non_operator_equipment (machine_id, equipment_type, equipment_category, condition_status, created_at, updated_at)
                SELECT m.id, m.type,
                    CASE WHEN m.type IN ('Seed drill', 'Straw reaper') THEN 'ATTACHMENT' ELSE 'OTHER' END,
                    'UNKNOWN', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
                FROM temp_machines m JOIN equipment_types t ON t.type = m.type
                WHERE t.requires_operator = FALSE
                """);
    }

    private void execute(Connection connection, String sql) throws SQLException {
        try (var statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }
}
