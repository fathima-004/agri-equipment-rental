package com.dharti360.api.call.controller;

import com.dharti360.api.call.model.*;
import com.dharti360.api.call.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;

/** Officer screen: who to call back, and the recorded complaints. Signed-in users only. */
@RestController
@RequestMapping("/api/call")
public class OfficerController {
    private final CallbackRepository callbacks;
    private final ComplaintRepository complaints;

    public OfficerController(CallbackRepository callbacks, ComplaintRepository complaints) {
        this.callbacks = callbacks;
        this.complaints = complaints;
    }

    /** Open callbacks, oldest first. ?all=true for the full history. */
    @GetMapping("/callbacks")
    public List<Callback> callbacks(@RequestParam(defaultValue = "false") boolean all) {
        return all ? callbacks.findTop100ByOrderByCreatedAtDesc() : callbacks.findTop100ByStatusOrderByCreatedAtAsc("OPEN");
    }

    public record Done(String note) {}

    /** The officer called the farmer back. Closes the callback and, for a complaint, marks it CALLED_BACK. */
    @PostMapping("/callbacks/{id}/done")
    public Callback done(@PathVariable Long id, @RequestBody(required = false) Done done) {
        Callback callback = callbacks.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        String note = done == null || done.note() == null ? null : done.note().strip();
        if (note != null && note.length() > 300) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "note over 300 characters");
        callback.close(note);
        if (callback.getComplaintId() != null) {
            complaints.findById(callback.getComplaintId()).ifPresent(c -> { c.setStatus("CALLED_BACK"); complaints.save(c); });
        }
        return callbacks.save(callback);
    }

    @GetMapping("/complaints")
    public List<Complaint> complaints() {
        return complaints.findTop100ByOrderByCreatedAtDesc();
    }
}
