package com.dharti360.api.tempdata.model;

import jakarta.persistence.*;

/** TEMPORARY: one unit of the Dharti fleet (for example T3 = tractor 3). */
@Entity
@Table(name = "temp_machines")
public class TempMachine {
    @Id
    @Column(length = 10)
    private String id;
    @Column(nullable = false, length = 40)
    private String type;

    protected TempMachine() {}

    public TempMachine(String id, String type) { this.id = id; this.type = type; }

    public String getId() { return id; }
    public String getType() { return type; }
}
