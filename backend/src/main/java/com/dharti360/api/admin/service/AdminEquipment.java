package com.dharti360.api.admin.service;

import com.dharti360.api.admin.view.AdminViews.*;
import com.dharti360.api.equipment.service.NonOperatorEquipmentService;
import com.dharti360.api.equipment.service.OperatorEquipmentService;
import com.dharti360.api.login.view.AccountView;
import com.dharti360.api.payment.model.ActiveEquipment;
import com.dharti360.api.payment.repository.ActiveEquipmentRepository;
import com.dharti360.api.payment.service.PaymentService;
import com.dharti360.api.staff.model.EquipmentType;
import com.dharti360.api.staff.repository.*;
import com.dharti360.api.tempdata.model.TempMachine;
import com.dharti360.api.tempdata.repository.TempMachineRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;
import java.util.stream.Collectors;

/** Catalogue and fleet: add a machine type, add units, change a price (new orders only). */
@Service
public class AdminEquipment {
    private static final long MIN_RATE = 1000, MAX_RATE = 10_000_000, MAX_DEPOSIT = 50_000_000;
    private final EquipmentTypeRepository types;
    private final TempMachineRepository machines;
    private final MaintenanceRepository maintenance;
    private final ActiveEquipmentRepository active;
    private final OperatorEquipmentService vehicles;
    private final NonOperatorEquipmentService tools;
    private final AdminLog log;
    private final TransactionTemplate tx;

    public AdminEquipment(EquipmentTypeRepository types, TempMachineRepository machines, MaintenanceRepository maintenance,
                          ActiveEquipmentRepository active, OperatorEquipmentService vehicles, NonOperatorEquipmentService tools,
                          AdminLog log, PlatformTransactionManager transactions) {
        this.types = types; this.machines = machines; this.maintenance = maintenance; this.active = active;
        this.vehicles = vehicles; this.tools = tools; this.log = log; this.tx = new TransactionTemplate(transactions);
    }

    public List<EquipmentRow> list() {
        Set<String> out = active.findByStatus(ActiveEquipment.OUT).stream().map(ActiveEquipment::getMachineId).collect(Collectors.toSet());
        Set<String> broken = maintenance.findByStatus("OPEN").stream().map(t -> t.getMachineId()).collect(Collectors.toSet());
        return types.findAllByOrderBySortOrderAsc().stream().map(t -> new EquipmentRow(t.getType(), t.getNameHi(), t.getPhotoUrl(),
                t.getDescription(), t.getSpecs(), t.isRequiresOperator(), t.getRatePaisePerHour(),
                t.getRatePaisePerHour() * PaymentService.DAY_HOURS, t.getDepositPaise(),
                machines.findByTypeOrderById(t.getType()).stream().map(m -> new UnitRow(m.getId(),
                        out.contains(m.getId()) ? "OUT" : broken.contains(m.getId()) ? "MAINTENANCE" : "AVAILABLE")).toList(),
                log.of("PRICE_CHANGE", t.getType()))).toList();
    }

    public EquipmentRow create(AccountView me, NewType r) {
        if (r == null) throw AdminUsers.bad("Fill in the machine details.");
        String type = text(r.type(), "Name", 2, 40);
        if (!type.matches("[A-Za-z][A-Za-z ]*")) throw AdminUsers.bad("Use letters and spaces for the name.");
        type = type.substring(0, 1).toUpperCase(Locale.ROOT) + type.substring(1);
        String nameHi = text(r.nameHi(), "Hindi name", 1, 60);
        String description = text(r.description(), "Description", 5, 400);
        String specs = text(r.specs(), "Specs", 2, 200);
        long rate = rate(r.ratePaisePerHour());
        long deposit = deposit(r.depositPaise());
        String photo = r.photoUrl() == null || r.photoUrl().isBlank() ? "/equipment/generic.svg" : r.photoUrl().strip();
        if (photo.length() > 200 || !(photo.startsWith("/equipment/") || photo.startsWith("https://")))
            throw AdminUsers.bad("Photo must be a /equipment/ path or an https:// link.");
        String prefix = r.unitPrefix() == null ? "" : r.unitPrefix().strip().toUpperCase(Locale.ROOT);
        if (!prefix.matches("[A-Z]{1,3}")) throw AdminUsers.bad("Unit code: 1 to 3 letters, e.g. RV for rotavator.");
        int count = r.units() == null ? 1 : r.units();
        if (count < 1 || count > 20) throw AdminUsers.bad("Add 1 to 20 units.");
        String finalType = type;
        tx.executeWithoutResult(s -> {
            if (types.existsById(finalType) || types.findAll().stream().anyMatch(t -> t.getType().equalsIgnoreCase(finalType)))
                throw AdminUsers.conflict(finalType + " is already in the catalogue.");
            if (machines.findAll().stream().anyMatch(m -> m.getId().replaceAll("\\d", "").equals(prefix)))
                throw AdminUsers.conflict("Unit code " + prefix + " is already used.");
            int order = types.findAll().stream().mapToInt(EquipmentType::getSortOrder).max().orElse(0) + 1;
            types.saveAndFlush(new EquipmentType(finalType, nameHi, photo, description, specs, rate, deposit, order,
                    Boolean.TRUE.equals(r.requiresOperator())));
            for (int i = 1; i <= count; i++) machines.save(new TempMachine(prefix + i, finalType));
            machines.flush();
            log.record(me, "ADD_EQUIPMENT", finalType, null, "₹" + rate / 100 + "/h, deposit ₹" + deposit / 100 + ", " + count + " units", null);
        });
        syncDetails();
        return list().stream().filter(e -> e.type().equals(finalType)).findFirst().orElseThrow();
    }

    public EquipmentRow addUnits(AccountView me, String type, NewUnits r) {
        int count = r == null || r.count() == null ? 1 : r.count();
        if (count < 1 || count > 20) throw AdminUsers.bad("Add 1 to 20 units.");
        tx.executeWithoutResult(s -> {
            EquipmentType t = types.findById(type).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown machine type."));
            List<TempMachine> units = machines.findByTypeOrderById(t.getType());
            if (units.isEmpty()) throw AdminUsers.conflict("This type has no unit code yet.");
            String prefix = units.get(0).getId().replaceAll("\\d", "");
            int next = units.stream().mapToInt(m -> Integer.parseInt(m.getId().replaceAll("\\D", "0"))).max().orElse(0) + 1;
            List<String> added = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                String id = prefix + (next + i);
                if (id.length() > 10) throw AdminUsers.bad("Too many units for this code.");
                machines.save(new TempMachine(id, t.getType()));
                added.add(id);
            }
            machines.flush();
            log.record(me, "ADD_UNITS", t.getType(), units.size() + " units", (units.size() + count) + " units", String.join(", ", added));
        });
        syncDetails();
        return list().stream().filter(e -> e.type().equals(type)).findFirst().orElseThrow();
    }

    /**
     * Changes the catalogue price. Orders already created keep their own total (rental_orders.total_paise and
     * payments.amount_paise are never updated), so paid and in-progress orders cannot be repriced.
     */
    public EquipmentRow reprice(AccountView me, String type, PriceChange r) {
        if (r == null) throw AdminUsers.bad("Enter the new price.");
        long rate = rate(r.ratePaisePerHour());
        String reason = text(r.reason(), "Reason", 3, 200);
        tx.executeWithoutResult(s -> {
            EquipmentType t = types.findById(type).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown machine type."));
            long deposit = r.depositPaise() == null ? t.getDepositPaise() : deposit(r.depositPaise());
            if (rate == t.getRatePaisePerHour() && deposit == t.getDepositPaise()) throw AdminUsers.bad("That is the current price.");
            String before = "₹" + money(t.getRatePaisePerHour()) + "/h, deposit ₹" + money(t.getDepositPaise());
            t.reprice(rate, deposit);
            types.save(t);
            log.record(me, "PRICE_CHANGE", t.getType(), before, "₹" + money(rate) + "/h, deposit ₹" + money(deposit), reason);
        });
        return list().stream().filter(e -> e.type().equals(type)).findFirst().orElseThrow();
    }

    private void syncDetails() { vehicles.syncFleet(); tools.syncFleet(); }

    private static String money(long paise) { return paise % 100 == 0 ? String.valueOf(paise / 100) : String.format(Locale.ROOT, "%.2f", paise / 100.0); }

    private static long rate(Long v) {
        if (v == null || v < MIN_RATE || v > MAX_RATE) throw AdminUsers.bad("Hourly rate must be between ₹10 and ₹1,00,000.");
        return v;
    }

    private static long deposit(Long v) {
        if (v == null || v < 0 || v > MAX_DEPOSIT) throw AdminUsers.bad("Deposit must be between ₹0 and ₹5,00,000.");
        return v;
    }

    private static String text(String v, String label, int min, int max) {
        String s = v == null ? "" : v.strip();
        if (s.length() < min || s.length() > max) throw AdminUsers.bad(label + " must be " + min + " to " + max + " characters.");
        return s;
    }
}
