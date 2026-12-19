package com.dharti360.api.payment.service;

import com.dharti360.api.payment.gateway.*;
import com.dharti360.api.payment.gateway.PaymentGateway.GatewayEvent;
import com.dharti360.api.payment.model.*;
import com.dharti360.api.payment.repository.*;
import com.dharti360.api.payment.view.PaymentViews.*;
import com.dharti360.api.staff.model.EquipmentType;
import com.dharti360.api.staff.repository.EquipmentTypeRepository;
import com.dharti360.api.tempdata.model.*;
import com.dharti360.api.tempdata.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import java.time.*;
import java.util.*;

/**
 * Payment rules this class keeps:
 * - Amounts are worked out here from the catalogue, in integer paise. The browser never sends an amount.
 * - An order is paid only when the provider says so through a signed webhook or a signed browser callback,
 *   both verified here. A redirect alone proves nothing.
 * - Settling locks the payment and order rows (SELECT ... FOR UPDATE), so webhook, browser callback and the
 *   expiry job cannot both act on one payment. SUCCEEDED and EXPIRED are terminal.
 * - Each provider event id is stored once; a replayed webhook changes nothing.
 * - The provider amount and currency must match ours, or nothing is marked paid.
 * - No network call is made while a transaction or row lock is held.
 * - Money that arrives after a hold expired is never dropped: the order becomes REFUND_DUE for staff.
 * - Card and UPI details never reach this server; the provider's checkout collects them.
 */
@Service
public class PaymentService {
    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);
    public static final Duration HOLD = Duration.ofMinutes(15);
    public static final int EMI_INSTALMENTS = 3;
    public static final int DAY_HOURS = 8;
    public static final String COUNTER = "COUNTER";
    private static final Set<String> COUNTER_METHODS = Set.of("CASH", "UPI_QR", "CARD_POS");

    private final RentalOrderRepository orders;
    private final OrderEventRepository orderEvents;
    private final PaymentRepository payments;
    private final PaymentEventRepository paymentEvents;
    private final ActiveEquipmentRepository active;
    private final TempBookingRepository bookings;
    private final TempFarmerRepository farmers;
    private final TempMachineRepository machines;
    private final EquipmentTypeRepository types;
    private final Gateways gateways;
    private final SandboxGateway sandbox;
    private final TransactionTemplate tx;

    public PaymentService(RentalOrderRepository orders, OrderEventRepository orderEvents, PaymentRepository payments,
                          PaymentEventRepository paymentEvents, ActiveEquipmentRepository active,
                          TempBookingRepository bookings, TempFarmerRepository farmers, TempMachineRepository machines,
                          EquipmentTypeRepository types, Gateways gateways, SandboxGateway sandbox,
                          PlatformTransactionManager transactions) {
        this.orders = orders; this.orderEvents = orderEvents; this.payments = payments; this.paymentEvents = paymentEvents;
        this.active = active; this.bookings = bookings; this.farmers = farmers; this.machines = machines;
        this.types = types; this.gateways = gateways; this.sandbox = sandbox; this.tx = new TransactionTemplate(transactions);
    }

    /** Price of one rental day of a type: 8 working hours at the hourly rate. */
    public long dayPrice(String type) {
        return types.findById(type).map(EquipmentType::getRatePaisePerHour)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown machine type.")) * DAY_HOURS;
    }

    public static long groupPrice(long dayPrice, int discountPercent) {
        return dayPrice - dayPrice * discountPercent / 100;
    }

    /** Releases a held, unpaid order now (used when a group booking cannot be completed). */
    public void release(Long orderId) {
        tx.executeWithoutResult(status -> expire(orderId));
    }

    /** FULL = one payment; EMI = three, the first carrying any odd paise so the parts add up exactly. */
    static long[] split(long total, String plan) {
        if (!"EMI".equals(plan)) return new long[]{total};
        long part = total / EMI_INSTALMENTS;
        return new long[]{total - part * (EMI_INSTALMENTS - 1), part, part};
    }

    /**
     * Opens an order with its instalments for a booking that was just held. Must run inside the transaction that
     * inserted the booking, so a held unit always has an order and an order always has its hold.
     */
    public RentalOrder openOrder(Long bookingId, String farmerId, String machineId, String type, LocalDate day,
                                 String plan, String channel, String idempotencyKey) {
        return openOrder(bookingId, farmerId, machineId, type, day, plan, channel, idempotencyKey, null, 0);
    }

    /** Group orders carry the group id and the group rate (a percentage off the day price, fixed at booking). */
    public RentalOrder openOrder(Long bookingId, String farmerId, String machineId, String type, LocalDate day,
                                 String plan, String channel, String idempotencyKey, Long groupBookingId, int discountPercent) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) throw new IllegalStateException("openOrder needs the booking transaction");
        long total = groupPrice(dayPrice(type), discountPercent);
        Instant hold = "APP".equals(channel) ? Instant.now().plus(HOLD) : null;
        RentalOrder order = orders.saveAndFlush(new RentalOrder(bookingId, farmerId, machineId, type, day, plan, channel, total, hold)
                .inGroup(groupBookingId));
        note(order, RentalOrder.AWAITING_PAYMENT, "Unit " + machineId + " held for " + day
                + (hold == null ? "" : ", for 15 minutes") + ". " + ("EMI".equals(plan) ? "EMI in 3 parts" : "Pay in full") + ", " + rupees(total) + ".");
        long[] parts = split(total, plan);
        for (int i = 0; i < parts.length; i++) {
            LocalDate due = i == 0 ? LocalDate.now(ZoneId.of("Asia/Kolkata")) : day.plusDays(30L * i);
            payments.save(new Payment(order.getId(), i + 1, parts.length, parts[i], Payment.SCHEDULED, due,
                    i == 0 ? idempotencyKey : null));
        }
        payments.flush();
        return order;
    }

    public Payment firstPayment(Long orderId) {
        return payments.findByOrderIdOrderByInstalmentNo(orderId).get(0);
    }

    public Optional<Payment> byIdempotencyKey(String key) { return payments.findByIdempotencyKey(key); }

    public Payment payment(UUID id) {
        return payments.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found."));
    }

    public RentalOrder order(Long id) {
        return orders.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found."));
    }

    /** Opens (or re-opens) the online provider's checkout for one instalment. Safe to call repeatedly. */
    public CheckoutView startCheckout(UUID paymentId) {
        PaymentGateway gateway = gateways.online();
        Payment opened = tx.execute(status -> {
            Payment p = payments.lock(paymentId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found."));
            if (p.isTerminal()) return p;
            RentalOrder order = orders.findById(p.getOrderId()).orElseThrow();
            if (p.getInstalmentNo() > 1 && RentalOrder.AWAITING_PAYMENT.equals(order.getStatus())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Pay the first instalment first.");
            }
            if (p.getProvider() != null && !gateway.name().equals(p.getProvider()) && p.getProviderOrderId() != null) return p;
            p.open(gateway.name());
            return payments.save(p);
        });
        if (!opened.isTerminal() && opened.getProviderOrderId() == null) {
            RentalOrder order = order(opened.getOrderId());
            String providerOrderId = gateway.createOrder(opened.getId(), opened.getAmountPaise(), opened.getCurrency(), description(order, opened));
            tx.executeWithoutResult(status -> {
                Payment p = payments.lock(paymentId).orElseThrow();
                if (p.getProviderOrderId() == null) { p.attachProviderOrder(providerOrderId); payments.save(p); }
            });
        }
        return checkout(paymentId);
    }

    public CheckoutView checkout(UUID paymentId) {
        Payment p = payment(paymentId);
        RentalOrder o = order(p.getOrderId());
        Map<String, String> params = Map.of();
        if (!p.isTerminal() && p.getProviderOrderId() != null) {
            params = gateways.byName(p.getProvider()).map(g -> g.checkoutParams(p.getProviderOrderId(), p.getAmountPaise(),
                    p.getCurrency(), description(o, p))).orElse(Map.of());
        }
        return new CheckoutView(p.getId(), o.getId(), p.getStatus(), o.getStatus(), p.getProvider(), p.getAmountPaise(),
                p.getCurrency(), p.getProviderOrderId(), params, o.getHoldExpiresAt(), p.getInstalmentNo(), p.getInstalments(),
                o.getMachineId(), o.getMachineType(), o.getRentalDay(), p.getLastError());
    }

    /** The browser says the provider's checkout succeeded. Believed only if the provider's signature checks out. */
    public CheckoutView confirmFromClient(UUID paymentId, Map<String, String> params) {
        Payment p = payment(paymentId);
        if (p.getProviderOrderId() == null) throw new ResponseStatusException(HttpStatus.CONFLICT, "Checkout was not started.");
        PaymentGateway gateway = gateways.byName(p.getProvider()).orElseThrow();
        String providerPaymentId;
        try {
            providerPaymentId = gateway.verifyClientConfirmation(p.getProviderOrderId(), params == null ? Map.of() : params);
        } catch (PaymentGateway.SignatureException forged) {
            log.warn("Rejected client confirmation for payment {}: {}", paymentId, forged.getMessage());
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Payment could not be verified.");
        }
        tx.execute(status -> settle(paymentId, providerPaymentId, p.getAmountPaise(), p.getCurrency(), "online", null));
        return checkout(paymentId);
    }

    /** A provider webhook. Signature first, then once-only processing by event id. */
    public String handleWebhook(String providerName, byte[] body, Map<String, String> headers) {
        PaymentGateway gateway = gateways.byName(providerName)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown provider."));
        Map<String, String> lower = new HashMap<>();
        headers.forEach((k, v) -> lower.put(k.toLowerCase(Locale.ROOT), v));
        Optional<GatewayEvent> read;
        try {
            read = gateway.readWebhook(body, lower);
        } catch (PaymentGateway.SignatureException forged) {
            log.warn("Rejected {} webhook: {}", gateway.name(), forged.getMessage());
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Bad signature.");
        }
        if (read.isEmpty()) return "IGNORED";
        GatewayEvent e = read.get();
        try {
            return tx.execute(status -> {
                if (paymentEvents.existsByProviderAndEventId(gateway.name(), e.eventId())) return "DUPLICATE";
                Optional<Payment> found = payments.findByProviderAndProviderOrderId(gateway.name(), e.providerOrderId());
                String outcome;
                if (found.isEmpty()) outcome = "UNKNOWN_ORDER";
                else if ("SUCCEEDED".equals(e.type())) outcome = settle(found.get().getId(), e.providerPaymentId(), e.amountPaise(), e.currency(), e.method(), null);
                else outcome = recordFailure(found.get().getId(), e.error());
                paymentEvents.saveAndFlush(new PaymentEvent(gateway.name(), e.eventId(), found.map(Payment::getId).orElse(null),
                        e.type(), outcome));
                return outcome;
            });
        } catch (DataIntegrityViolationException replayed) {
            return "DUPLICATE";   // the same event raced in twice; the first one settled, this one rolled back
        }
    }

    /** Sandbox only: play the provider's part after the farmer taps Pay (signed webhook + signed browser callback). */
    public CheckoutView simulateSandbox(UUID paymentId, boolean success) {
        Payment p = payment(paymentId);
        if (!SandboxGateway.NAME.equals(p.getProvider()) || p.getProviderOrderId() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This payment is not on the test provider.");
        }
        SandboxGateway.Simulation s = sandbox.simulate(p.getProviderOrderId(), p.getAmountPaise(), p.getCurrency(), success, "upi");
        handleWebhook(SandboxGateway.NAME, s.webhookBody(), s.webhookHeaders());
        if (success) return confirmFromClient(paymentId, s.clientParams());
        return checkout(paymentId);
    }

    /** Staff take the money at the counter for a booking that has no paid order yet. */
    public RentalOrder takeCounterPayment(Long bookingId, String plan, String method, String reference) {
        String m = counterMethod(method);
        String p = plan(plan);
        return tx.execute(status -> {
            TempBooking booking = bookings.findById(bookingId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found."));
            if (active.findByBookingId(bookingId).isPresent()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Already paid.");
            RentalOrder order = orders.findFirstByBookingIdOrderByIdDesc(bookingId)
                    .filter(o -> RentalOrder.AWAITING_PAYMENT.equals(o.getStatus()))
                    .orElseGet(() -> openOrder(bookingId, booking.getFarmerId(), booking.getMachineId(),
                            machines.findById(booking.getMachineId()).map(TempMachine::getType).orElseThrow(),
                            booking.getDay(), p, COUNTER, null));
            settleAtCounter(order, m, reference);
            return orders.findById(order.getId()).orElseThrow();
        });
    }

    /** For a booking that was held inside the caller's transaction (walk-in at the counter). */
    public void settleAtCounter(RentalOrder order, String method, String reference) {
        Payment first = payments.findByOrderIdOrderByInstalmentNo(order.getId()).get(0);
        Payment locked = payments.lock(first.getId()).orElseThrow();
        if (!locked.isTerminal()) { locked.open(COUNTER); payments.save(locked); }
        String outcome = settle(first.getId(), "counter_" + UUID.randomUUID(), first.getAmountPaise(), "INR", counterMethod(method),
                reference == null || reference.isBlank() ? null : reference.strip());
        if (!"SETTLED".equals(outcome)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Payment not recorded: " + outcome);
    }

    /**
     * Marks one instalment paid. Caller holds a transaction. Returns SETTLED, DUPLICATE, SECOND_CAPTURE,
     * AMOUNT_MISMATCH or REFUND_DUE.
     */
    String settle(UUID paymentId, String providerPaymentId, long amountPaise, String currency, String method, String reference) {
        Payment p = payments.lock(paymentId).orElseThrow();
        RentalOrder order = orders.lock(p.getOrderId()).orElseThrow();
        if (Payment.SUCCEEDED.equals(p.getStatus())) {
            if (Objects.equals(p.getProviderPaymentId(), providerPaymentId)) return "DUPLICATE";
            note(order, order.getStatus(), "Second capture " + providerPaymentId + " on instalment " + p.getInstalmentNo() + ". Refund it.");
            return "SECOND_CAPTURE";
        }
        if (amountPaise != p.getAmountPaise() || !p.getCurrency().equals(currency)) {
            p.fail("Provider amount " + amountPaise + " " + currency + " does not match " + p.getAmountPaise() + " INR");
            payments.save(p);
            note(order, order.getStatus(), "Amount mismatch on instalment " + p.getInstalmentNo() + ". Not marked paid.");
            return "AMOUNT_MISMATCH";
        }
        boolean wasExpired = Payment.EXPIRED.equals(p.getStatus());
        p.succeed(providerPaymentId, method, reference);
        payments.save(p);
        String part = p.getInstalments() > 1 ? " (instalment " + p.getInstalmentNo() + " of " + p.getInstalments() + ")" : "";
        if (p.getInstalmentNo() == 1) {
            if (wasExpired || RentalOrder.EXPIRED.equals(order.getStatus())) {
                order.moveTo(RentalOrder.REFUND_DUE);
                orders.save(order);
                note(order, RentalOrder.REFUND_DUE, "Paid " + rupees(p.getAmountPaise()) + " after the hold expired. Refund due.");
                return "REFUND_DUE";
            }
            order.moveTo(RentalOrder.PAID);
            orders.save(order);
            note(order, RentalOrder.PAID, "Paid " + rupees(p.getAmountPaise()) + part + " by " + label(method) + ". Ready for pickup.");
            activate(order);
        } else {
            note(order, order.getStatus(), "Paid " + rupees(p.getAmountPaise()) + part + " by " + label(method) + ".");
        }
        return "SETTLED";
    }

    private String recordFailure(UUID paymentId, String error) {
        Payment p = payments.lock(paymentId).orElseThrow();
        if (p.isTerminal()) return "IGNORED";
        p.fail(error);
        payments.save(p);
        return "FAILED";
    }

    /** The paid order becomes an active-equipment row, the one place active rentals are read from. */
    private void activate(RentalOrder order) {
        TempFarmer farmer = farmers.findById(order.getFarmerId()).orElseThrow();
        active.saveAndFlush(new ActiveEquipment(order.getId(), order.getBookingId(), order.getMachineId(), farmer.getId(),
                farmer.getName(), farmer.getPhone(), farmer.getVillage(), order.getRentalDay()));
        if (order.getBookingId() != null) {
            bookings.findById(order.getBookingId()).ifPresent(b -> { b.setStatus("CONFIRMED"); bookings.save(b); });
        }
    }

    /** Releases units whose hold ran out before the first payment arrived. */
    @Scheduled(fixedDelayString = "${dharti.payments.expiry-check-ms:30000}", initialDelay = 15000)
    public void expireHolds() {
        for (RentalOrder stale : orders.findByStatusAndHoldExpiresAtBefore(RentalOrder.AWAITING_PAYMENT, Instant.now())) {
            try {
                tx.executeWithoutResult(status -> expire(stale.getId()));
            } catch (RuntimeException e) {
                log.warn("Could not expire order {}: {}", stale.getId(), e.getMessage());
            }
        }
    }

    void expire(Long orderId) {
        RentalOrder order = orders.lock(orderId).orElseThrow();
        if (!RentalOrder.AWAITING_PAYMENT.equals(order.getStatus())) return;
        List<Payment> parts = payments.findByOrderIdOrderByInstalmentNo(orderId);
        Payment first = payments.lock(parts.get(0).getId()).orElseThrow();
        if (Payment.SUCCEEDED.equals(first.getStatus())) return;
        for (Payment p : parts) {
            Payment locked = p.getId().equals(first.getId()) ? first : payments.lock(p.getId()).orElseThrow();
            if (!locked.isTerminal()) { locked.expire(); payments.save(locked); }
        }
        order.moveTo(RentalOrder.EXPIRED);
        orders.save(order);
        note(order, RentalOrder.EXPIRED, "Not paid within 15 minutes. Unit " + order.getMachineId() + " released.");
        if (order.getBookingId() != null) bookings.findById(order.getBookingId()).ifPresent(bookings::delete);
    }

    public void note(RentalOrder order, String status, String note) {
        orderEvents.save(new OrderEvent(order.getId(), status, note));
    }

    static String plan(String plan) {
        String p = plan == null ? "" : plan.toUpperCase(Locale.ROOT);
        if (!p.equals("FULL") && !p.equals("EMI")) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose pay in full or EMI.");
        return p;
    }

    private static String counterMethod(String method) {
        String m = method == null ? "" : method.toUpperCase(Locale.ROOT);
        if (!COUNTER_METHODS.contains(m)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Method must be one of " + COUNTER_METHODS);
        return m;
    }

    private static String description(RentalOrder o, Payment p) {
        return o.getMachineType() + " " + o.getMachineId() + " on " + o.getRentalDay()
                + (p.getInstalments() > 1 ? ", part " + p.getInstalmentNo() + " of " + p.getInstalments() : "");
    }

    private static String label(String method) {
        if (method == null || method.isBlank()) return "online payment";
        return switch (method.toUpperCase(Locale.ROOT)) {
            case "CASH" -> "cash at the counter";
            case "UPI_QR" -> "UPI at the counter";
            case "CARD_POS" -> "card at the counter";
            case "UPI" -> "UPI";
            case "CARD" -> "card";
            default -> method.toLowerCase(Locale.ROOT);
        };
    }

    public static String rupees(long paise) {
        return "₹" + String.format(Locale.forLanguageTag("en-IN"), "%,d", paise / 100) + (paise % 100 == 0 ? "" : String.format(".%02d", paise % 100));
    }
}
