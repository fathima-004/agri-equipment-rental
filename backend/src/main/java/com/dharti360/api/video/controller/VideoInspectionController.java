package com.dharti360.api.video.controller;

import com.dharti360.api.video.model.VideoInspection;
import com.dharti360.api.video.repository.VideoInspectionRepository;
import com.dharti360.api.video.service.VideoStorageService;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import java.security.Principal;
import java.util.*;

/** Guided video inspection of machines at checkout and return. Signed-in users only. */
@RestController
@RequestMapping("/api/video/inspections")
public class VideoInspectionController {
    private final VideoInspectionRepository inspections;
    private final VideoStorageService storage;

    public VideoInspectionController(VideoInspectionRepository inspections, VideoStorageService storage) {
        this.inspections = inspections;
        this.storage = storage;
    }

    /** multipart/form-data: machine, step, phase (CHECKOUT|RETURN), clip, optional changeScore and boxes. */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public VideoInspection upload(@RequestParam String machine, @RequestParam String step, @RequestParam String phase,
                                  @RequestParam MultipartFile clip,
                                  @RequestParam(required = false) Double changeScore,
                                  @RequestParam(required = false) String boxes, Principal user) {
        return storage.save(machine, step, phase, clip, changeScore, boxes, user == null ? null : user.getName());
    }

    @GetMapping
    public List<VideoInspection> list(@RequestParam(required = false) String machine) {
        return machine == null ? inspections.findTop100ByOrderByRecordedAtDesc()
                : inspections.findByMachineOrderByRecordedAtDesc(machine);
    }

    public record Comparison(Double changeScore, String boxes) {}

    /** The browser compared this return clip with the checkout clip; store the result. */
    @PatchMapping("/{id}")
    public VideoInspection compare(@PathVariable UUID id, @RequestBody Comparison result) {
        if (result == null || result.changeScore() == null || result.changeScore() < 0 || result.changeScore() > 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "changeScore must be between 0 and 1");
        }
        VideoInspection inspection = find(id);
        inspection.setComparison(result.changeScore(), result.boxes());
        return inspections.save(inspection);
    }

    @GetMapping("/{id}/clip")
    public ResponseEntity<FileSystemResource> clip(@PathVariable UUID id) {
        VideoInspection inspection = find(id);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(inspection.getContentType()))
                .body(new FileSystemResource(storage.file(inspection)));
    }

    private VideoInspection find(UUID id) {
        return inspections.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> error(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode())
                .body(Map.of("message", error.getReason() == null ? "Request failed." : error.getReason()));
    }
}
