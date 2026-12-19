package com.dharti360.api.staff.service;

import com.dharti360.api.farmerportal.service.BookingDesk;
import com.dharti360.api.payment.model.*;
import com.dharti360.api.payment.repository.*;
import com.dharti360.api.payment.service.*;
import com.dharti360.api.payment.view.PaymentViews.*;
import com.dharti360.api.staff.model.*;
import com.dharti360.api.staff.repository.*;
import com.dharti360.api.staff.view.StaffViews.*;
import com.dharti360.api.tempdata.model.*;
import com.dharti360.api.tempdata.repository.*;
import com.dharti360.api.video.repository.VideoInspectionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.*;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Staff screens. Units out in the field and paid pickups are read from active_equipment only. */
@Service
public class StaffService {
    static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final Set<String> WAITING = Set.of("BOOKED", "CONFIRMED");
    private static final Map<String, Integer> PRIORITY = Map.of("HIGH", 0, "MEDIUM", 1, "LOW", 2);

    private final EquipmentTypeRepository types;
    private final ActiveEquipmentRepository active;
    private final RentalOrderRepository orders;
    private final MaintenanceRepository maintenance;
    private final TempMachineRepository machines;
    private final TempBookingRepository bookings;
    private final TempFarmerRepository farmers;
    private final VideoInspectionRepository videos;
    private final PaymentService payments;
    private final RentalLedger ledger;
    private final BookingDesk desk;
    @org.springframework.beans.factory.annotation.Autowired private ReturnSettlement settlement;

    public StaffService(EquipmentTypeRepository types, ActiveEquipmentRepository active, RentalOrderRepository orders,
                        MaintenanceRepository maintenance, TempMachineRepository machines, TempBookingRepository bookings,
                        TempFarmerRepository farmers, VideoInspectionRepository videos, PaymentService payments,
                        RentalLedger ledger, BookingDesk desk) {
        this.types = types; this.active = active; this.orders = orders; this.maintenance = maintenance; this.machines = machines;
        this.bookings = bookings; this.farmers = farmers; this.videos = videos; this.payments = payments; this.ledger = ledger;
        this.desk = desk;
    }

    @Transactional(readOnly = true)
    public StaffHome home() {
        Instant now = Instant.now();
        Map<String, EquipmentType> catalogue = catalogue();
        Map<String, TempMachine> fleet = fleet();
        List<ActiveEquipment> out = active.findByStatus(ActiveEquipment.OUT);
        Set<String> outIds = out.stream().map(ActiveEquipment::getMachineId).collect(Collectors.toSet());
        Set<String> brokenIds = brokenIds();
        Set<String> bookedToday = waitingBookings(LocalDate.now(IST), LocalDate.now(IST)).stream()
                .map(TempBooking::getMachineId).collect(Collectors.toSet());

        List<RentalCard> cards = out.stream().map(a -> card(a, fleet, catalogue, now))
                .sorted(Comparator.comparingInt(RentalCard::progress).reversed().thenComparing(RentalCard::dueAt))
                .toList();

        Map<String, List<TempMachine>> byType = fleet.values().stream()
                .sorted(Comparator.comparing(TempMachine::getId, StaffService::unitOrder))
                .collect(Collectors.groupingBy(TempMachine::getType, LinkedHashMap::new, Collectors.toList()));
        List<InventoryItem> inventory = new ArrayList<>();
        for (EquipmentType type : types.findAllByOrderBySortOrderAsc()) {
            List<UnitState> units = byType.getOrDefault(type.getType(), List.of()).stream()
                    .map(m -> new UnitState(m.getId(), outIds.contains(m.getId()) ? "OUT"
                            : brokenIds.contains(m.getId()) ? "MAINTENANCE"
                            : bookedToday.contains(m.getId()) ? "BOOKED_TODAY" : "FREE"))
                    .toList();
            inventory.add(new InventoryItem(type.getType(), type.getNameHi(), type.getPhotoUrl(), type.getDescription(),
                    type.getSpecs(), type.getRatePaisePerHour(), type.getDepositPaise(), units.size(),
                    count(units, "FREE"), count(units, "OUT"), count(units, "BOOKED_TODAY"), count(units, "MAINTENANCE"),
                    units));
        }
        return new StaffHome(cards, inventory);
    }

    /** Bookings from today on that have not been picked up, earliest first, with their payment state. */
    @Transactional(readOnly = true)
    public List<BookingRow> bookings() {
        LocalDate today = LocalDate.now(IST);
        Map<String, EquipmentType> catalogue = catalogue();
        Map<String, TempMachine> fleet = fleet();
        Map<String, TempFarmer> people = farmers.findAll().stream().collect(Collectors.toMap(TempFarmer::getId, Function.identity()));
        Set<String> outIds = active.findByStatus(ActiveEquipment.OUT).stream().map(ActiveEquipment::getMachineId).collect(Collectors.toSet());
        Set<String> brokenIds = brokenIds();
        List<TempBooking> waiting = waitingBookings(today, today.plusDays(30));
        Map<Long, RentalOrder> orderOf = orders.findByBookingIdIn(waiting.stream().map(TempBooking::getId).toList()).stream()
                .collect(Collectors.toMap(RentalOrder::getBookingId, Function.identity(), (a, b) -> a.getId() > b.getId() ? a : b));
        Set<Long> paid = active.findByStatus(ActiveEquipment.PAID).stream().map(ActiveEquipment::getBookingId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        return waiting.stream()
                .sorted(Comparator.comparing(TempBooking::getDay).thenComparing(TempBooking::getMachineId, StaffService::unitOrder))
                .map(b -> {
                    TempMachine machine = fleet.get(b.getMachineId());
                    String typeName = machine == null ? "Machine" : machine.getType();
                    EquipmentType type = catalogue.get(typeName);
                    TempFarmer farmer = people.get(b.getFarmerId());
                    RentalOrder order = orderOf.get(b.getId());
                    String state = paid.contains(b.getId()) ? "PAID"
                            : order != null && RentalOrder.AWAITING_PAYMENT.equals(order.getStatus()) ? "AWAITING_ONLINE" : "UNPAID";
                    String blocked = b.getDay().isAfter(today) ? "Booked for a later day"
                            : outIds.contains(b.getMachineId()) ? "Unit is still out with another farmer"
                            : brokenIds.contains(b.getMachineId()) ? "Unit is in maintenance" : null;
                    return new BookingRow(b.getId(), b.getMachineId(), typeName, type == null ? null : type.getPhotoUrl(),
                            b.getDay(), b.getStatus(), b.getSource(), b.getFarmerId(),
                            farmer == null ? "Farmer " + b.getFarmerId() : farmer.getName(),
                            farmer == null ? null : farmer.getPhone(), farmer == null ? null : farmer.getVillage(), blocked,
                            state, type == null ? 0 : type.getRatePaisePerHour() * PaymentService.DAY_HOURS,
                            order == null ? null : order.getId());
                })
                .toList();
    }

    /** Money taken at the counter (cash, UPI QR, card machine) for a booking. Creates the active-equipment row. */
    public void counterPayment(Long bookingId, CounterPayment request) {
        if (request == null) throw bad("Choose how the farmer paid.");
        payments.takeCounterPayment(bookingId, request.plan(), request.method(), request.reference());
    }

    /** A farmer at the counter without a booking: hold a unit (same mutex as the app) and take payment in one step. */
    public Long walkIn(WalkIn request) {
        if (request == null || request.type() == null || request.farmerId() == null) throw bad("Choose the machine and the farmer.");
        LocalDate day = request.day() == null ? LocalDate.now(IST) : request.day();
        if (day.isBefore(LocalDate.now(IST))) throw bad("Pick today or a later day.");
        if (!types.existsById(request.type())) throw bad("Unknown machine type.");
        if (!farmers.existsById(request.farmerId())) throw bad("Unknown farmer.");
        String plan = request.plan() == null ? "FULL" : request.plan().toUpperCase(Locale.ROOT);
        return desk.reserve(request.farmerId(), request.type(), day, "COUNTER", r -> {
            RentalOrder order = payments.openOrder(r.bookingId(), request.farmerId(), r.machineId(), request.type(), day, plan, "COUNTER", null);
            payments.settleAtCounter(order, request.method(), request.reference());
            return order.getId();
        });
    }

    /** The farmer collects a paid unit: the QR must match and the unit must be free. */
    public RentalCard handOver(Long bookingId, Handover request) {
        TempBooking booking = bookings.findById(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found."));
        if (booking.getDay().isAfter(LocalDate.now(IST))) throw conflict("This booking is for " + booking.getDay() + ".");
        ActiveEquipment paid = active.findByBookingId(bookingId)
                .orElseThrow(() -> conflict("Not paid yet. Take payment at the counter first."));
        if (!ActiveEquipment.PAID.equals(paid.getStatus())) throw conflict("This booking has already been collected.");
        requireQr(request == null ? null : request.qr(), booking.getMachineId());
        requireVideo(request.videoId());
        if (active.existsByMachineIdAndStatus(booking.getMachineId(), ActiveEquipment.OUT)) throw conflict("Unit " + booking.getMachineId() + " is still out.");
        if (maintenance.existsByMachineIdAndStatus(booking.getMachineId(), "OPEN")) throw conflict("Unit " + booking.getMachineId() + " is in maintenance.");
        int hours = request.hours() == null ? 8 : request.hours();
        if (hours < 1 || hours > 72) throw bad("Rental length must be 1 to 72 hours.");
        Instant now = Instant.now();
        ActiveEquipment out = ledger.handOut(paid.getId(), now, now.plus(Duration.ofHours(hours)), request.videoId());
        return card(out, fleet(), catalogue(), now);
    }

    /** The unit comes back: QR must match. It leaves active_equipment for the item history. */
    @Transactional
    public ReturnSettlement.Settlement returnUnit(Long activeId, Return request) {
        ActiveEquipment a = active.findById(activeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Rental not found."));
        if (!ActiveEquipment.OUT.equals(a.getStatus())) throw conflict("This unit is not out.");
        requireQr(request == null ? null : request.qr(), a.getMachineId());
        requireVideo(request.videoId());
        String issue = request.issue() == null ? "" : request.issue().strip();
        if (issue.length() > 200) throw bad("Issue must be 200 characters or fewer.");
        var closed = ledger.close(activeId, request.videoId(), issue.isEmpty() ? null : issue);
        if (!issue.isEmpty()) maintenance.save(new MaintenanceTask(a.getMachineId(), issue, "HIGH", "RETURN_CHECK", Instant.now()));
        return settlement.settle(closed.getId(), a, request.damagePaise());
    }

    @Transactional(readOnly = true)
    public List<TransactionRow> transactions() { return ledger.transactions(null); }

    @Transactional(readOnly = true)
    public List<ItemRow> items() { return ledger.items(); }

    /** Open tasks first (high priority, oldest first), then the last 50 finished ones. */
    @Transactional(readOnly = true)
    public List<MaintenanceRow> maintenance() {
        Map<String, EquipmentType> catalogue = catalogue();
        Map<String, TempMachine> fleet = fleet();
        List<MaintenanceTask> open = new ArrayList<>(maintenance.findByStatus("OPEN"));
        open.sort(Comparator.comparing((MaintenanceTask t) -> PRIORITY.getOrDefault(t.getPriority(), 3))
                .thenComparing(MaintenanceTask::getReportedAt));
        List<MaintenanceTask> all = new ArrayList<>(open);
        all.addAll(maintenance.findTop50ByStatusOrderByDoneAtDesc("DONE"));
        return all.stream().map(t -> {
            TempMachine machine = fleet.get(t.getMachineId());
            String typeName = machine == null ? "Machine" : machine.getType();
            EquipmentType type = catalogue.get(typeName);
            return new MaintenanceRow(t.getId(), t.getMachineId(), typeName, type == null ? null : type.getPhotoUrl(),
                    t.getIssue(), t.getPriority(), t.getSource(), t.getStatus(), t.getReportedAt(), t.getDoneAt());
        }).toList();
    }

    @Transactional
    public void maintenanceDone(Long id) {
        MaintenanceTask task = maintenance.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Task not found."));
        if (!"OPEN".equals(task.getStatus())) throw conflict("This task is already done.");
        task.markDone();
        maintenance.save(task);
    }

    /** QR stickers carry "DHARTI:T3" (or just "T3"). */
    static String unitFromQr(String qr) {
        if (qr == null) return null;
        String text = qr.strip().toUpperCase(Locale.ROOT);
        if (text.startsWith("DHARTI:")) text = text.substring(7);
        return text.isEmpty() ? null : text;
    }

    private void requireQr(String qr, String machineId) {
        String unit = unitFromQr(qr);
        if (unit == null) throw bad("Scan the QR sticker on the machine.");
        if (!unit.equalsIgnoreCase(machineId)) throw conflict("Scanned " + unit + ", but this is unit " + machineId + ".");
    }

    private void requireVideo(UUID videoId) {
        if (videoId != null && !videos.existsById(videoId)) throw bad("Inspection video not found. Upload it again.");
    }

    private RentalCard card(ActiveEquipment a, Map<String, TempMachine> fleet, Map<String, EquipmentType> catalogue, Instant now) {
        TempMachine machine = fleet.get(a.getMachineId());
        String typeName = machine == null ? "Machine" : machine.getType();
        EquipmentType type = catalogue.get(typeName);
        long total = Math.max(1, Duration.between(a.getStartedAt(), a.getDueAt()).toSeconds());
        long used = Math.max(0, Duration.between(a.getStartedAt(), now).toSeconds());
        int progress = (int) Math.min(100, used * 100 / total);
        long minutesLeft = Duration.between(now, a.getDueAt()).toMinutes();
        return new RentalCard(a.getId(), a.getMachineId(), typeName, type == null ? null : type.getPhotoUrl(),
                a.getFarmerName(), a.getFarmerPhone(), a.getVillage(), a.getStartedAt(), a.getDueAt(),
                progress, now.isAfter(a.getDueAt()), minutesLeft, type == null ? 0 : type.getRatePaisePerHour());
    }

    private List<TempBooking> waitingBookings(LocalDate from, LocalDate to) {
        Set<Long> out = active.findByStatus(ActiveEquipment.OUT).stream().map(ActiveEquipment::getBookingId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        return bookings.findByDayBetweenAndStatusNot(from, to, "CANCELLED").stream()
                .filter(b -> WAITING.contains(b.getStatus()) && !out.contains(b.getId()))
                .toList();
    }

    private Set<String> brokenIds() {
        return maintenance.findByStatus("OPEN").stream().map(MaintenanceTask::getMachineId).collect(Collectors.toSet());
    }

    private Map<String, EquipmentType> catalogue() {
        return types.findAll().stream().collect(Collectors.toMap(EquipmentType::getType, Function.identity()));
    }

    private Map<String, TempMachine> fleet() {
        return machines.findAll().stream().collect(Collectors.toMap(TempMachine::getId, Function.identity()));
    }

    private static int count(List<UnitState> units, String state) {
        return (int) units.stream().filter(u -> u.state().equals(state)).count();
    }

    /** T2 before T10: letters first, then the number. */
    static int unitOrder(String a, String b) {
        String pa = a.replaceAll("\\d", ""), pb = b.replaceAll("\\d", "");
        if (!pa.equals(pb)) return pa.compareTo(pb);
        String na = a.replaceAll("\\D", ""), nb = b.replaceAll("\\D", "");
        return Integer.compare(na.isEmpty() ? 0 : Integer.parseInt(na), nb.isEmpty() ? 0 : Integer.parseInt(nb));
    }

    private static ResponseStatusException conflict(String message) { return new ResponseStatusException(HttpStatus.CONFLICT, message); }
    private static ResponseStatusException bad(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, message); }
}
