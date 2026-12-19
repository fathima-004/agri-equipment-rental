package com.dharti360.api.farmerportal.service;

import com.dharti360.api.call.model.*;
import com.dharti360.api.call.repository.*;
import com.dharti360.api.farmerportal.repository.*;
import com.dharti360.api.farmerportal.service.FarmerIdentity.Me;
import com.dharti360.api.farmerportal.view.PortalViews.*;
import com.dharti360.api.login.view.AccountView;
import com.dharti360.api.payment.model.*;
import com.dharti360.api.payment.repository.*;
import com.dharti360.api.payment.service.*;
import com.dharti360.api.payment.view.PaymentViews.*;
import com.dharti360.api.staff.model.EquipmentType;
import com.dharti360.api.staff.repository.EquipmentTypeRepository;
import com.dharti360.api.tempdata.model.*;
import com.dharti360.api.tempdata.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
    private static final Logger log = LoggerFactory.getLogger(FarmerPortalService.class);
    private static final int MAX_DAYS_AHEAD = 60;
    private static final Set<String> CATEGORIES = Set.of("BREAKDOWN", "OPERATOR_ABSENT", "WRONG_BILL", "OTHER");

    private final FarmerIdentity identity;
    private final TempMachineRepository machines;
    private final EquipmentTypeRepository types;
    private final PortalBookingQueries bookings;
    private final ActiveEquipmentRepository active;
    private final RentalOrderRepository orders;
    private final PaymentService payments;
    private final RentalLedger ledger;
    private final PortalComplaintQueries myComplaints;
    private final ComplaintRepository complaints;
    private final CallbackRepository callbacks;
    private final Availability availability;
    private final BookingDesk desk;
    private final TransactionTemplate tx;

    public FarmerPortalService(FarmerIdentity identity, TempMachineRepository machines, EquipmentTypeRepository types,
                               PortalBookingQueries bookings, ActiveEquipmentRepository active, RentalOrderRepository orders,
                               PaymentService payments, RentalLedger ledger, PortalComplaintQueries myComplaints,
                               ComplaintRepository complaints, CallbackRepository callbacks, Availability availability,
                               BookingDesk desk, PlatformTransactionManager transactions) {
        this.identity = identity; this.machines = machines; this.types = types; this.bookings = bookings; this.active = active;
        this.orders = orders; this.payments = payments; this.ledger = ledger; this.myComplaints = myComplaints;
        this.complaints = complaints; this.callbacks = callbacks; this.availability = availability; this.desk = desk;
        this.tx = new TransactionTemplate(transactions);
    }

    public Home home(AccountView account) {
        Optional<Me> me = identity.find(account);
        LocalDate today = Availability.today();
        Map<String, EquipmentType> catalogue = catalogue();
        Map<String, String> typeOf = typeOf();
        Instant now = Instant.now();
        List<MyMachine> withMe = new ArrayList<>(), upcoming = new ArrayList<>();
        if (me.isPresent()) {
            for (ActiveEquipment a : active.findByFarmerId(me.get().id())) {
                String type = typeOf.getOrDefault(a.getMachineId(), "Machine");
                if (ActiveEquipment.OUT.equals(a.getStatus())) {
                    long total = Math.max(1, Duration.between(a.getStartedAt(), a.getDueAt()).toSeconds());
                    long used = Math.max(0, Duration.between(a.getStartedAt(), now).toSeconds());
                    withMe.add(new MyMachine(a.getId(), a.getOrderId(), null, a.getMachineId(), type, photo(catalogue, type),
                            a.getRentalDay(), "OUT", a.getStartedAt(), a.getDueAt(), null,
                            (int) Math.min(100, used * 100 / total), now.isAfter(a.getDueAt())));
                } else {
                    upcoming.add(new MyMachine(a.getId(), a.getOrderId(), null, a.getMachineId(), type, photo(catalogue, type),
                            a.getRentalDay(), "PAID", null, null, null, 0, false));
                }
            }
            for (RentalOrder o : orders.findByFarmerIdAndStatus(me.get().id(), RentalOrder.AWAITING_PAYMENT)) {
                upcoming.add(new MyMachine(null, o.getId(), payments.firstPayment(o.getId()).getId(), o.getMachineId(),
                        o.getMachineType(), photo(catalogue, o.getMachineType()), o.getRentalDay(), RentalOrder.AWAITING_PAYMENT,
                        null, null, o.getHoldExpiresAt(), 0, false));
            }
        }
        withMe.sort(Comparator.comparing(MyMachine::dueAt));
        upcoming.sort(Comparator.comparing(MyMachine::day));
        List<Machine> list = types.findAllByOrderBySortOrderAsc().stream().map(t -> new Machine(t.getType(), t.getNameHi(),
                t.getPhotoUrl(), t.getDescription(), t.getSpecs(), t.isRequiresOperator(), t.getRatePaisePerHour(),
                t.getRatePaisePerHour() * PaymentService.DAY_HOURS, t.getDepositPaise(), machines.findByTypeOrderById(t.getType()).size(),
                availability.freeUnits(t.getType(), today).size())).toList();
        return new Home(me.isPresent() || identity.profileComplete(account), withMe, upcoming, list);
    }

    /** Free units per day for the next `days` days, for the date picker. */
    public List<DayFree> availability(String type, int days) {
        requireType(type);
        LocalDate from = Availability.today();
        int span = Math.max(1, Math.min(days, MAX_DAYS_AHEAD));
        return availability.freeCounts(type, from, from.plusDays(span - 1)).entrySet().stream()
                .map(e -> new DayFree(e.getKey(), e.getValue())).toList();
    }

    /**
     * Holds a unit (under the booking mutex), opens the order and its instalments in the same transaction, then
     * opens the provider checkout. The same Idempotency-Key always returns the same order: a double tap or a
     * retried request can never hold two units or charge twice.
     */
    public CheckoutView book(AccountView account, BookingRequest request, String idempotencyKey) {
        if (request == null || request.type() == null || request.day() == null) throw bad("Choose a machine and a day.");
        EquipmentType type = requireType(request.type());
        LocalDate today = Availability.today();
        if (request.day().isBefore(today) || request.day().isAfter(today.plusDays(MAX_DAYS_AHEAD))) {
            throw bad("Pick a day from today up to " + MAX_DAYS_AHEAD + " days ahead.");
        }
        String plan = request.plan() == null ? "" : request.plan().toUpperCase(Locale.ROOT);
        if (!plan.equals("FULL") && !plan.equals("EMI")) throw bad("Choose pay in full or EMI.");
        if (idempotencyKey != null && !idempotencyKey.matches("[A-Za-z0-9_-]{8,64}")) throw bad("Bad Idempotency-Key.");
        Me me = identity.require(account);
        String key = idempotencyKey == null ? null : me.id() + ":" + idempotencyKey;
        if (key != null) {
            Optional<Payment> seen = payments.byIdempotencyKey(key);
            if (seen.isPresent()) return open(seen.get().getId());
        }
        Long orderId;
        try {
            orderId = desk.reserve(me.id(), type.getType(), request.day(), "APP",
                    r -> payments.openOrder(r.bookingId(), me.id(), r.machineId(), type.getType(), request.day(), plan, "APP", key).getId());
        } catch (ResponseStatusException conflict) {
            Optional<Payment> raced = key == null ? Optional.empty() : payments.byIdempotencyKey(key);
            if (raced.isPresent()) return open(raced.get().getId());
            throw conflict;
        }
        return open(payments.firstPayment(orderId).getId());
    }

    private CheckoutView open(UUID paymentId) {
        try {
            return payments.startCheckout(paymentId);
        } catch (ResponseStatusException e) {
            throw e;
        } catch (RuntimeException providerDown) {
            // The unit stays held; the payment page retries opening the checkout.
            log.warn("Could not open checkout for {}: {}", paymentId, providerDown.getMessage());
            return payments.checkout(paymentId);
        }
    }

    public History history(AccountView account) {
        Optional<Me> me = identity.find(account);
        if (me.isEmpty()) return new History(List.of(), List.of());
        List<OrderRow> orderRows = ledger.orders(me.get().id());
        Set<Long> ordered = orderRows.stream().map(OrderRow::bookingId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<String, EquipmentType> catalogue = catalogue();
        Map<String, String> typeOf = typeOf();
        List<OtherBooking> others = bookings.findByFarmerIdOrderByDayDesc(me.get().id()).stream()
                .filter(b -> !ordered.contains(b.getId()))
                .map(b -> {
                    String type = typeOf.getOrDefault(b.getMachineId(), "Machine");
                    return new OtherBooking(b.getId(), b.getMachineId(), type, photo(catalogue, type), b.getDay(), b.getStatus(), b.getSource());
                }).toList();
        return new History(orderRows, others);
    }

    public List<TransactionRow> transactions(AccountView account) {
        return identity.find(account).map(me -> ledger.transactions(me.id())).orElse(List.of());
    }

    public List<ComplaintRow> complaints(AccountView account) {
        return identity.find(account).map(m -> myComplaints.findTop50ByFarmerIdOrderByCreatedAtDesc(m.id()).stream()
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
        Me me = identity.require(account);
        return tx.execute(status -> {
            Complaint saved = complaints.save(Complaint.fromApp(UUID.randomUUID().toString(), me.id(), me.phone(),
                    me.language(), category, text, unit));
            callbacks.save(new Callback(me.phone(), me.id(), "COMPLAINT", saved.getId(), "app-complaint:" + saved.getId()));
            return new ComplaintRow(saved.getId(), saved.getCategory(), saved.getMachineId(), saved.getDescription(),
                    saved.getSource(), saved.getStatus(), saved.getCreatedAt());
        });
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
