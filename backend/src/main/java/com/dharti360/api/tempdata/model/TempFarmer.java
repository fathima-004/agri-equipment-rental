package com.dharti360.api.tempdata.model;

import jakarta.persistence.*;
import org.hibernate.annotations.Formula;
import java.time.Instant;

/**
 * The farmer register: the one id every booking, payment and phone call uses.
 *
 * A farmer who signed up in the app is only linked here (appFarmerId); their name, phone and village are read from
 * their account and profile. A farmer added by phone, at the counter or by a sarpanch keeps their details here.
 * Either way each fact is stored once; the getters read it through the farmer_directory view.
 */
@Entity
@Table(name = "temp_farmers")
public class TempFarmer {
    @Id
    @Column(length = 10)
    private String id;

    @Column(name = "name", length = 100) private String ownName;
    @Column(name = "name_hi", length = 100) private String ownNameHi;
    @Column(name = "phone", length = 10) private String ownPhone;
    @Column(name = "village", length = 60) private String ownVillage;

    @Column(updatable = false) private Long appFarmerId;
    @Column(updatable = false) private Long addedBySarpanch;
    @Column(updatable = false) private Instant addedAt;

    @Formula("(SELECT d.name FROM farmer_directory d WHERE d.id = id)") private String name;
    @Formula("(SELECT d.name_hi FROM farmer_directory d WHERE d.id = id)") private String nameHi;
    @Formula("(SELECT d.phone FROM farmer_directory d WHERE d.id = id)") private String phone;
    @Formula("(SELECT d.village FROM farmer_directory d WHERE d.id = id)") private String village;

    protected TempFarmer() {}

    /** A farmer whose details are kept in the register (phone line, counter, demo data). */
    public TempFarmer(String id, String name, String nameHi, String phone, String village) {
        this.id = id; this.ownName = name; this.ownNameHi = nameHi; this.ownPhone = phone; this.ownVillage = village;
        this.addedAt = Instant.now();
    }

    /** A farmer added to the register by a sarpanch for his group. */
    public static TempFarmer addedBy(Long sarpanchId, String id, String name, String nameHi, String phone, String village) {
        TempFarmer f = new TempFarmer(id, name, nameHi, phone, village);
        f.addedBySarpanch = sarpanchId;
        return f;
    }

    /** An app farmer: only the link is stored. */
    public static TempFarmer linkedTo(Long appFarmerId, String id) {
        TempFarmer f = new TempFarmer();
        f.id = id; f.appFarmerId = appFarmerId; f.addedAt = Instant.now();
        return f;
    }

    public String getId() { return id; }
    public String getName() { return name != null ? name : ownName; }
    public String getNameHi() { return nameHi != null ? nameHi : ownNameHi != null ? ownNameHi : getName(); }
    public String getPhone() { return phone != null ? phone : ownPhone; }
    public String getVillage() { return village != null ? village : ownVillage; }
    public Long getAppFarmerId() { return appFarmerId; }
    public Long getAddedBySarpanch() { return addedBySarpanch; }
}
