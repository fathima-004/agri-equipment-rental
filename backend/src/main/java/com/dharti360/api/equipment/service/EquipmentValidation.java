package com.dharti360.api.equipment.service;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.math.*;
import java.util.Locale;

final class EquipmentValidation {
    private EquipmentValidation() {}
    static String identifier(String value, String label, int max) {
        String normalized = text(value, label, max);
        if (normalized == null) return null;
        normalized = normalized.toUpperCase(Locale.ROOT);
        if (!normalized.matches("[A-Z0-9./_-]+")) throw bad("Enter a valid " + label + ".");
        return normalized;
    }

    static String text(String value, String label, int max) {
        if (value == null || value.isBlank()) return null;
        String cleaned = value.strip();
        if (cleaned.length() > max) throw bad("The " + label + " is too long.");
        return cleaned;
    }

    static BigDecimal quantity(BigDecimal value, int precision, boolean zeroAllowed, String label) {
        if (value == null) return null;
        if (value.signum() < 0 || (!zeroAllowed && value.signum() == 0)
                || value.compareTo(BigDecimal.TEN.pow(precision - 2)) >= 0) throw bad("Enter a valid " + label + ".");
        try {
            return value.setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException ex) {
            throw bad("The " + label + " supports up to two decimal places.");
        }
    }

    static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
