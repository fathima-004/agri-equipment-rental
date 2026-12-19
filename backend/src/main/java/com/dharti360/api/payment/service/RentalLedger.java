package com.dharti360.api.payment.service;

import com.dharti360.api.payment.model.*;
import com.dharti360.api.payment.repository.*;
import com.dharti360.api.payment.view.PaymentViews.*;
import com.dharti360.api.staff.model.EquipmentType;
import com.dharti360.api.staff.repository.EquipmentTypeRepository;
import com.dharti360.api.tempdata.model.*;
import com.dharti360.api.tempdata.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Moves rentals through active_equipment (pickup, return) and reads the order, transaction and item history. */
@Service
public class RentalLedger {
    private final ActiveEquipmentRepository active;
    private final EquipmentHistoryRepository history;
    private final RentalOrderRepository orders;
    private final OrderEventRepository orderEvents;
    private final PaymentRepository payments;
    private final PaymentService paymentService;
    private final TempBookingRepository bookings;
    private final TempFarmerRepository farmers;
    private final TempMachineRepository machines;
    private final EquipmentTypeRepository types;

    public RentalLedger(ActiveEquipmentRepository active, EquipmentHistoryRepository history, RentalOrderRepository orders,
                        OrderEventRepository orderEvents, PaymentRepository payments, PaymentService paymentService,
                        TempBookingRepository bookings, TempFarmerRepository farmers, TempMachineRepository machines,
                        EquipmentTypeRepository types) {
        this.active = active; this.history = history; this.orders = orders; this.orderEvents = orderEvents;
        this.payments = payments; this.paymentService = paymentService; this.bookings = bookings; this.farmers = farmers;
        this.machines = machines; this.types = types;
    }

    /** Paid unit leaves the yard. */
    @Transactional
    public ActiveEquipment handOut(Long activeId, Instant start, Instant due, UUID video) {
        ActiveEquipment a = active.lock(activeId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Rental not found."));
        if (!ActiveEquipment.PAID.equals(a.getStatus())) throw new ResponseStatusException(HttpStatus.CONFLICT, "This unit is already out.");
        a.handOut(start, due, video);
        active.save(a);
        if (a.getOrderId() != null) {
            RentalOrder order = orders.lock(a.getOrderId()).orElseThrow();
            order.moveTo(RentalOrder.IN_USE);
            orders.save(order);
            paymentService.note(order, RentalOrder.IN_USE, "Handed over to " + a.getFarmerName() + ".");
        }
        if (a.getBookingId() != null) bookings.findById(a.getBookingId()).ifPresent(b -> { b.setStatus("ON_THE_WAY"); bookings.save(b); });
        return a;
    }

    /** Unit comes back: its active row moves into the item history. */
    @Transactional
    public EquipmentHistory close(Long activeId, UUID returnVideo, String issue) {
        ActiveEquipment a = active.lock(activeId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Rental not found."));
        if (!ActiveEquipment.OUT.equals(a.getStatus())) throw new ResponseStatusException(HttpStatus.CONFLICT, "This unit is not out.");
        EquipmentHistory closed = history.save(EquipmentHistory.closing(a, returnVideo, issue));
        active.delete(a);
        if (a.getOrderId() != null) {
            RentalOrder order = orders.lock(a.getOrderId()).orElseThrow();
            order.moveTo(RentalOrder.COMPLETED);
            orders.save(order);
            paymentService.note(order, RentalOrder.COMPLETED, "Returned" + (issue == null ? "." : ". Problem found: " + issue));
        }
        if (a.getBookingId() != null) bookings.findById(a.getBookingId()).ifPresent(b -> { b.setStatus("DONE"); bookings.save(b); });
        return closed;
    }

    /** Every payment row, newest first; one farmer's when farmerId is given. */
    @Transactional(readOnly = true)
    public List<TransactionRow> transactions(String farmerId) {
        List<Payment> list;
        Map<Long, RentalOrder> byId;
        if (farmerId == null) {
            list = payments.findTop300ByOrderByUpdatedAtDesc();
            byId = orders.findAllById(list.stream().map(Payment::getOrderId).collect(Collectors.toSet())).stream()
                    .collect(Collectors.toMap(RentalOrder::getId, Function.identity()));
        } else {
            byId = orders.findByFarmerIdOrderByCreatedAtDesc(farmerId).stream().collect(Collectors.toMap(RentalOrder::getId, Function.identity()));
            list = byId.isEmpty() ? List.of() : payments.findByOrderIdInOrderByCreatedAtDescInstalmentNoAsc(byId.keySet());
        }
        Map<String, String> names = farmers.findAll().stream().collect(Collectors.toMap(TempFarmer::getId, TempFarmer::getName));
        return list.stream().map(p -> {
            RentalOrder o = byId.get(p.getOrderId());
            return new TransactionRow(p.getId(), o.getId(), o.getFarmerId(), names.getOrDefault(o.getFarmerId(), o.getFarmerId()),
                    o.getMachineId(), o.getMachineType(), o.getRentalDay(), p.getInstalmentNo(), p.getInstalments(),
                    p.getAmountPaise(), p.getStatus(), p.getProvider(), p.getMethod(), p.getReference(),
                    p.getProviderPaymentId(), p.getDueDate(), p.getPaidAt(), p.getPaidAt() != null ? p.getPaidAt() : p.getCreatedAt());
        }).sorted(Comparator.comparing(TransactionRow::updatedAt).reversed()).toList();
    }

    /** A farmer's orders with instalments, history events and pickup/return times. */
    @Transactional(readOnly = true)
    public List<OrderRow> orders(String farmerId) {
        List<RentalOrder> list = orders.findByFarmerIdOrderByCreatedAtDesc(farmerId);
        if (list.isEmpty()) return List.of();
        Set<Long> ids = list.stream().map(RentalOrder::getId).collect(Collectors.toSet());
        Map<Long, List<Payment>> parts = payments.findByOrderIdInOrderByCreatedAtDescInstalmentNoAsc(ids).stream()
                .collect(Collectors.groupingBy(Payment::getOrderId));
        Map<Long, List<OrderEvent>> events = orderEvents.findByOrderIdInOrderByHappenedAtAscIdAsc(ids).stream()
                .collect(Collectors.groupingBy(OrderEvent::getOrderId));
        Map<Long, EquipmentHistory> closed = history.findByOrderIdIn(ids).stream()
                .collect(Collectors.toMap(EquipmentHistory::getOrderId, Function.identity(), (a, b) -> a));
        Map<Long, ActiveEquipment> open = active.findByFarmerId(farmerId).stream().filter(a -> a.getOrderId() != null)
                .collect(Collectors.toMap(ActiveEquipment::getOrderId, Function.identity()));
        Map<String, String> photos = types.findAll().stream().collect(Collectors.toMap(EquipmentType::getType, EquipmentType::getPhotoUrl));
        return list.stream().map(o -> {
            List<Payment> ps = parts.getOrDefault(o.getId(), List.of()).stream().sorted(Comparator.comparingInt(Payment::getInstalmentNo)).toList();
            long paid = ps.stream().filter(p -> Payment.SUCCEEDED.equals(p.getStatus())).mapToLong(Payment::getAmountPaise).sum();
            UUID next = ps.stream().filter(p -> !p.isTerminal()).map(Payment::getId).findFirst().orElse(null);
            EquipmentHistory h = closed.get(o.getId());
            ActiveEquipment a = open.get(o.getId());
            return new OrderRow(o.getId(), o.getBookingId(), o.getMachineId(), o.getMachineType(), photos.get(o.getMachineType()),
                    o.getRentalDay(), o.getPlan(), o.getChannel(), o.getTotalPaise(), paid, o.getStatus(), o.getCreatedAt(),
                    o.getHoldExpiresAt(), h != null ? h.getStartedAt() : a != null ? a.getStartedAt() : null,
                    h == null ? null : h.getReturnedAt(), h == null ? null : h.getIssue(), next,
                    ps.stream().map(p -> new InstalmentRow(p.getId(), p.getInstalmentNo(), p.getAmountPaise(), p.getStatus(), p.getDueDate(), p.getPaidAt())).toList(),
                    events.getOrDefault(o.getId(), List.of()).stream().map(e -> new EventRow(e.getStatus(), e.getNote(), e.getHappenedAt())).toList());
        }).toList();
    }

    /** All rentals of all units: active ones first, then the returned ones, newest first. */
    @Transactional(readOnly = true)
    public List<ItemRow> items() {
        Map<String, String> typeOf = machines.findAll().stream().collect(Collectors.toMap(TempMachine::getId, TempMachine::getType));
        List<ItemRow> rows = new ArrayList<>();
        active.findAll().stream().sorted(Comparator.comparing(ActiveEquipment::getRentalDay))
                .forEach(a -> rows.add(new ItemRow("a" + a.getId(), a.getMachineId(), typeOf.get(a.getMachineId()), a.getFarmerName(),
                        a.getRentalDay(), ActiveEquipment.OUT.equals(a.getStatus()) ? "OUT" : "PAID", a.getStartedAt(), a.getDueAt(),
                        null, null, a.getOrderId())));
        history.findTop300ByOrderByReturnedAtDesc()
                .forEach(h -> rows.add(new ItemRow("h" + h.getId(), h.getMachineId(), typeOf.get(h.getMachineId()), h.getFarmerName(),
                        h.getRentalDay(), "RETURNED", h.getStartedAt(), h.getDueAt(), h.getReturnedAt(), h.getIssue(), h.getOrderId())));
        return rows;
    }
}
