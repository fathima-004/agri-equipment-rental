package com.dharti360.api.profile.model;

import com.dharti360.api.profile.view.ContactInput;
import jakarta.persistence.*;

@Embeddable
public class ProfileContact {
    @Column(length = 10)
    private String phone;
    @Column(length = 100)
    private String village;
    @Column(length = 100)
    private String district;
    @Column(length = 100)
    private String state;
    @Column(length = 6)
    private String postalCode;
    @Column(length = 10)
    private String preferredLanguage;

    protected ProfileContact() {}

    public ProfileContact(ContactInput input) {
        phone = input.phone();
        village = input.village();
        district = input.district();
        state = input.state();
        postalCode = input.postalCode();
        preferredLanguage = input.preferredLanguage();
    }

    public ContactInput view() {
        return new ContactInput(phone, village, district, state, postalCode, preferredLanguage);
    }

    public boolean isComplete() {
        return phone != null && village != null && district != null && state != null
                && postalCode != null && preferredLanguage != null;
    }
}
