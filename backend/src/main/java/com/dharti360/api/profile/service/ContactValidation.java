package com.dharti360.api.profile.service;

import com.dharti360.api.profile.view.ContactInput;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.Set;

public final class ContactValidation {
    private static final Set<String> LANGUAGES = Set.of("hi", "en", "ml", "other");

    private ContactValidation() {}

    public static ContactInput validate(ContactInput input) {
        if (input == null) throw badRequest("Enter your contact and location details.");
        String phone = text(input.phone(), "mobile number", 16).replaceAll("[\\s-]", "");
        if (phone.startsWith("+91")) phone = phone.substring(3);
        if (!phone.matches("[6-9][0-9]{9}")) throw badRequest("Enter a valid Indian mobile number.");
        String pin = text(input.postalCode(), "PIN code", 6);
        if (!pin.matches("[1-9][0-9]{5}")) throw badRequest("Enter a valid six-digit PIN code.");
        String language = text(input.preferredLanguage(), "preferred language", 10);
        if (!LANGUAGES.contains(language)) throw badRequest("Choose a preferred language.");
        return new ContactInput(phone, text(input.village(), "village", 100),
                text(input.district(), "district", 100), text(input.state(), "state", 100), pin, language);
    }

    public static String text(String value, String label, int maxLength) {
        if (value == null || value.isBlank() || value.strip().length() > maxLength)
            throw badRequest("Enter a valid " + label + ".");
        return value.strip();
    }

    public static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
