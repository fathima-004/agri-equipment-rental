package com.dharti360.api.staff.service;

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

@Service
public class StaffService {
    static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final Set<String> WAITING = Set.of("BOOKED", "CONFIRMED");
    private static final Map<String, Integer> PRIORITY = Map.of("HIGH", 0, "MEDIUM", 1, "LOW", 2);

    private final EquipmentTypeRepository types;
    private final RentalRepository rentals;
    private final MaintenanceRepository maintenance;
    private final TempMachineRepository machines;
    private final TempBookingRepository bookings;
    private final TempFarmerRepository farmers;
    private final VideoInspectionRepository videos;
    private final Clock clock;

    public StaffService(EquipmentTypeRepository types, RentalRepository rentals, MaintenanceRepository maintenance,
                        TempMachineRepository machines, TempBookingRepository bookings, TempFarmerRepository farmers,
                        VideoInspectionRepository videos) {
        this.types = types; this.rentals = rentals; this.maintenance = maintenance; this.machines = machines;
        this.bookings = bookings; this.farmers = farmers; this.videos = videos;
        this.clock = Clock.systemUTC();
    }

    @Transactional(readOnly = true)
    public StaffHome home() {
        Instant now = clock.instant();
        Map<String, EquipmentType> catalogue = catalogue();
        Map<String, TempMachine> fleet = fleet();
        List<Rental> out = rentals.findByStatus("OUT");
        Set<String> outIds = out.stream().map(Rental::getMachineId).collect(Collectors.toSet());
        Set<String> brokenIds = brokenIds();
        Set<String> bookedToday = waitingBookings(LocalDate.now(IST), LocalDate.now(IST)).stream()
                .map(TempBooking::getMachineId).collect(Collectors.toSet());

        List<RentalCard> cards = out.stream().map(r -> card(r, fleet, catalogue, now))
                .sorted(Comparator.comparingInt(RentalCard::progress).reversed()
                        .thenComparing(RentalCard::dueAt))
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

    /** Bookings from today on that the farmer has not collected yet, earliest first. */
    @Transactional(readOnly = true)
    public List<BookingRow> bookings() {
        LocalDate today = LocalDate.now(IST);
        Map<String, EquipmentType> catalogue = catalogue();
        Map<String, TempMachine> fleet = fleet();
        Map<String, TempFarmer> people = farmers.findAll().stream()
                .collect(Collectors.toMap(TempFarmer::getId, Function.identity()));
        Set<String> outIds = rentals.findByStatus("OUT").stream().map(Rental::getMachineId).collect(Collectors.toSet());
        Set<String> brokenIds = brokenIds();
        return waitingBookings(today, today.plusDays(30)).stream()
                .sorted(Comparator.comparing(TempBooking::getDay).thenComparing(TempBooking::getMachineId, StaffService::unitOrder))
                .map(b -> {
                    TempMachine machine = fleet.get(b.getMachineId());
                    String typeName = machine == null ? "Machine" : machine.getType();
                    EquipmentType type = catalogue.get(typeName);
                    TempFarmer farmer = people.get(b.getFarmerId());
                    String blocked = b.getDay().isAfter(today) ? "Booked for a later day"
                            : outIds.contains(b.getMachineId()) ? "Unit is still out with another farmer"
                            : brokenIds.contains(b.getMachineId()) ? "Unit is in maintenance" : null;
                    return new BookingRow(b.getId(), b.getMachineId(), typeName, type == null ? null : type.getPhotoUrl(),
                            b.getDay(), b.getStatus(), b.getSource(), b.getFarmerId(),
                            farmer == null ? "Farmer " + b.getFarmerId() : farmer.getName(),
                            farmer == null ? null : farmer.getPhone(), farmer == null ? null : farmer.getVillage(), blocked);
                })
                .toList();
    }

    /** The farmer collects a booked unit: the QR must match the unit and the unit must be free. */
    @Transactional
    public RentalCard handOver(Long bookingId, Handover request) {
        TempBooking booking = bookings.findById(bookingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found."));
        if (!WAITING.contains(booking.getStatus()) || rentals.existsByBookingId(bookingId)) {
            throw conflict("This booking has already been collected or closed.");
        }
        if (booking.getDay().isAfter(LocalDate.now(IST))) throw conflict("This booking is for " + booking.getDay() + ".");
        requireQr(request == null ? null : request.qr(), booking.getMachineId());
        requireVideo(request.videoId());
        if (rentals.existsByMachineIdAndStatus(booking.getMachineId(), "OUT")) throw conflict("Unit " + booking.getMachineId() + " is still out.");
        if (maintenance.existsByMachineIdAndStatus(booking.getMachineId(), "OPEN")) throw conflict("Unit " + booking.getMachineId() + " is in maintenance.");
        int hours = request.hours() == null ? 8 : request.hours();
        if (hours < 1 || hours > 72) throw bad("Rental length must be 1 to 72 hours.");
        TempFarmer farmer = farmers.findById(booking.getFarmerId()).orElse(null);
        Instant now = clock.instant();
        Rental rental = rentals.save(new Rental(booking.getMachineId(), bookingId,
                farmer == null ? "Farmer " + booking.getFarmerId() : farmer.getName(),
                farmer == null ? "0000000000" : farmer.getPhone(), farmer == null ? null : farmer.getVillage(),
                now, now.plus(Duration.ofHours(hours)), request.videoId()));
        booking.setStatus("ON_THE_WAY");
        bookings.save(booking);
        return card(rental, fleet(), catalogue(), now);
    }

    /** The unit comes back: QR must match. A problem found in the check opens a maintenance task. */
    @Transactional
    public void returnUnit(Long rentalId, Return request) {
        Rental rental = rentals.findById(rentalId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Rental not found."));
        if (!"OUT".equals(rental.getStatus())) throw conflict("This unit has already been returned.");
        requireQr(request == null ? null : request.qr(), rental.getMachineId());
        requireVideo(request.videoId());
        rental.markReturned(request.videoId());
        rentals.save(rental);
        String issue = request.issue() == null ? "" : request.issue().strip();
        if (!issue.isEmpty()) {
            if (issue.length() > 200) throw bad("Issue must be 200 characters or fewer.");
            maintenance.save(new MaintenanceTask(rental.getMachineId(), issue, "HIGH", "RETURN_CHECK", clock.instant()));
        }
        if (rental.getBookingId() != null) {
            bookings.findById(rental.getBookingId()).ifPresent(b -> { b.setStatus("DONE"); bookings.save(b); });
        }
    }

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

    private RentalCard card(Rental r, Map<String, TempMachine> fleet, Map<String, EquipmentType> catalogue, Instant now) {
        TempMachine machine = fleet.get(r.getMachineId());
        String typeName = machine == null ? "Machine" : machine.getType();
        EquipmentType type = catalogue.get(typeName);
        long total = Math.max(1, Duration.between(r.getStartedAt(), r.getDueAt()).toSeconds());
        long used = Math.max(0, Duration.between(r.getStartedAt(), now).toSeconds());
        int progress = (int) Math.min(100, used * 100 / total);
        long minutesLeft = Duration.between(now, r.getDueAt()).toMinutes();
        return new RentalCard(r.getId(), r.getMachineId(), typeName, type == null ? null : type.getPhotoUrl(),
                r.getFarmerName(), r.getFarmerPhone(), r.getVillage(), r.getStartedAt(), r.getDueAt(),
                progress, now.isAfter(r.getDueAt()), minutesLeft, type == null ? 0 : type.getRatePaisePerHour());
    }

    private List<TempBooking> waitingBookings(LocalDate from, LocalDate to) {
        return bookings.findByDayBetweenAndStatusNot(from, to, "CANCELLED").stream()
                .filter(b -> WAITING.contains(b.getStatus()))
                .filter(b -> !rentals.existsByBookingId(b.getId()))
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
