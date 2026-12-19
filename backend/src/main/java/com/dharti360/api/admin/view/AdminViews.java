package com.dharti360.api.admin.view;

import java.time.*;
import java.util.*;

public final class AdminViews {
    private AdminViews() {}

    public record UserRow(UUID id, String name, String email, String role, String status, Instant bannedAt, String banReason,
                          String phone, String village, boolean you) {}
    public record InviteRow(UUID id, String name, String email, String role) {}
    public record Users(List<UserRow> users, List<InviteRow> invitations) {}
    public record Invite(String name, String email, String role) {}
    public record Ban(String reason) {}

    public record ActionRow(Long id, String actorName, String action, String target, String beforeValue, String afterValue,
                            String note, Instant happenedAt) {}

    /** Any read-only listing: column names, rows, how many rows match in all. */
    public record Page(List<String> columns, List<Map<String, Object>> rows, long total, Map<String, Object> summary) {}
    public record TableInfo(String name, String label, String group, List<String> columns) {}

    public record NewType(String type, String nameHi, String description, String specs, Long ratePaisePerHour,
                          Long depositPaise, Boolean requiresOperator, String photoUrl, String unitPrefix, Integer units) {}
    public record NewUnits(Integer count) {}
    public record PriceChange(Long ratePaisePerHour, Long depositPaise, String reason) {}
    public record UnitRow(String id, String state) {}
    public record EquipmentRow(String type, String nameHi, String photoUrl, String description, String specs,
                               boolean requiresOperator, long ratePaisePerHour, long dayPricePaise, long depositPaise,
                               List<UnitRow> units, List<ActionRow> priceHistory) {}
}
