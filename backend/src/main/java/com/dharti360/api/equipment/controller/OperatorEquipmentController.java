package com.dharti360.api.equipment.controller;

import com.dharti360.api.equipment.service.OperatorEquipmentService;
import com.dharti360.api.equipment.view.*;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping({"/api/staff/operator-equipment", "/api/admin/operator-equipment"})
public class OperatorEquipmentController {
    private final OperatorEquipmentService equipment;

    public OperatorEquipmentController(OperatorEquipmentService equipment) { this.equipment = equipment; }

    @GetMapping
    public List<OperatorEquipmentView> list() { return equipment.list(); }

    @GetMapping("/{serialId}")
    public OperatorEquipmentView get(@PathVariable long serialId) { return equipment.get(serialId); }

    @PutMapping("/{serialId}")
    public OperatorEquipmentView update(@PathVariable long serialId, @RequestBody EquipmentDetails details) {
        return equipment.update(serialId, details);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> error(ResponseStatusException exception) {
        return ResponseEntity.status(exception.getStatusCode()).body(Map.of("message", exception.getReason()));
    }
}
