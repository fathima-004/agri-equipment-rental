package com.dharti360.api.tempdata.model;

import jakarta.persistence.*;

/** TEMPORARY: demo farmers until the real farmer backend exists. */
@Entity
@Table(name = "temp_farmers")
public class TempFarmer {
    @Id
    @Column(length = 10)
    private String id;
    @Column(nullable = false, length = 100)
    private String name;
    @Column(nullable = false, length = 100)
    private String nameHi;
    @Column(nullable = false, length = 10)
    private String phone;
    @Column(nullable = false, length = 60)
    private String village;

    protected TempFarmer() {}

    public TempFarmer(String id, String name, String nameHi, String phone, String village) {
        this.id = id; this.name = name; this.nameHi = nameHi; this.phone = phone; this.village = village;
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public String getNameHi() { return nameHi; }
    public String getPhone() { return phone; }
    public String getVillage() { return village; }
}
