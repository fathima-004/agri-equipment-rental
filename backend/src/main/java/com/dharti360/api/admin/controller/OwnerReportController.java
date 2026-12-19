package com.dharti360.api.admin.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import java.sql.Date;
import java.time.LocalDate;
import java.util.*;

/**
 * "The owner, after the wheat is sold": which machines made money, which sat idle, and who still owes us.
 * Income and running cost (diesel) per machine, busy days, and money owed by village, for any period.
 */
@RestController
@RequestMapping("/api/admin/owner")
public class OwnerReportController {
    private final JdbcTemplate db;
    private final long dieselPaisePerLitre;

    public OwnerReportController(JdbcTemplate db, @Value("${dharti.diesel-paise-per-litre:9200}") long dieselPaisePerLitre) {
        this.db = db; this.dieselPaisePerLitre = dieselPaisePerLitre;
    }

    @GetMapping
    public Map<String, Object> report(@RequestParam LocalDate from, @RequestParam LocalDate to) {
        Date f = Date.valueOf(from), t = Date.valueOf(to), tEnd = Date.valueOf(to.plusDays(1));
        List<Map<String, Object>> machines = lower(db.queryForList("""
                SELECT m.id AS machine_id, m.type,
                  COALESCE((SELECT SUM(o.total_paise) FROM rental_orders o WHERE o.machine_id = m.id AND o.status <> 'CANCELLED'
                            AND o.rental_day BETWEEN ? AND ?), 0) AS orders_paise,
                  COALESCE((SELECT SUM(j.bill_paise) FROM operator_jobs j WHERE j.machine_id = m.id AND j.farmer_confirmed_at IS NOT NULL
                            AND j.work_day BETWEEN ? AND ?), 0) AS job_bills_paise,
                  COALESCE((SELECT SUM(COALESCE(h.late_paise, 0) + COALESCE(h.damage_paise, 0)) FROM equipment_history h WHERE h.machine_id = m.id
                            AND h.returned_at >= ? AND h.returned_at < ?), 0) AS late_damage_paise,
                  COALESCE((SELECT SUM(j.diesel_litres) FROM operator_jobs j WHERE j.machine_id = m.id AND j.work_day BETWEEN ? AND ?), 0) AS diesel_litres,
                  (SELECT COUNT(DISTINCT b.booking_day) FROM temp_bookings b WHERE b.machine_id = m.id AND b.status <> 'CANCELLED'
                            AND b.booking_day BETWEEN ? AND ?) AS busy_days,
                  COALESCE((SELECT SUM(s.cost_paise) FROM staff_maintenance s WHERE s.machine_id = m.id
                            AND s.done_at >= ? AND s.done_at < ?), 0) AS maintenance_paise,
                  COALESCE((SELECT SUM(j.pay_paise) FROM operator_jobs j WHERE j.machine_id = m.id AND j.status = 'DONE'
                            AND j.work_day BETWEEN ? AND ?), 0) AS operator_pay_paise,
                  (SELECT e.engine_hours FROM operator_equipment e WHERE e.machine_id = m.id) AS engine_hours
                FROM temp_machines m ORDER BY m.type, m.id""", f, t, f, t, f, tEnd, f, t, f, t, f, tEnd, f, t));
        long days = Math.max(1, to.toEpochDay() - from.toEpochDay() + 1);
        for (Map<String, Object> m : machines) {
            long income = n(m.get("orders_paise")) + n(m.get("job_bills_paise")) + n(m.get("late_damage_paise"));
            long cost = Math.round(((Number) m.get("diesel_litres")).doubleValue() * dieselPaisePerLitre);
            m.put("income_paise", income);
            m.put("diesel_cost_paise", cost);
            m.put("net_paise", income - cost - n(m.get("maintenance_paise")) - n(m.get("operator_pay_paise")));
            m.put("busy_percent", Math.round(n(m.get("busy_days")) * 1000.0 / days) / 10.0);
        }
        List<Map<String, Object>> owed = lower(db.queryForList("""
                SELECT village, SUM(paise) AS owed_paise, COUNT(DISTINCT farmer_id) AS farmers FROM (
                  SELECT COALESCE(d.village, 'Unknown') AS village, o.farmer_id, p.amount_paise AS paise
                  FROM payments p JOIN rental_orders o ON o.id = p.order_id LEFT JOIN farmer_directory d ON d.id = o.farmer_id
                  WHERE p.status IN ('SCHEDULED', 'PENDING')
                  UNION ALL
                  SELECT COALESCE(d.village, 'Unknown'), h.farmer_id, h.due_paise
                  FROM equipment_history h LEFT JOIN farmer_directory d ON d.id = h.farmer_id WHERE h.due_paise > 0
                ) x GROUP BY village ORDER BY owed_paise DESC"""));
        List<Map<String, Object>> sms = lower(db.queryForList("SELECT reason, status, COUNT(*) AS messages FROM sms_outbox "
                + "WHERE created_at >= ? AND created_at < ? GROUP BY reason, status ORDER BY reason", f, tEnd));
        List<Map<String, Object>> subsidy = lower(db.queryForList("SELECT machine_id, purchase_paise, subsidy_paise, subsidy_status "
                + "FROM operator_equipment WHERE subsidy_status IS NOT NULL ORDER BY machine_id"));
        List<Map<String, Object>> bills = lower(db.queryForList("SELECT s.id, s.machine_id, s.issue, s.bill_details, s.cost_paise, s.bill_photo, s.done_at "
                + "FROM staff_maintenance s WHERE s.cost_paise IS NOT NULL AND s.done_at >= ? AND s.done_at < ? ORDER BY s.done_at DESC", f, tEnd));
        return Map.of("machines", machines, "owedByVillage", owed, "sms", sms, "subsidy", subsidy, "dieselPaisePerLitre", dieselPaisePerLitre,
                "months", months(f, t, tEnd), "maintenanceBills", bills);
    }

    /** Profit and loss month by month: income (orders, job bills, late and damage) less diesel, repairs and operator wages. */
    private List<Map<String, Object>> months(Date f, Date t, Date tEnd) {
        Map<String, Map<String, Object>> byMonth = new TreeMap<>();
        db.queryForList("""
                SELECT FORMATDATETIME(d, 'yyyy-MM') AS mon, kind, SUM(p) AS paise FROM (
                  SELECT CAST(rental_day AS TIMESTAMP) AS d, 'income' AS kind, total_paise AS p FROM rental_orders
                    WHERE status <> 'CANCELLED' AND rental_day BETWEEN ? AND ?
                  UNION ALL SELECT CAST(work_day AS TIMESTAMP), 'income', bill_paise FROM operator_jobs
                    WHERE farmer_confirmed_at IS NOT NULL AND work_day BETWEEN ? AND ?
                  UNION ALL SELECT CAST(returned_at AS TIMESTAMP), 'income', COALESCE(late_paise, 0) + COALESCE(damage_paise, 0)
                    FROM equipment_history WHERE returned_at >= ? AND returned_at < ?
                  UNION ALL SELECT CAST(work_day AS TIMESTAMP), 'diesel', CAST(diesel_litres * ? AS BIGINT) FROM operator_jobs
                    WHERE diesel_litres IS NOT NULL AND work_day BETWEEN ? AND ?
                  UNION ALL SELECT CAST(done_at AS TIMESTAMP), 'repairs', cost_paise FROM staff_maintenance
                    WHERE cost_paise IS NOT NULL AND done_at >= ? AND done_at < ?
                  UNION ALL SELECT CAST(work_day AS TIMESTAMP), 'wages', pay_paise FROM operator_jobs
                    WHERE status = 'DONE' AND work_day BETWEEN ? AND ?
                ) x GROUP BY mon, kind""",
                f, t, f, t, f, tEnd, dieselPaisePerLitre, f, t, f, tEnd, f, t).forEach(r -> {
            Map<String, Object> row = new LinkedHashMap<>();
            r.forEach((k, v) -> row.put(k.toLowerCase(Locale.ROOT), v));
            Map<String, Object> m = byMonth.computeIfAbsent(String.valueOf(row.get("mon")), k -> new LinkedHashMap<>(Map.of(
                    "month", k, "income_paise", 0L, "diesel_paise", 0L, "repairs_paise", 0L, "wages_paise", 0L)));
            m.merge(row.get("kind") + "_paise", n(row.get("paise")), (a, b) -> n(a) + n(b));
        });
        byMonth.values().forEach(m -> m.put("profit_paise",
                n(m.get("income_paise")) - n(m.get("diesel_paise")) - n(m.get("repairs_paise")) - n(m.get("wages_paise"))));
        return new ArrayList<>(byMonth.values());
    }

    public record Subsidy(String status) {}

    /** Demo data: the new harvester's 40% subsidy claim, once its equipment row exists (after the fleet sync). */
    @org.springframework.core.annotation.Order(100)
    @org.springframework.context.event.EventListener(org.springframework.boot.context.event.ApplicationReadyEvent.class)
    public void seedSubsidyClaim() {
        db.update("UPDATE operator_equipment SET purchase_paise = 2500000000, subsidy_paise = 1000000000, subsidy_status = 'SUBMITTED' "
                + "WHERE machine_id = 'H2' AND NOT EXISTS (SELECT 1 FROM operator_equipment WHERE subsidy_status IS NOT NULL)");
    }

    /** Moves a subsidy claim along: SUBMITTED → SANCTIONED → RECEIVED (or REJECTED). */
    @PostMapping("/subsidy/{machineId}")
    public Map<String, Object> subsidy(@PathVariable String machineId, @RequestBody Subsidy body) {
        String status = body == null ? "" : String.valueOf(body.status()).toUpperCase(Locale.ROOT);
        if (!Set.of("SUBMITTED", "SANCTIONED", "RECEIVED", "REJECTED").contains(status))
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "Unknown claim status.");
        if (db.update("UPDATE operator_equipment SET subsidy_status = ? WHERE machine_id = ? AND subsidy_status IS NOT NULL", status, machineId) == 0)
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND, "No subsidy claim on " + machineId + ".");
        return Map.of("machineId", machineId, "status", status);
    }

    /** H2 returns column labels in upper case, PostgreSQL in lower case: always lower. */
    private static List<Map<String, Object>> lower(List<Map<String, Object>> rows) {
        return rows.stream().map(r -> { Map<String, Object> m = new LinkedHashMap<>(); r.forEach((k, v) -> m.put(k.toLowerCase(Locale.ROOT), v)); return m; }).toList();
    }

    private static long n(Object o) { return o == null ? 0 : ((Number) o).longValue(); }
}
