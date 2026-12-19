package com.dharti360.api.admin.service;

import com.dharti360.api.payment.model.ActiveEquipment;
import com.dharti360.api.payment.repository.ActiveEquipmentRepository;
import com.dharti360.api.staff.repository.EquipmentTypeRepository;
import com.dharti360.api.tempdata.repository.TempMachineRepository;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/** Business performance and per-product insight, computed from the source tables on every request. */
@Service
public class AdminReports {
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final String PAID_ORDER = " o.status IN ('PAID','IN_USE','COMPLETED') ";
    private final JdbcTemplate jdbc;
    private final EquipmentTypeRepository types;
    private final TempMachineRepository machines;
    private final ActiveEquipmentRepository active;

    public AdminReports(JdbcTemplate jdbc, EquipmentTypeRepository types, TempMachineRepository machines, ActiveEquipmentRepository active) {
        this.jdbc = jdbc; this.types = types; this.machines = machines; this.active = active;
    }

    public record Range(LocalDate from, LocalDate to) {
        long days() { return ChronoUnit.DAYS.between(from, to) + 1; }
    }

    public static Range range(String from, String to) {
        LocalDate today = LocalDate.now(IST);
        try {
            LocalDate f = from == null || from.isBlank() ? today.minusDays(29) : LocalDate.parse(from);
            LocalDate t = to == null || to.isBlank() ? today.plusDays(30) : LocalDate.parse(to);
            if (t.isBefore(f)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The end date is before the start date.");
            if (ChronoUnit.DAYS.between(f, t) > 400) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Pick at most 400 days.");
            return new Range(f, t);
        } catch (java.time.format.DateTimeParseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Dates look like 2026-12-20.");
        }
    }

    /** Business report for orders whose rental day falls in the range, and money collected in the range. */
    public Map<String, Object> business(Range r) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("from", r.from());
        out.put("to", r.to());
        Object[] rentalDays = {r.from(), r.to()};
        out.put("collectedPaise", one("""
                SELECT COALESCE(SUM(p.amount_paise), 0) FROM payments p
                WHERE p.status = 'SUCCEEDED' AND CAST(p.paid_at AS DATE) BETWEEN ? AND ?""", rentalDays));
        out.put("bookedValuePaise", one("SELECT COALESCE(SUM(o.total_paise), 0) FROM rental_orders o WHERE " + PAID_ORDER
                + " AND o.rental_day BETWEEN ? AND ?", rentalDays));
        out.put("emiDuePaise", one("""
                SELECT COALESCE(SUM(p.amount_paise), 0) FROM payments p JOIN rental_orders o ON o.id = p.order_id
                WHERE p.status IN ('SCHEDULED','PENDING') AND """ + PAID_ORDER, new Object[0]));
        out.put("emiOverduePaise", one("""
                SELECT COALESCE(SUM(p.amount_paise), 0) FROM payments p JOIN rental_orders o ON o.id = p.order_id
                WHERE p.status IN ('SCHEDULED','PENDING') AND p.due_date < ? AND """ + PAID_ORDER, new Object[]{LocalDate.now(IST)}));
        out.put("refundDue", rows("""
                SELECT o.id AS order_id, f.name AS farmer_name, o.machine_id, o.rental_day,
                       COALESCE((SELECT SUM(p.amount_paise) FROM payments p WHERE p.order_id = o.id AND p.status = 'SUCCEEDED'), 0) AS paid_paise
                FROM rental_orders o JOIN farmer_directory f ON f.id = o.farmer_id WHERE o.status = 'REFUND_DUE'""", new Object[0]));
        out.put("ordersByStatus", rows("SELECT o.status, COUNT(*) AS orders, COALESCE(SUM(o.total_paise),0) AS value_paise FROM rental_orders o "
                + "WHERE o.rental_day BETWEEN ? AND ? GROUP BY o.status ORDER BY orders DESC", rentalDays));
        out.put("collectedByDay", rows("""
                SELECT CAST(p.paid_at AS DATE) AS paid_day, COALESCE(SUM(p.amount_paise), 0) AS paise, COUNT(*) AS payments
                FROM payments p WHERE p.status = 'SUCCEEDED' AND CAST(p.paid_at AS DATE) BETWEEN ? AND ?
                GROUP BY CAST(p.paid_at AS DATE) ORDER BY paid_day""", rentalDays));
        out.put("collectedByMethod", rows("""
                SELECT COALESCE(p.provider, '-') AS provider, COALESCE(p.method, '-') AS method,
                       COALESCE(SUM(p.amount_paise), 0) AS paise, COUNT(*) AS payments
                FROM payments p WHERE p.status = 'SUCCEEDED' AND CAST(p.paid_at AS DATE) BETWEEN ? AND ?
                GROUP BY p.provider, p.method ORDER BY paise DESC""", rentalDays));
        out.put("byChannel", rows("SELECT o.channel, o.plan, COUNT(*) AS orders, COALESCE(SUM(o.total_paise),0) AS value_paise FROM rental_orders o WHERE "
                + PAID_ORDER + " AND o.rental_day BETWEEN ? AND ? GROUP BY o.channel, o.plan ORDER BY value_paise DESC", rentalDays));
        out.put("topFarmers", rows("""
                SELECT f.id AS farmer_id, f.name AS farmer_name, f.village, COUNT(*) AS orders, COALESCE(SUM(o.total_paise), 0) AS value_paise
                FROM rental_orders o JOIN farmer_directory f ON f.id = o.farmer_id
                WHERE """ + PAID_ORDER + " AND o.rental_day BETWEEN ? AND ? GROUP BY f.id, f.name, f.village ORDER BY value_paise DESC LIMIT 10", rentalDays));
        Long paid = one("SELECT COUNT(*) FROM rental_orders o WHERE " + PAID_ORDER + " AND CAST(o.created_at AS DATE) BETWEEN ? AND ?", rentalDays);
        Long lost = one("SELECT COUNT(*) FROM rental_orders o WHERE o.status IN ('EXPIRED','REFUND_DUE') AND CAST(o.created_at AS DATE) BETWEEN ? AND ?", rentalDays);
        out.put("checkoutConversion", paid + lost == 0 ? null : Math.round(paid * 1000.0 / (paid + lost)) / 10.0);
        out.put("products", products(r));
        out.put("openMaintenance", one("SELECT COUNT(*) FROM staff_maintenance WHERE status = 'OPEN'", new Object[0]));
        out.put("complaints", one("SELECT COUNT(*) FROM call_complaints WHERE CAST(created_at AS DATE) BETWEEN ? AND ?", rentalDays)
                + one("SELECT COUNT(*) FROM operator_vehicle_complaints WHERE CAST(created_at AS DATE) BETWEEN ? AND ?", rentalDays));
        return out;
    }

    /** One row per machine type: revenue, orders, utilisation, upkeep. */
    public List<Map<String, Object>> products(Range r) {
        Set<String> out = active.findByStatus(ActiveEquipment.OUT).stream().map(ActiveEquipment::getMachineId).collect(Collectors.toSet());
        List<Map<String, Object>> rows = new ArrayList<>();
        for (var t : types.findAllByOrderBySortOrderAsc()) rows.add(product(t.getType(), r, out));
        return rows;
    }

    public Map<String, Object> insight(String type, Range r) {
        if (!types.existsById(type)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown machine type.");
        Set<String> out = active.findByStatus(ActiveEquipment.OUT).stream().map(ActiveEquipment::getMachineId).collect(Collectors.toSet());
        Map<String, Object> m = product(type, r, out);
        Object[] args = {type, r.from(), r.to()};
        m.put("byUnit", rows("""
                SELECT u.id AS machine_id,
                       (SELECT COUNT(*) FROM temp_bookings b WHERE b.machine_id = u.id AND b.status <> 'CANCELLED' AND b.booking_day BETWEEN ? AND ?) AS booked_days,
                       (SELECT COALESCE(SUM(o.total_paise), 0) FROM rental_orders o WHERE o.machine_id = u.id AND o.status IN ('PAID','IN_USE','COMPLETED') AND o.rental_day BETWEEN ? AND ?) AS value_paise,
                       (SELECT COUNT(*) FROM staff_maintenance s WHERE s.machine_id = u.id) AS repairs
                FROM temp_machines u WHERE u.type = ? ORDER BY u.id""", new Object[]{r.from(), r.to(), r.from(), r.to(), type}));
        m.put("byMonth", rows("""
                SELECT EXTRACT(YEAR FROM o.rental_day) AS y, EXTRACT(MONTH FROM o.rental_day) AS mo, COUNT(*) AS orders,
                       COALESCE(SUM(o.total_paise), 0) AS value_paise
                FROM rental_orders o JOIN temp_machines u ON u.id = o.machine_id
                WHERE u.type = ? AND o.status IN ('PAID','IN_USE','COMPLETED') AND o.rental_day BETWEEN ? AND ?
                GROUP BY EXTRACT(YEAR FROM o.rental_day), EXTRACT(MONTH FROM o.rental_day) ORDER BY y, mo""", args));
        m.put("issues", rows("""
                SELECT s.machine_id, s.issue, s.priority, s.source, s.status, s.reported_at FROM staff_maintenance s
                JOIN temp_machines u ON u.id = s.machine_id WHERE u.type = ? ORDER BY s.reported_at DESC LIMIT 20""", new Object[]{type}));
        return m;
    }

    private Map<String, Object> product(String type, Range r, Set<String> outNow) {
        var t = types.findById(type).orElseThrow();
        var units = machines.findByTypeOrderById(type);
        Object[] args = {type, r.from(), r.to()};
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("type", type);
        m.put("photoUrl", t.getPhotoUrl());
        m.put("ratePaisePerHour", t.getRatePaisePerHour());
        m.put("units", units.size());
        m.put("outNow", units.stream().filter(u -> outNow.contains(u.getId())).count());
        m.put("inMaintenance", one("SELECT COUNT(DISTINCT s.machine_id) FROM staff_maintenance s JOIN temp_machines u ON u.id = s.machine_id WHERE u.type = ? AND s.status = 'OPEN'", new Object[]{type}));
        long booked = one("""
                SELECT COUNT(*) FROM temp_bookings b JOIN temp_machines u ON u.id = b.machine_id
                WHERE u.type = ? AND b.status <> 'CANCELLED' AND b.booking_day BETWEEN ? AND ?""", args);
        m.put("bookedDays", booked);
        long capacity = units.size() * r.days();
        m.put("utilisation", capacity == 0 ? 0 : Math.round(booked * 1000.0 / capacity) / 10.0);
        long orders = one("SELECT COUNT(*) FROM rental_orders o JOIN temp_machines u ON u.id = o.machine_id WHERE u.type = ? AND "
                + PAID_ORDER + " AND o.rental_day BETWEEN ? AND ?", args);
        long value = one("SELECT COALESCE(SUM(o.total_paise), 0) FROM rental_orders o JOIN temp_machines u ON u.id = o.machine_id WHERE u.type = ? AND "
                + PAID_ORDER + " AND o.rental_day BETWEEN ? AND ?", args);
        m.put("orders", orders);
        m.put("valuePaise", value);
        m.put("avgOrderPaise", orders == 0 ? 0 : value / orders);
        m.put("valuePerUnitPaise", units.isEmpty() ? 0 : value / units.size());
        m.put("collectedPaise", one("""
                SELECT COALESCE(SUM(p.amount_paise), 0) FROM payments p JOIN rental_orders o ON o.id = p.order_id
                JOIN temp_machines u ON u.id = o.machine_id WHERE u.type = ? AND p.status = 'SUCCEEDED'
                AND CAST(p.paid_at AS DATE) BETWEEN ? AND ?""", args));
        m.put("complaints", one("""
                SELECT COUNT(*) FROM call_complaints c JOIN temp_machines u ON u.id = c.machine_id
                WHERE u.type = ? AND CAST(c.created_at AS DATE) BETWEEN ? AND ?""", args)
                + one("""
                SELECT COUNT(*) FROM operator_vehicle_complaints c JOIN temp_machines u ON u.id = c.machine_id
                WHERE u.type = ? AND CAST(c.created_at AS DATE) BETWEEN ? AND ?""", args));
        return m;
    }

    private long one(String sql, Object[] args) {
        Long v = jdbc.queryForObject(sql, Long.class, args);
        return v == null ? 0 : v;
    }

    private List<Map<String, Object>> rows(String sql, Object[] args) {
        return jdbc.queryForList(sql, args).stream().map(row -> {
            Map<String, Object> out = new LinkedHashMap<>();
            row.forEach((k, v) -> out.put(k.toLowerCase(Locale.ROOT), v));
            return out;
        }).toList();
    }
}
