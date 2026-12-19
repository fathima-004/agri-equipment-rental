package com.dharti360.api.sarpanchportal.view;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class GroupViews {
    private GroupViews() {}

    public record Member(String id, String name, String nameHi, String village, String phone, boolean addedByMe, boolean appUser) {}
    public record Found(String id, String name, String village, String phone, boolean inGroup) {}
    public record Machine(String type, String nameHi, String photoUrl, long dayPricePaise, boolean requiresOperator, int units) {}
    public record GroupRate(int discountPercent, int minMachines) {}
    public record Home(String name, String panchayat, String village, boolean profileComplete, List<Member> members,
                       List<Machine> machines, GroupRate groupRate) {}

    public record NewFarmer(String name, String nameHi, String phone, String village) {}
    public record AddMember(String farmerId) {}

    public record Item(String farmerId, String type) {}
    public record GroupRequest(LocalDate day, String plan, List<Item> items) {}
    public record DayFree(String type, int free) {}

    public record GroupOrder(Long orderId, String farmerId, String farmerName, String village, String type, String machineId,
                             long totalPaise, String status, UUID firstPaymentId, String firstPaymentStatus,
                             long firstPaymentPaise, Instant holdExpiresAt) {}
    public record Group(Long id, LocalDate day, String plan, int discountPercent, Instant createdAt, List<GroupOrder> orders,
                        long totalPaise, long dueNowPaise, String status) {}
}
