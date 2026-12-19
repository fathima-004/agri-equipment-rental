package com.dharti360.api.sarpanchportal.service;

import com.dharti360.api.farmerportal.service.Availability;
import com.dharti360.api.farmerportal.service.BookingDesk;
import com.dharti360.api.farmer.repository.FarmerRepository;
import com.dharti360.api.login.view.AccountView;
import com.dharti360.api.payment.model.Payment;
import com.dharti360.api.payment.model.RentalOrder;
import com.dharti360.api.payment.repository.PaymentRepository;
import com.dharti360.api.payment.repository.RentalOrderRepository;
import com.dharti360.api.payment.service.PaymentService;
import com.dharti360.api.payment.view.PaymentViews.CheckoutView;
import com.dharti360.api.sarpanch.model.Sarpanch;
import com.dharti360.api.sarpanch.repository.SarpanchRepository;
import com.dharti360.api.sarpanchportal.view.GroupViews.*;
import com.dharti360.api.staff.model.EquipmentType;
import com.dharti360.api.staff.repository.EquipmentTypeRepository;
import com.dharti360.api.tempdata.model.TempFarmer;
import com.dharti360.api.tempdata.repository.TempFarmerRepository;
import com.dharti360.api.tempdata.repository.TempMachineRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * A sarpanch books machines for a group of farmers. Farmers come from the one farmer register: picked from it,
 * or added to it by the sarpanch (a normal farmer id the phone line and counter also know). A group booking holds
 * many machines on one day; each farmer and machine becomes its own rental order, so every farmer's payments,
 * history and active rentals stay their own. Units are held through the same BookingDesk mutex as every other
 * booking, and the whole group is all-or-nothing: if one machine cannot be held, the ones already held are released.
 */
@Service
public class SarpanchPortalService {
    public static final int MAX_ITEMS = 25;
    private static final int MAX_DAYS_AHEAD = 60;

    private final SarpanchRepository sarpanches;
    private final TempFarmerRepository register;
    private final FarmerRepository appFarmers;
    private final EquipmentTypeRepository types;
    private final TempMachineRepository machines;
    private final Availability availability;
    private final BookingDesk desk;
    private final PaymentService payments;
    private final PaymentRepository paymentRows;
    private final RentalOrderRepository orders;
    private final JdbcTemplate jdbc;
    private final int discountPercent;
    private final int minMachines;

    public SarpanchPortalService(SarpanchRepository sarpanches, TempFarmerRepository register, FarmerRepository appFarmers,
                                 EquipmentTypeRepository types, TempMachineRepository machines, Availability availability,
                                 BookingDesk desk, PaymentService payments, PaymentRepository paymentRows,
                                 RentalOrderRepository orders, JdbcTemplate jdbc,
                                 @Value("${dharti.groups.discount-percent:10}") int discountPercent,
                                 @Value("${dharti.groups.min-machines:3}") int minMachines) {
        this.sarpanches = sarpanches; this.register = register; this.appFarmers = appFarmers; this.types = types;
        this.machines = machines; this.availability = availability; this.desk = desk; this.payments = payments;
        this.paymentRows = paymentRows; this.orders = orders; this.jdbc = jdbc;
        this.discountPercent = discountPercent; this.minMachines = minMachines;
    }

    // ---------------------------------------------------------------- group members

    public Home home(AccountView account) {
        Sarpanch me = sarpanch(account);
        var contact = me.contactView();
        List<Machine> fleet = types.findAllByOrderBySortOrderAsc().stream().map(t -> new Machine(t.getType(), t.getNameHi(),
                t.getPhotoUrl(), payments.dayPrice(t.getType()), t.isRequiresOperator(), machines.findByTypeOrderById(t.getType()).size())).toList();
        return new Home(account.name(), me.getGramPanchayatName(), contact == null ? null : contact.village(), me.isComplete(),
                members(me), fleet, new GroupRate(discountPercent, minMachines));
    }

    private List<Member> members(Sarpanch me) {
        List<String> ids = jdbc.queryForList("SELECT farmer_id FROM sarpanch_group_members WHERE sarpanch_id = ? ORDER BY added_at",
                String.class, me.getProfileId());
        Map<String, TempFarmer> rows = register.findAllById(ids).stream().collect(Collectors.toMap(TempFarmer::getId, Function.identity()));
        return ids.stream().map(rows::get).filter(Objects::nonNull).map(f -> {
            boolean mine = me.getProfileId().equals(f.getAddedBySarpanch());
            return new Member(f.getId(), f.getName(), f.getNameHi(), f.getVillage(), mine ? f.getPhone() : mask(f.getPhone()), mine, f.getAppFarmerId() != null);
        }).toList();
    }

    /** Find farmers already in the register: by farmer id, by full mobile number, or by name / village. */
    public List<Found> search(AccountView account, String query) {
        Sarpanch me = sarpanch(account);
        String q = query == null ? "" : query.strip();
        List<Map<String, Object>> rows;
        if (q.matches("[A-Za-z]?\\d{1,6}") && !q.matches("\\d{10}")) {
            rows = jdbc.queryForList("SELECT id, name, village, phone FROM farmer_directory WHERE UPPER(id) = UPPER(?)", q);
        } else if (q.matches("\\d{10}")) {
            rows = jdbc.queryForList("SELECT id, name, village, phone FROM farmer_directory WHERE phone = ?", q);
        } else if (q.length() >= 2) {
            String like = "%" + q.toLowerCase(Locale.ROOT).replace("%", "").replace("_", "") + "%";
            rows = jdbc.queryForList("""
                    SELECT id, name, village, phone FROM farmer_directory
                    WHERE LOWER(name) LIKE ? OR LOWER(name_hi) LIKE ? OR LOWER(village) LIKE ? ORDER BY name LIMIT 20""", like, like, like);
        } else {
            throw bad("Type at least 2 letters of a name or village, a farmer ID, or a 10-digit mobile number.");
        }
        Set<String> group = new HashSet<>(jdbc.queryForList("SELECT farmer_id FROM sarpanch_group_members WHERE sarpanch_id = ?",
                String.class, me.getProfileId()));
        return rows.stream().map(r -> new Found((String) r.get("id"), (String) r.get("name"), (String) r.get("village"),
                mask((String) r.get("phone")), group.contains((String) r.get("id")))).toList();
    }

    public List<Member> addExisting(AccountView account, AddMember request) {
        Sarpanch me = sarpanch(account);
        String id = request == null || request.farmerId() == null ? "" : request.farmerId().strip();
        if (!register.existsById(id)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No farmer with that ID.");
        join(me, id);
        return members(me);
    }

    /** Adds someone who is not in the register yet. A mobile number already on file never makes a second farmer. */
    public synchronized List<Member> addNew(AccountView account, NewFarmer input) {
        Sarpanch me = sarpanch(account);
        if (input == null) throw bad("Enter the farmer's details.");
        String name = text(input.name(), "name", 2, 100);
        String nameHi = input.nameHi() == null || input.nameHi().isBlank() ? null : text(input.nameHi(), "Hindi name", 1, 100);
        String typed = input.phone() == null ? "" : input.phone().replaceAll("[\\s-]", "");
        String phone = typed.startsWith("+91") ? typed.substring(3) : typed;
        if (!phone.matches("[6-9]\\d{9}")) throw bad("Enter a 10-digit Indian mobile number.");
        String village = text(input.village(), "village", 2, 60);

        List<String> known = jdbc.queryForList("SELECT id FROM farmer_directory WHERE phone = ?", String.class, phone);
        if (!known.isEmpty()) {
            TempFarmer f = register.findById(known.get(0)).orElseThrow();
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This mobile number is already registered: farmer " + f.getId()
                    + " (" + f.getName() + ", " + f.getVillage() + "). Search for them and add them instead.");
        }
        var app = appFarmers.findAll().stream().filter(f -> phone.equals(f.getPhone())).findFirst();
        if (app.isPresent()) {
            // Signed up in the app but never booked yet: link that account instead of making a copy.
            TempFarmer linked = register.saveAndFlush(TempFarmer.linkedTo(app.get().getFarmerId(), "W" + app.get().getFarmerId()));
            join(me, linked.getId());
            return members(me);
        }
        String id = nextFarmerId();
        register.saveAndFlush(TempFarmer.addedBy(me.getProfileId(), id, name, nameHi, phone, village));
        join(me, id);
        return members(me);
    }

    public List<Member> removeMember(AccountView account, String farmerId) {
        Sarpanch me = sarpanch(account);
        jdbc.update("DELETE FROM sarpanch_group_members WHERE sarpanch_id = ? AND farmer_id = ?", me.getProfileId(), farmerId);
        return members(me);
    }

    private void join(Sarpanch me, String farmerId) {
        Integer there = jdbc.queryForObject("SELECT COUNT(*) FROM sarpanch_group_members WHERE sarpanch_id = ? AND farmer_id = ?",
                Integer.class, me.getProfileId(), farmerId);
        if (there != null && there > 0) return;
        jdbc.update("INSERT INTO sarpanch_group_members (sarpanch_id, farmer_id, added_at) VALUES (?, ?, ?)",
                me.getProfileId(), farmerId, Timestamp.from(Instant.now()));
    }

    /** Numeric ids like the phone line uses, so a farmer added here can also call in with their ID. */
    private String nextFarmerId() {
        int max = register.findAll().stream().map(TempFarmer::getId).filter(id -> id.matches("\\d{1,9}"))
                .mapToInt(Integer::parseInt).max().orElse(1000);
        return String.valueOf(Math.max(max, 1000) + 1);
    }

    // ---------------------------------------------------------------- group bookings

    public List<DayFree> availability(String dayText) {
        LocalDate day = parseDay(dayText);
        return types.findAllByOrderBySortOrderAsc().stream()
                .map(t -> new DayFree(t.getType(), availability.freeCounts(t.getType(), day, day).getOrDefault(day, 0))).toList();
    }

    public Group book(AccountView account, GroupRequest request, String idempotencyKey) {
        Sarpanch me = sarpanch(account);
        if (!me.isComplete()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Complete your profile first.");
        if (request == null || request.day() == null) throw bad("Pick the day.");
        LocalDate day = request.day();
        LocalDate today = Availability.today();
        if (day.isBefore(today) || day.isAfter(today.plusDays(MAX_DAYS_AHEAD))) throw bad("Pick a day from today up to " + MAX_DAYS_AHEAD + " days ahead.");
        String plan = request.plan() == null ? "" : request.plan().toUpperCase(Locale.ROOT);
        if (!plan.equals("FULL") && !plan.equals("EMI")) throw bad("Choose pay in full or EMI.");
        List<Item> items = request.items() == null ? List.of() : request.items();
        if (items.isEmpty()) throw bad("Add at least one machine.");
        if (items.size() > MAX_ITEMS) throw bad("At most " + MAX_ITEMS + " machines in one group booking.");
        if (idempotencyKey != null && !idempotencyKey.matches("[A-Za-z0-9_-]{8,64}")) throw bad("Bad Idempotency-Key.");

        Set<String> group = new HashSet<>(jdbc.queryForList("SELECT farmer_id FROM sarpanch_group_members WHERE sarpanch_id = ?",
                String.class, me.getProfileId()));
        Map<String, EquipmentType> known = types.findAll().stream().collect(Collectors.toMap(EquipmentType::getType, Function.identity()));
        Set<String> pairs = new HashSet<>();
        Map<String, Integer> needed = new LinkedHashMap<>();
        for (Item item : items) {
            if (item == null || item.farmerId() == null || item.type() == null) throw bad("Every machine needs a farmer.");
            if (!group.contains(item.farmerId())) throw bad("Farmer " + item.farmerId() + " is not in your group.");
            if (!known.containsKey(item.type())) throw bad("Unknown machine: " + item.type() + ".");
            if (!pairs.add(item.farmerId() + "|" + item.type())) throw bad("Farmer " + item.farmerId() + " has two " + item.type().toLowerCase(Locale.ROOT) + "s on the same day.");
            needed.merge(item.type(), 1, Integer::sum);
        }

        String key = idempotencyKey == null ? null : "S" + me.getProfileId() + ":" + idempotencyKey;
        if (key != null) {
            List<Long> seen = jdbc.queryForList("SELECT id FROM group_bookings WHERE idempotency_key = ?", Long.class, key);
            if (!seen.isEmpty()) return group(me, seen.get(0));
        }
        for (var need : needed.entrySet()) {
            int free = availability.freeUnits(need.getKey(), day).size();
            if (free < need.getValue()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Only " + free + " " + need.getKey().toLowerCase(Locale.ROOT)
                        + (free == 1 ? " is" : "s are") + " free on " + day + "; you asked for " + need.getValue() + ". Nothing was booked.");
            }
        }

        int discount = items.size() >= minMachines ? discountPercent : 0;
        Long groupId;
        try {
            groupId = insertGroup(me.getProfileId(), day, plan, discount, key);
        } catch (DataIntegrityViolationException raced) {
            return group(me, jdbc.queryForObject("SELECT id FROM group_bookings WHERE idempotency_key = ?", Long.class, key));
        }

        List<Long> held = new ArrayList<>();
        String by = "Booked by sarpanch " + account.name() + " (" + me.getGramPanchayatName() + "), group #" + groupId + ".";
        for (Item item : items) {
            try {
                held.add(desk.reserve(item.farmerId(), item.type(), day, "SARPANCH", r -> {
                    RentalOrder order = payments.openOrder(r.bookingId(), item.farmerId(), r.machineId(), item.type(), day,
                            plan, "APP", null, groupId, discount);
                    payments.note(order, RentalOrder.AWAITING_PAYMENT, by);
                    return order.getId();
                }));
            } catch (ResponseStatusException failed) {
                held.forEach(payments::release);
                String who = register.findById(item.farmerId()).map(TempFarmer::getName).orElse(item.farmerId());
                throw new ResponseStatusException(failed.getStatusCode(), "Could not book a " + item.type().toLowerCase(Locale.ROOT)
                        + " for " + who + ": " + failed.getReason() + " Nothing was booked.");
            }
        }
        return group(me, groupId);
    }

    private Long insertGroup(Long sarpanchId, LocalDate day, String plan, int discount, String key) {
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement("""
                    INSERT INTO group_bookings (sarpanch_id, rental_day, plan, discount_percent, idempotency_key, created_at)
                    VALUES (?, ?, ?, ?, ?, ?)""", Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, sarpanchId); ps.setDate(2, Date.valueOf(day)); ps.setString(3, plan); ps.setInt(4, discount);
            ps.setString(5, key); ps.setTimestamp(6, Timestamp.from(Instant.now()));
            return ps;
        }, keys);
        return ((Number) Objects.requireNonNull(keys.getKeys()).get("id")).longValue();
    }

    public List<Group> groups(AccountView account) {
        Sarpanch me = sarpanch(account);
        return jdbc.queryForList("SELECT id FROM group_bookings WHERE sarpanch_id = ? ORDER BY rental_day DESC, id DESC",
                Long.class, me.getProfileId()).stream().map(id -> group(me, id)).toList();
    }

    /** Opens the provider checkout for every order of the group that still needs its first payment. */
    public List<CheckoutView> checkout(AccountView account, Long groupId) {
        Sarpanch me = sarpanch(account);
        Group g = group(me, groupId);
        List<CheckoutView> opened = new ArrayList<>();
        for (GroupOrder o : g.orders()) {
            if (RentalOrder.AWAITING_PAYMENT.equals(o.status()) && !Payment.SUCCEEDED.equals(o.firstPaymentStatus())) {
                opened.add(payments.startCheckout(o.firstPaymentId()));
            }
        }
        if (opened.isEmpty()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Nothing in this group is waiting for payment.");
        return opened;
    }

    /** Lets a sarpanch open the payments of orders he booked, and nothing else. */
    public boolean ownsOrder(AccountView account, RentalOrder order) {
        if (order.getGroupBookingId() == null) return false;
        Optional<Sarpanch> me = sarpanches.findByAccountId(account.id());
        if (me.isEmpty()) return false;
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM group_bookings WHERE id = ? AND sarpanch_id = ?", Integer.class,
                order.getGroupBookingId(), me.get().getProfileId());
        return n != null && n > 0;
    }

    private Group group(Sarpanch me, Long id) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM group_bookings WHERE id = ? AND sarpanch_id = ?", id, me.getProfileId());
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Group booking not found.");
        Map<String, Object> row = lower(rows.get(0));
        List<RentalOrder> list = orders.findByGroupBookingIdOrderById(id);
        Map<String, TempFarmer> people = register.findAllById(list.stream().map(RentalOrder::getFarmerId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(TempFarmer::getId, Function.identity()));
        List<GroupOrder> out = new ArrayList<>();
        long total = 0, dueNow = 0;
        for (RentalOrder o : list) {
            Payment first = paymentRows.findByOrderIdOrderByInstalmentNo(o.getId()).get(0);
            TempFarmer f = people.get(o.getFarmerId());
            out.add(new GroupOrder(o.getId(), o.getFarmerId(), f == null ? o.getFarmerId() : f.getName(), f == null ? null : f.getVillage(),
                    o.getMachineType(), o.getMachineId(), o.getTotalPaise(), o.getStatus(), first.getId(), first.getStatus(),
                    first.getAmountPaise(), o.getHoldExpiresAt()));
            if (!RentalOrder.EXPIRED.equals(o.getStatus())) total += o.getTotalPaise();
            if (RentalOrder.AWAITING_PAYMENT.equals(o.getStatus()) && !Payment.SUCCEEDED.equals(first.getStatus())) dueNow += first.getAmountPaise();
        }
        String status = out.isEmpty() || out.stream().allMatch(o -> RentalOrder.EXPIRED.equals(o.status())) ? "RELEASED"
                : dueNow > 0 ? "AWAITING_PAYMENT" : "CONFIRMED";
        Object created = row.get("created_at");
        Instant createdAt = created instanceof java.time.OffsetDateTime odt ? odt.toInstant()
                : created instanceof Timestamp ts ? ts.toInstant() : null;
        return new Group(id, ((Date) row.get("rental_day")).toLocalDate(), (String) row.get("plan"),
                ((Number) row.get("discount_percent")).intValue(), createdAt, out, total, dueNow, status);
    }

    // ---------------------------------------------------------------- helpers

    private Sarpanch sarpanch(AccountView account) {
        return sarpanches.findByAccountId(account.id())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Sarpanch profile not found."));
    }

    private static LocalDate parseDay(String text) {
        try { return LocalDate.parse(text); } catch (RuntimeException e) { throw bad("Pick a valid day."); }
    }

    private static Map<String, Object> lower(Map<String, Object> row) {
        Map<String, Object> out = new HashMap<>();
        row.forEach((k, v) -> out.put(k.toLowerCase(Locale.ROOT), v));
        return out;
    }

    static String mask(String phone) {
        return phone == null || phone.length() < 4 ? null : "••••••" + phone.substring(phone.length() - 4);
    }

    private static String text(String value, String what, int min, int max) {
        String v = value == null ? "" : value.strip().replaceAll("\\s+", " ");
        if (v.length() < min || v.length() > max) throw bad("Enter the farmer's " + what + ".");
        return v;
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
