package com.dharti360.api.equipment.service;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Synchronize newly seeded fleet units without overwriting previously recorded vehicle details. */
@Component
public class OperatorFleetSync {
    private final OperatorEquipmentService equipment;
    private final NonOperatorEquipmentService attachments;

    public OperatorFleetSync(OperatorEquipmentService equipment, NonOperatorEquipmentService attachments) {
        this.equipment = equipment;
        this.attachments = attachments;
    }

    @Order(20)
    @EventListener(ApplicationReadyEvent.class)
    public void initialize() { equipment.syncFleet(); attachments.syncFleet(); }
}
