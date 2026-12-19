package com.dharti360.api.admin.service;

import com.dharti360.api.admin.view.AdminViews.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;

/**
 * Read-only views for the admin: orders, transactions and every major table, each with filters that combine.
 * Only SELECT statements are built here; every value is a bound parameter and every column name comes from a whitelist.
 * There is deliberately no update or delete path: placed orders and payments cannot be removed or edited.
 */
@Service
public class AdminData {
    public static final int MAX_LIMIT = 500;

    private enum Mode { EQ, LIKE, FROM, TO }
    private record Filter(String column, Mode mode) {}

    /** label, group, hidden columns. The tables an admin can browse; nothing else is reachable. */
    private static final Map<String, String[]> TABLES = new LinkedHashMap<>();
    static {
        TABLES.put("user_accounts", new String[]{"Accounts", "People", "google_subject"});
        TABLES.put("account_invitations", new String[]{"Invitations", "People", ""});
        TABLES.put("farmers", new String[]{"Farmer profiles", "People", ""});
        TABLES.put("operators", new String[]{"Operator profiles", "People", ""});
        TABLES.put("sarpanches", new String[]{"Sarpanch profiles", "People", ""});
        TABLES.put("farmer_directory", new String[]{"Farmer register", "People", ""});
        TABLES.put("sarpanch_group_members", new String[]{"Sarpanch groups", "People", ""});
        TABLES.put("group_bookings", new String[]{"Group bookings", "Orders and money", ""});
        TABLES.put("equipment_types", new String[]{"Equipment catalogue", "Fleet", ""});
        TABLES.put("temp_machines", new String[]{"Fleet units", "Fleet", ""});
        TABLES.put("operator_equipment", new String[]{"Vehicle details", "Fleet", ""});
        TABLES.put("non_operator_equipment", new String[]{"Tool details", "Fleet", ""});
        TABLES.put("staff_maintenance", new String[]{"Maintenance", "Fleet", ""});
        TABLES.put("temp_bookings", new String[]{"Bookings", "Rentals", ""});
        TABLES.put("rental_orders", new String[]{"Orders", "Rentals", ""});
        TABLES.put("order_events", new String[]{"Order history", "Rentals", ""});
        TABLES.put("active_equipment", new String[]{"Active equipment", "Rentals", ""});
        TABLES.put("equipment_history", new String[]{"Item history", "Rentals", ""});
        TABLES.put("payments", new String[]{"Payments", "Money", "idempotency_key,version"});
        TABLES.put("payment_events", new String[]{"Provider events", "Money", ""});
        TABLES.put("operator_jobs", new String[]{"Operator jobs", "Operators", ""});
        TABLES.put("operator_leaves", new String[]{"Operator leave", "Operators", ""});
        TABLES.put("operator_vehicle_complaints", new String[]{"Vehicle reports", "Operators", ""});
        TABLES.put("call_complaints", new String[]{"Complaints", "Support", ""});
        TABLES.put("call_callbacks", new String[]{"Call-backs", "Support", ""});
        TABLES.put("video_inspections", new String[]{"Inspection videos", "Support", "stored_file"});
        TABLES.put("sms_outbox", new String[]{"SMS sent", "Support", ""});
        TABLES.put("admin_actions", new String[]{"Admin log", "Admin", ""});
    }

    private static final String ORDERS = """
            SELECT o.id AS order_id, o.created_at, o.rental_day, o.farmer_id, f.name AS farmer_name, f.village,
                   m.type AS machine_type, o.machine_id, o.plan, o.channel, o.status, o.total_paise,
                   COALESCE((SELECT SUM(p.amount_paise) FROM payments p WHERE p.order_id = o.id AND p.status = 'SUCCEEDED'), 0) AS paid_paise
            FROM rental_orders o JOIN farmer_directory f ON f.id = o.farmer_id JOIN temp_machines m ON m.id = o.machine_id""";
    private static final Map<String, Filter> ORDER_FILTERS = Map.of(
            "farmer", new Filter("farmer_name", Mode.LIKE), "farmerId", new Filter("farmer_id", Mode.EQ),
            "village", new Filter("village", Mode.LIKE), "type", new Filter("machine_type", Mode.EQ),
            "machine", new Filter("machine_id", Mode.EQ), "status", new Filter("status", Mode.EQ),
            "plan", new Filter("plan", Mode.EQ), "channel", new Filter("channel", Mode.EQ),
            "from", new Filter("rental_day", Mode.FROM), "to", new Filter("rental_day", Mode.TO));

    private static final String PAYMENTS = """
            SELECT p.id AS payment_id, p.created_at, p.paid_at, p.due_date, CAST(COALESCE(p.paid_at, p.created_at) AS DATE) AS on_day,
                   p.order_id, o.farmer_id, f.name AS farmer_name, m.type AS machine_type, o.machine_id, o.rental_day,
                   p.instalment_no, p.instalments, p.amount_paise, p.currency, p.status, p.provider, p.method,
                   p.provider_payment_id, p.reference
            FROM payments p JOIN rental_orders o ON o.id = p.order_id JOIN farmer_directory f ON f.id = o.farmer_id
            JOIN temp_machines m ON m.id = o.machine_id""";
    private static final Map<String, Filter> PAYMENT_FILTERS = Map.ofEntries(
            Map.entry("farmer", new Filter("farmer_name", Mode.LIKE)), Map.entry("farmerId", new Filter("farmer_id", Mode.EQ)),
            Map.entry("type", new Filter("machine_type", Mode.EQ)), Map.entry("machine", new Filter("machine_id", Mode.EQ)),
            Map.entry("status", new Filter("status", Mode.EQ)), Map.entry("provider", new Filter("provider", Mode.EQ)),
            Map.entry("method", new Filter("method", Mode.EQ)), Map.entry("order", new Filter("order_id", Mode.EQ)),
            Map.entry("from", new Filter("on_day", Mode.FROM)), Map.entry("to", new Filter("on_day", Mode.TO)));

    private final JdbcTemplate jdbc;

    public AdminData(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Page orders(Map<String, String> params) {
        Page page = run(ORDERS, ORDER_FILTERS, params, "created_at DESC, order_id DESC");
        Map<String, Object> sum = aggregate(ORDERS, ORDER_FILTERS, params,
                "COUNT(*) AS orders, COALESCE(SUM(total_paise), 0) AS value_paise, COALESCE(SUM(paid_paise), 0) AS paid_paise");
        return new Page(page.columns(), page.rows(), page.total(), sum);
    }

    public Page payments(Map<String, String> params) {
        Page page = run(PAYMENTS, PAYMENT_FILTERS, params, "on_day DESC, created_at DESC");
        Map<String, Object> sum = aggregate(PAYMENTS, PAYMENT_FILTERS, params, """
                COUNT(*) AS payments,
                COALESCE(SUM(CASE WHEN status = 'SUCCEEDED' THEN amount_paise ELSE 0 END), 0) AS collected_paise,
                COALESCE(SUM(CASE WHEN status IN ('SCHEDULED', 'PENDING') THEN amount_paise ELSE 0 END), 0) AS due_paise""");
        return new Page(page.columns(), page.rows(), page.total(), sum);
    }

    public List<TableInfo> tables() {
        List<TableInfo> out = new ArrayList<>();
        TABLES.forEach((name, meta) -> out.add(new TableInfo(name, meta[0], meta[1], columns(name))));
        return out;
    }

    /** Any whitelisted table; every visible column can be filtered (contains, case-insensitive). */
    public Page table(String name, Map<String, String> params) {
        if (!TABLES.containsKey(name)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown table.");
        List<String> cols = columns(name);
        Map<String, Filter> filters = new HashMap<>();
        for (String c : cols) filters.put(c, new Filter(c, Mode.LIKE));
        String select = "SELECT " + String.join(", ", cols) + " FROM " + name;
        return run(select, filters, params, cols.get(0) + " DESC");
    }

    private List<String> columns(String table) {
        Set<String> hidden = new HashSet<>(Arrays.asList(TABLES.get(table)[2].split(",")));
        return jdbc.query("SELECT * FROM " + table + " WHERE 1 = 0", rs -> {
            var meta = rs.getMetaData();
            List<String> names = new ArrayList<>();
            for (int i = 1; i <= meta.getColumnCount(); i++) {
                String c = meta.getColumnLabel(i).toLowerCase(Locale.ROOT);
                if (!hidden.contains(c)) names.add(c);
            }
            return names;
        });
    }

    private Page run(String base, Map<String, Filter> allowed, Map<String, String> params, String orderBy) {
        List<Object> args = new ArrayList<>();
        String where = where(allowed, params, args);
        int limit = Math.max(1, Math.min(MAX_LIMIT, intParam(params, "limit", 100)));
        int offset = Math.max(0, intParam(params, "offset", 0));
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM (" + base + ") q" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(limit);
        pageArgs.add(offset);
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM (" + base + ") q" + where + " ORDER BY " + orderBy
                + " LIMIT ? OFFSET ?", pageArgs.toArray()).stream().map(AdminData::lower).toList();
        List<String> columns = jdbc.query("SELECT * FROM (" + base + ") q WHERE 1 = 0", rs -> {
            List<String> names = new ArrayList<>();
            for (int i = 1; i <= rs.getMetaData().getColumnCount(); i++) names.add(rs.getMetaData().getColumnLabel(i).toLowerCase(Locale.ROOT));
            return names;
        });
        return new Page(columns, rows, total == null ? 0 : total, Map.of());
    }

    private Map<String, Object> aggregate(String base, Map<String, Filter> allowed, Map<String, String> params, String select) {
        List<Object> args = new ArrayList<>();
        String where = where(allowed, params, args);
        return lower(jdbc.queryForMap("SELECT " + select + " FROM (" + base + ") q" + where, args.toArray()));
    }

    private static String where(Map<String, Filter> allowed, Map<String, String> params, List<Object> args) {
        List<String> parts = new ArrayList<>();
        for (var e : params.entrySet()) {
            Filter f = allowed.get(e.getKey());
            String value = e.getValue() == null ? "" : e.getValue().strip();
            if (f == null || value.isEmpty()) continue;
            if (value.length() > 100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Filter value too long.");
            switch (f.mode()) {
                case EQ -> { parts.add("LOWER(CAST(" + f.column() + " AS VARCHAR(400))) = ?"); args.add(value.toLowerCase(Locale.ROOT)); }
                case LIKE -> { parts.add("LOWER(CAST(" + f.column() + " AS VARCHAR(400))) LIKE ?"); args.add("%" + escape(value.toLowerCase(Locale.ROOT)) + "%"); }
                case FROM -> { parts.add(f.column() + " >= ?"); args.add(day(value)); }
                case TO -> { parts.add(f.column() + " <= ?"); args.add(day(value)); }
            }
        }
        return parts.isEmpty() ? "" : " WHERE " + String.join(" AND ", parts);
    }

    private static String escape(String s) { return s.replace("\\", "").replace("%", "").replace("_", ""); }

    private static LocalDate day(String s) {
        try { return LocalDate.parse(s); } catch (DateTimeParseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Dates look like 2026-12-20.");
        }
    }

    private static int intParam(Map<String, String> p, String key, int fallback) {
        try { return p.containsKey(key) ? Integer.parseInt(p.get(key)) : fallback; } catch (NumberFormatException e) { return fallback; }
    }

    private static Map<String, Object> lower(Map<String, Object> row) {
        Map<String, Object> out = new LinkedHashMap<>();
        row.forEach((k, v) -> out.put(k.toLowerCase(Locale.ROOT), v));
        return out;
    }
}
