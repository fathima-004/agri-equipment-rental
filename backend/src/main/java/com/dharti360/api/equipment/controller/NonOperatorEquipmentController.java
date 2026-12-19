package com.dharti360.api.equipment.controller;

import com.dharti360.api.equipment.service.NonOperatorEquipmentService;
import com.dharti360.api.equipment.view.*;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping({"/api/staff/non-operator-equipment", "/api/admin/non-operator-equipment"})
public class NonOperatorEquipmentController {
    private final NonOperatorEquipmentService equipment;

    public NonOperatorEquipmentController(NonOperatorEquipmentService equipment) { this.equipment = equipment; }

    @GetMapping
    public List<NonOperatorEquipmentView> list() { return equipment.list(); }

    @GetMapping("/{serialId}")
    public NonOperatorEquipmentView get(@PathVariable long serialId) { return equipment.get(serialId); }

    @PutMapping("/{serialId}")
    public NonOperatorEquipmentView update(@PathVariable long serialId, @RequestBody NonOperatorEquipmentDetails details) {
        return equipment.update(serialId, details);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> error(ResponseStatusException exception) {
        return ResponseEntity.status(exception.getStatusCode()).body(Map.of("message", exception.getReason()));
    }
}
