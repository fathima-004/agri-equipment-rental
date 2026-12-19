package com.dharti360.api.farmerportal.service;

import com.dharti360.api.call.model.*;
import com.dharti360.api.call.repository.*;
import com.dharti360.api.farmer.model.Farmer;
import com.dharti360.api.farmer.repository.FarmerRepository;
import com.dharti360.api.farmerportal.model.*;
import com.dharti360.api.farmerportal.repository.*;
import com.dharti360.api.farmerportal.view.PortalViews.*;
import com.dharti360.api.login.view.AccountView;
import com.dharti360.api.staff.model.*;
import com.dharti360.api.staff.repository.EquipmentTypeRepository;
import com.dharti360.api.tempdata.model.*;
import com.dharti360.api.tempdata.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import java.time.*;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class FarmerPortalService {
    /** A day's booking is priced as 8 working hours at the hourly rate. */
    public static final int DAY_HOURS = 8;
    private static final int MAX_DAYS_AHEAD = 60;
    private static final Set<String> PLANS = Set.of("FULL", "EMI");
    private static final Set<String> CATEGORIES = Set.of("BREAKDOWN", "OPERATOR_ABSENT", "WRONG_BILL", "OTHER");
    private static final Set<String> WAITING = Set.of("BOOKED", "CONFIRMED");

    private final FarmerRepository farmers;
    private final PortalLinkRepository links;
    private final TempFarmerRepository tempFarmers;
    private final TempMachineRepository machines;
    private final EquipmentTypeRepository types;
    private final PortalBookingQueries bookings;
    private final PortalBookingRepository portalBookings;
    private final PortalRentalQueries rentals;
    private final PortalComplaintQueries myComplaints;
    private final ComplaintRepository complaints;
    private final CallbackRepository callbacks;
    private final Availability availability;
    private final BookingDesk desk;
    private final TransactionTemplate tx;

    public FarmerPortalService(FarmerRepository farmers, PortalLinkRepository links, TempFarmerRepository tempFarmers,
                               TempMachineRepository machines, EquipmentTypeRepository types, PortalBookingQueries bookings,
                               PortalBookingRepository portalBookings, PortalRentalQueries rentals,
                               PortalComplaintQueries myComplaints, ComplaintRepository complaints,
                               CallbackRepository callbacks, Availability availability, BookingDesk desk,
                               PlatformTransactionManager transactions) {
        this.farmers = farmers; this.links = links; this.tempFarmers = tempFarmers; this.machines = machines;
        this.types = types; this.bookings = bookings; this.portalBookings = portalBookings; this.rentals = rentals;
        this.myComplaints = myComplaints; this.complaints = complaints; this.callbacks = callbacks;
        this.availability = availability; this.desk = desk; this.tx = new TransactionTemplate(transactions);
    }

    /** The farmer as the booking tables know them. */
    record Me(String id, String phone, String language) {}

    public Home home(AccountView account) {
        Optional<Me> me = me(account, false);
        LocalDate today = Availability.today();
        Map<String, EquipmentType> catalogue = catalogue();
        Map<String, String> typeOf = typeOf();
        List<TempBooking> mine = me.map(m -> bookings.findByFarmerIdOrderByDayDesc(m.id())).orElse(List.of());
        Map<Long, Rental> rentalOf = rentalsFor(mine);
        Instant now = Instant.now();

        List<MyMachine> withMe = rentalOf.values().stream().filter(r -> "OUT".equals(r.getStatus()))
                .sorted(Comparator.comparing(Rental::getDueAt))
                .map(r -> {
                    String type = typeOf.getOrDefault(r.getMachineId(), "Machine");
                    long total = Math.max(1, Duration.between(r.getStartedAt(), r.getDueAt()).toSeconds());
                    long used = Math.max(0, Duration.between(r.getStartedAt(), now).toSeconds());
                    return new MyMachine(r.getBookingId(), r.getId(), r.getMachineId(), type, photo(catalogue, type),
                            null, "OUT", r.getStartedAt(), r.getDueAt(), (int) Math.min(100, used * 100 / total),
                            now.isAfter(r.getDueAt()));
                }).toList();
        List<MyMachine> upcoming = mine.stream()
                .filter(b -> WAITING.contains(b.getStatus()) && !b.getDay().isBefore(today) && !rentalOf.containsKey(b.getId()))
                .sorted(Comparator.comparing(TempBooking::getDay))
                .map(b -> {
                    String type = typeOf.getOrDefault(b.getMachineId(), "Machine");
                    return new MyMachine(b.getId(), null, b.getMachineId(), type, photo(catalogue, type), b.getDay(),
                            b.getStatus(), null, null, 0, false);
                }).toList();

        List<Machine> list = types.findAllByOrderBySortOrderAsc().stream().map(t -> new Machine(t.getType(), t.getNameHi(),
                t.getPhotoUrl(), t.getDescription(), t.getSpecs(), t.isRequiresOperator(), t.getRatePaisePerHour(),
                t.getRatePaisePerHour() * DAY_HOURS, t.getDepositPaise(), machines.findByTypeOrderById(t.getType()).size(),
                availability.freeUnits(t.getType(), today).size())).toList();
        return new Home(me.isPresent() || profileComplete(account), withMe, upcoming, list);
    }

    /** Free units per day for the next `days` days, for the date picker. */
    public List<DayFree> availability(String type, int days) {
        requireType(type);
        LocalDate from = Availability.today();
        int span = Math.max(1, Math.min(days, MAX_DAYS_AHEAD));
        return availability.freeCounts(type, from, from.plusDays(span - 1)).entrySet().stream()
                .map(e -> new DayFree(e.getKey(), e.getValue())).toList();
    }

    public Booked book(AccountView account, BookingRequest request) {
        if (request == null || request.type() == null || request.day() == null) throw bad("Choose a machine and a day.");
        EquipmentType type = requireType(request.type());
        LocalDate today = Availability.today();
        if (request.day().isBefore(today) || request.day().isAfter(today.plusDays(MAX_DAYS_AHEAD))) {
            throw bad("Pick a day from today up to " + MAX_DAYS_AHEAD + " days ahead.");
        }
        String plan = request.plan() == null ? "" : request.plan().toUpperCase(Locale.ROOT);
        if (!PLANS.contains(plan)) throw bad("Choose pay in full or EMI.");
        Me me = me(account, true).orElseThrow();
        long amount = type.getRatePaisePerHour() * DAY_HOURS;
        BookingDesk.Reservation reservation = desk.reserve(me.id(), type.getType(), request.day(), plan, amount);
        return new Booked(reservation.bookingId(), reservation.machineId(), type.getType(), request.day(), plan, amount);
    }

    public List<HistoryRow> history(AccountView account) {
        Optional<Me> me = me(account, false);
        if (me.isEmpty()) return List.of();
        List<TempBooking> mine = bookings.findByFarmerIdOrderByDayDesc(me.get().id());
        Map<Long, Rental> rentalOf = rentalsFor(mine);
        Map<Long, PortalBooking> plans = portalBookings.findAllById(mine.stream().map(TempBooking::getId).toList()).stream()
                .collect(Collectors.toMap(PortalBooking::getBookingId, Function.identity()));
        Map<String, EquipmentType> catalogue = catalogue();
        Map<String, String> typeOf = typeOf();
        return mine.stream().map(b -> {
            String type = typeOf.getOrDefault(b.getMachineId(), "Machine");
            PortalBooking plan = plans.get(b.getId());
            Rental rental = rentalOf.get(b.getId());
            return new HistoryRow(b.getId(), b.getMachineId(), type, photo(catalogue, type), b.getDay(), b.getStatus(),
                    b.getSource(), plan == null ? null : plan.getPaymentPlan(), plan == null ? null : plan.getAmountPaise(),
                    rental == null ? null : rental.getStartedAt(), rental == null ? null : rental.getReturnedAt());
        }).toList();
    }

    public List<ComplaintRow> complaints(AccountView account) {
        return me(account, false).map(m -> myComplaints.findTop50ByFarmerIdOrderByCreatedAtDesc(m.id()).stream()
                .map(c -> new ComplaintRow(c.getId(), c.getCategory(), c.getMachineId(), c.getDescription(), c.getSource(),
                        c.getStatus(), c.getCreatedAt())).toList()).orElse(List.of());
    }

    /** Saves the complaint in call_complaints (staff see it) and queues an officer call-back, like the phone line. */
    public ComplaintRow complain(AccountView account, ComplaintRequest request) {
        if (request == null) throw bad("Tell us what went wrong.");
        String category = request.category() == null ? "" : request.category().toUpperCase(Locale.ROOT);
        if (!CATEGORIES.contains(category)) throw bad("Choose what the problem is about.");
        String text = request.description() == null ? "" : request.description().strip();
        if (text.length() < 5) throw bad("Describe the problem in a few words.");
        if (text.length() > 500) throw bad("Keep it under 500 characters.");
        String unit = request.machineId() == null || request.machineId().isBlank() ? null : request.machineId().strip().toUpperCase(Locale.ROOT);
        if (unit != null && !machines.existsById(unit)) throw bad("Unknown machine " + unit + ".");
        Me me = me(account, true).orElseThrow();
        return tx.execute(status -> {
            Complaint saved = complaints.save(Complaint.fromApp(UUID.randomUUID().toString(), me.id(), me.phone(),
                    me.language(), category, text, unit));
            callbacks.save(new Callback(me.phone(), me.id(), "COMPLAINT", saved.getId(), "app-complaint:" + saved.getId()));
            return new ComplaintRow(saved.getId(), saved.getCategory(), saved.getMachineId(), saved.getDescription(),
                    saved.getSource(), saved.getStatus(), saved.getCreatedAt());
        });
    }

    /**
     * Finds (or, when required, creates once) the booking-table farmer id for this account. Linking is by account,
     * never by phone number: a phone typed into a profile is not verified, so it must not unlock someone's history.
     */
    private Optional<Me> me(AccountView account, boolean required) {
        Farmer farmer = farmers.findByAccountId(account.id())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Farmer profile not found."));
        Optional<PortalLink> link = links.findById(farmer.getFarmerId());
        if (link.isEmpty()) {
            if (!required) return Optional.empty();
            if (!farmer.isComplete()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Complete your profile (phone and village) first.");
            link = Optional.of(createLink(account, farmer));
        }
        return Optional.of(new Me(link.get().getTempFarmerId(), farmer.getPhone(), language(farmer.getPreferredLanguage())));
    }

    private synchronized PortalLink createLink(AccountView account, Farmer farmer) {
        return tx.execute(status -> links.findById(farmer.getFarmerId()).orElseGet(() -> {
            String id = "W" + farmer.getFarmerId();
            String village = farmer.getVillage().length() > 60 ? farmer.getVillage().substring(0, 60) : farmer.getVillage();
            if (!tempFarmers.existsById(id)) tempFarmers.save(new TempFarmer(id, account.name(), account.name(), farmer.getPhone(), village));
            return links.save(new PortalLink(farmer.getFarmerId(), id));
        }));
    }

    private boolean profileComplete(AccountView account) {
        return farmers.findByAccountId(account.id()).map(Farmer::isComplete).orElse(false);
    }

    private static String language(String preferred) {
        return "hi".equals(preferred) || "ml".equals(preferred) ? preferred : "en";
    }

    private Map<Long, Rental> rentalsFor(List<TempBooking> mine) {
        if (mine.isEmpty()) return Map.of();
        return rentals.findByBookingIdIn(mine.stream().map(TempBooking::getId).toList()).stream()
                .collect(Collectors.toMap(Rental::getBookingId, Function.identity(), (a, b) -> a.getStartedAt().isAfter(b.getStartedAt()) ? a : b));
    }

    private EquipmentType requireType(String type) {
        return types.findById(type).orElseThrow(() -> bad("Unknown machine type."));
    }

    private Map<String, EquipmentType> catalogue() {
        return types.findAll().stream().collect(Collectors.toMap(EquipmentType::getType, Function.identity()));
    }

    private Map<String, String> typeOf() {
        return machines.findAll().stream().collect(Collectors.toMap(TempMachine::getId, TempMachine::getType));
    }

    private static String photo(Map<String, EquipmentType> catalogue, String type) {
        EquipmentType t = catalogue.get(type);
        return t == null ? null : t.getPhotoUrl();
    }

    private static ResponseStatusException bad(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, message); }
}
