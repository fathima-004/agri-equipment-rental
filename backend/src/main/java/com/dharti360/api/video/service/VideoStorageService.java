package com.dharti360.api.video.service;

import com.dharti360.api.video.model.VideoInspection;
import com.dharti360.api.video.repository.VideoInspectionRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.*;
import java.util.*;

/** Saves inspection clips to local disk (./data/video) and their records to the database. */
@Service
public class VideoStorageService {
    private static final Map<String, String> TYPES = Map.of(
            "video/webm", ".webm", "video/mp4", ".mp4", "video/quicktime", ".mov");
    private static final long MAX_BYTES = 50L * 1024 * 1024;

    private final Path dir;
    private final VideoInspectionRepository inspections;

    public VideoStorageService(@Value("${dharti.video.dir:./data/video}") String dir,
                               VideoInspectionRepository inspections) {
        this.dir = Path.of(dir);
        this.inspections = inspections;
    }

    private static String clean(String value, String field) {
        String v = value == null ? "" : value.trim();
        if (v.isEmpty() || v.length() > 60 || !v.matches("[\\p{L}\\p{N} ._-]+")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " is required (letters, numbers, spaces)");
        }
        return v;
    }

    public VideoInspection save(String machine, String step, String phase, MultipartFile clip,
                                Double changeScore, String boxes, String recordedBy) {
        if (clip == null || clip.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "clip is required");
        if (clip.getSize() > MAX_BYTES) throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "clip over 50 MB");
        String type = Optional.ofNullable(clip.getContentType()).orElse("").split(";")[0].trim();
        String ext = TYPES.get(type);
        if (ext == null) throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "use webm, mp4 or mov");
        String parsedPhase = Optional.ofNullable(phase).orElse("").trim().toUpperCase(Locale.ROOT);
        if (!parsedPhase.equals("CHECKOUT") && !parsedPhase.equals("RETURN")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "phase must be CHECKOUT or RETURN");
        }
        if (changeScore != null && (changeScore < 0 || changeScore > 1)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "changeScore must be between 0 and 1");
        }
        if (boxes != null && boxes.length() > 4000) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "too many boxes");
        String file = UUID.randomUUID() + ext;
        try (InputStream in = clip.getInputStream()) {
            Files.createDirectories(dir);
            Files.copy(in, dir.resolve(file));
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "could not save clip");
        }
        return inspections.save(new VideoInspection(clean(machine, "machine"), clean(step, "step"), parsedPhase,
                file, type, clip.getSize(), changeScore, boxes, recordedBy));
    }

    public Path file(VideoInspection inspection) {
        return dir.resolve(inspection.getStoredFile());
    }
}
