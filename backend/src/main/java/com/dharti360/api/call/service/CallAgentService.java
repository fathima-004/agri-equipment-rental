package com.dharti360.api.call.service;

import com.dharti360.api.call.data.FarmData;
import com.dharti360.api.call.model.*;
import com.dharti360.api.call.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import java.time.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Hindi / English keypad call agent. Exotel flow (see backend/CALL-AGENT.md):
 *   G Gather (/gather) --digits--> P1 Passthru (/step) --Success (200)--> back to G
 *   P1 --Failed (302)--> Connect to staff/officer (voicemail if no answer) --> P3 Passthru (/recorded)
 *   G with nothing pressed --> call ends (so a reply that only talks ends the call).
 */
@Service
public class CallAgentService {
    private static final Logger log = LoggerFactory.getLogger(CallAgentService.class);
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    enum Step { LANG, ID, CONFIRM, MENU, MACHINE, DATE, DATE2, MONTH, OFFER, STATUS, CTYPE, RECORD, STAFF, END }

    static final class CallState {
        String lang = "hi";
        Step step = Step.LANG;
        String prompt = CallPrompts.WELCOME;
        FarmData.Farmer farmer;
        int idTries;
        int errors;
        String machine;
        LocalDate offer;
        String complaint;
        Instant touched = Instant.now();
    }

    private final Map<String, CallState> calls = new ConcurrentHashMap<>();
    private final FarmData data;
    private final SpeechService speech;
    private final ComplaintRepository complaints;
    private final CallbackRepository callbacks;

    public CallAgentService(FarmData data, SpeechService speech, ComplaintRepository complaints, CallbackRepository callbacks) {
        this.data = data;
        this.speech = speech;
        this.complaints = complaints;
        this.callbacks = callbacks;
    }

    /** Make the fixed clips at startup so callers do not wait for speech. */
    @EventListener(ApplicationReadyEvent.class)
    public void warmUp() {
        Thread.startVirtualThread(() -> {
            List<String[]> clips = new ArrayList<>(List.of(new String[] {"hi", CallPrompts.WELCOME},
                    new String[] {"hi", CallPrompts.RECORD_GREETING}));
            for (String lang : List.of("hi", "en")) {
                for (String text : List.of(CallPrompts.askId(lang), CallPrompts.idWrong(lang), CallPrompts.idFailed(lang),
                        CallPrompts.menu(lang, null), CallPrompts.askMachine(lang), CallPrompts.badDate(lang),
                        CallPrompts.askComplaint(lang), CallPrompts.noBooking(lang), CallPrompts.sorry(lang), CallPrompts.bye(lang))) {
                    clips.add(new String[] {lang, text});
                }
            }
            long failed = clips.stream().filter(c -> {
                try { speech.speak(c[0], c[1]); return false; } catch (RuntimeException e) { return true; }
            }).count();
            log.info(failed == 0 ? "Call agent: voice clips ready" : "Call agent: {} clips failed, Exotel will read text", failed);
        });
    }

    private CallState state(String sid) {
        calls.values().removeIf(s -> s.touched.isBefore(Instant.now().minusSeconds(1800)));
        CallState s = calls.computeIfAbsent(sid, key -> new CallState());
        s.touched = Instant.now();
        return s;
    }

    private static int pick(String digits, int max) {
        if (digits.length() != 1) return 0;
        int n = digits.charAt(0) - '0';
        return n >= 1 && n <= max ? n : 0;
    }

    private void go(CallState s, Step step, String prompt) {
        s.step = step;
        s.prompt = prompt;
        log.info("Call {} [{}]: {}", Integer.toHexString(s.hashCode()), step, prompt);
        try { speech.speak(s.lang, prompt); } catch (RuntimeException ignored) { /* gather falls back to text */ }
    }

    /** Wrong key: say the same thing again, twice at most, then end politely. */
    private void again(CallState s, String prompt) {
        if (++s.errors > 2) go(s, Step.END, CallPrompts.sorry(s.lang));
        else go(s, s.step, CallPrompts.retry(s.lang, prompt));
    }

    private void callback(String phone, CallState s, String reason, Long complaintId, String key) {
        if (!callbacks.existsBySourceKey(key)) {
            callbacks.save(new Callback(phone, s == null || s.farmer == null ? null : s.farmer.id(), reason, complaintId, key));
        }
    }

    private String machineName(CallState s) { return CallPrompts.machine(s.lang, s.machine); }

    /** The day of the month the caller typed: this month if still ahead, otherwise next month. */
    static Optional<LocalDate> dayOfMonth(String digits, LocalDate today) {
        if (!digits.matches("\\d{1,2}")) return Optional.empty();
        int d = Integer.parseInt(digits);
        for (YearMonth ym = YearMonth.from(today); ym.isBefore(YearMonth.from(today).plusMonths(2)); ym = ym.plusMonths(1)) {
            if (ym.isValidDay(d) && !ym.atDay(d).isBefore(today)) return Optional.of(ym.atDay(d));
        }
        return Optional.empty();
    }

    private void tryDate(String sid, String phone, CallState s, String digits, Step ifFull) {
        LocalDate today = LocalDate.now(IST);
        Optional<LocalDate> day = dayOfMonth(digits, today);
        if (day.isEmpty()) { again(s, CallPrompts.badDate(s.lang)); return; }
        if (data.isFree(s.machine, day.get())) { book(sid, phone, s, day.get()); return; }
        s.errors = 0;
        if (ifFull == Step.DATE2) go(s, Step.DATE2, CallPrompts.fullTryAgain(s.lang, machineName(s), day.get()));
        else go(s, Step.MONTH, CallPrompts.askMonth(s.lang, machineName(s), day.get()));
    }

    private void book(String sid, String phone, CallState s, LocalDate day) {
        Optional<FarmData.Booking> booking = data.book(s.farmer.id(), s.machine, day, "CALL");
        if (booking.isPresent()) {
            var b = booking.get();
            go(s, Step.END, CallPrompts.booked(s.lang, machineName(s), b.unit(), b.day(), b.number()));
        } else {
            callback(phone, s, "NO_DATE_FOUND", null, "nodate:" + sid);
            go(s, Step.END, CallPrompts.noneInMonth(s.lang, machineName(s), day.getMonthValue()));
        }
    }

    /** Passthru P1: act on the key(s) pressed. Returns true when the call must go to the staff Connect box (302). */
    public boolean step(String sid, String phone, String digits) {
        CallState s = state(sid);
        try {
            switch (s.step) {
                case LANG -> { s.lang = digits.startsWith("2") ? "en" : "hi"; go(s, Step.ID, CallPrompts.askId(s.lang)); }
                case ID -> {
                    Optional<FarmData.Farmer> farmer = digits.matches("\\d{1,6}") ? data.farmerById(digits) : Optional.empty();
                    if (farmer.isPresent()) {
                        s.farmer = farmer.get();
                        go(s, Step.CONFIRM, CallPrompts.confirmName(s.lang, "hi".equals(s.lang) ? s.farmer.nameHi() : s.farmer.name()));
                    } else if (++s.idTries < 2) {
                        go(s, Step.ID, CallPrompts.idWrong(s.lang));
                    } else {
                        callback(phone, s, "ID_NOT_VERIFIED", null, "id:" + sid);
                        go(s, Step.END, CallPrompts.idFailed(s.lang));
                    }
                }
                case CONFIRM -> {
                    if ("1".equals(digits)) {
                        s.errors = 0;
                        go(s, Step.MENU, CallPrompts.menu(s.lang, "hi".equals(s.lang) ? s.farmer.nameHi() : s.farmer.name()));
                    } else if (++s.idTries < 2) {
                        s.farmer = null;
                        go(s, Step.ID, CallPrompts.askId(s.lang));
                    } else {
                        s.farmer = null;
                        callback(phone, s, "ID_NOT_VERIFIED", null, "id:" + sid);
                        go(s, Step.END, CallPrompts.idFailed(s.lang));
                    }
                }
                case MENU -> {
                    switch (pick(digits, 3)) {
                        case 1 -> { s.errors = 0; go(s, Step.MACHINE, CallPrompts.askMachine(s.lang)); }
                        case 2 -> {
                            var last = data.lastBooking(s.farmer.id());
                            if (last.isEmpty()) go(s, Step.END, CallPrompts.noBooking(s.lang));
                            else {
                                var b = last.get();
                                go(s, Step.STATUS, CallPrompts.status(s.lang, CallPrompts.machine(s.lang, b.machineType()),
                                        b.unit(), b.day(), b.number(), b.status()));
                            }
                        }
                        case 3 -> { s.errors = 0; go(s, Step.CTYPE, CallPrompts.askComplaint(s.lang)); }
                        default -> again(s, CallPrompts.menu(s.lang, null));
                    }
                }
                case MACHINE -> {
                    int m = pick(digits, data.machineTypes().size());
                    if (m == 0) { again(s, CallPrompts.askMachine(s.lang)); break; }
                    s.machine = data.machineTypes().get(m - 1);
                    s.errors = 0;
                    go(s, Step.DATE, CallPrompts.askDate(s.lang, machineName(s)));
                }
                case DATE -> tryDate(sid, phone, s, digits, Step.DATE2);
                case DATE2 -> tryDate(sid, phone, s, digits, Step.MONTH);
                case MONTH -> {
                    int m = digits.matches("\\d{1,2}") ? Integer.parseInt(digits) : 0;
                    if (m < 1 || m > 12) {
                        again(s, CallPrompts.t(s.lang, "महीने का नंबर 1 से 12 के बीच दबाइए, फिर हैश।", "Type a month number from 1 to 12, then press hash."));
                        break;
                    }
                    LocalDate today = LocalDate.now(IST);
                    YearMonth ym = YearMonth.of(today.getYear(), m);
                    if (ym.isBefore(YearMonth.from(today))) ym = ym.plusYears(1);
                    LocalDate from = ym.atDay(1).isBefore(today) ? today : ym.atDay(1);
                    Optional<LocalDate> best = data.earliestFree(s.machine, from, ym.atEndOfMonth());
                    if (best.isPresent()) {
                        s.offer = best.get();
                        s.errors = 0;
                        go(s, Step.OFFER, CallPrompts.offer(s.lang, machineName(s), s.offer));
                    } else {
                        callback(phone, s, "NO_DATE_FOUND", null, "nodate:" + sid);
                        go(s, Step.END, CallPrompts.noneInMonth(s.lang, machineName(s), m));
                    }
                }
                case OFFER -> {
                    if ("1".equals(digits)) book(sid, phone, s, s.offer);
                    else if ("2".equals(digits)) s.step = Step.STAFF;
                    else again(s, CallPrompts.offer(s.lang, machineName(s), s.offer));
                }
                case STATUS -> {
                    if ("1".equals(digits)) s.step = Step.STAFF;
                    else go(s, Step.END, CallPrompts.bye(s.lang));
                }
                case CTYPE -> {
                    int c = pick(digits, CallPrompts.COMPLAINTS.size());
                    if (c == 0) { again(s, CallPrompts.askComplaint(s.lang)); break; }
                    s.complaint = CallPrompts.COMPLAINTS.get(c - 1);
                    // Save the complaint and the officer callback now, so nothing is lost if the caller hangs up.
                    String callSid = sid;
                    Complaint complaint = complaints.findByCallSid(callSid).orElseGet(() -> complaints.save(new Complaint(callSid,
                            s.farmer == null ? null : s.farmer.id(), phone, s.lang, s.complaint, null)));
                    callback(phone, s, "COMPLAINT", complaint.getId(), "complaint:" + sid);
                    go(s, Step.RECORD, CallPrompts.complaintSaved(s.lang, complaint.getId()));
                }
                case RECORD -> {
                    if ("1".equals(digits)) s.step = Step.STAFF;
                    else go(s, Step.END, CallPrompts.bye(s.lang));
                }
                case STAFF, END -> { }
            }
        } catch (RuntimeException e) {
            log.warn("Call agent step failed for {}", sid, e);
            go(s, Step.END, CallPrompts.sorry(s.lang));
        }
        return s.step == Step.STAFF;
    }

    /** Passthru after the Connect box: attach the voicemail recording (if any) to the complaint. */
    public void recorded(String sid, String phone, String recordingUrl) {
        CallState s = state(sid);
        String url = recordingUrl != null && recordingUrl.startsWith("https://") && recordingUrl.length() <= 500 ? recordingUrl : null;
        Complaint complaint = complaints.findByCallSid(sid).orElseGet(() -> complaints.save(new Complaint(sid,
                s.farmer == null ? null : s.farmer.id(), phone, s.lang, s.complaint == null ? "OTHER" : s.complaint, url)));
        if (url != null && complaint.getRecordingUrl() == null) {
            complaint.setRecordingUrl(url);
            complaints.save(complaint);
        }
        callback(phone, s, "COMPLAINT", complaint.getId(), "complaint:" + sid);
        go(s, Step.END, CallPrompts.bye(s.lang));
    }

    /** Missed-call flow: put the number on the officer's callback list. */
    public void missed(String sid, String phone) {
        callback(phone, null, "MISSED_CALL", null, "missed:" + sid);
    }

    /** Gather G: what to say now and how many keys to wait for (Exotel programmable gather JSON). */
    public Map<String, Object> gather(String sid, String audioBase) {
        CallState s = state(sid);
        Map<String, Object> body = new LinkedHashMap<>();
        String lang = s.step == Step.LANG ? "hi" : s.lang;
        body.put("gather_prompt", prompt(audioBase, lang, s.step == Step.STAFF ? CallPrompts.sorry(lang) : s.prompt));
        switch (s.step) {
            case ID -> { body.put("max_input_digits", 6); body.put("finish_on_key", "#"); }
            case DATE, DATE2, MONTH -> { body.put("max_input_digits", 2); body.put("finish_on_key", "#"); }
            default -> { body.put("max_input_digits", 1); body.put("finish_on_key", ""); }
        }
        boolean ending = s.step == Step.END || s.step == Step.STAFF;
        body.put("input_timeout", ending ? 1 : 10);
        if (!ending) body.put("repeat_menu", 1);
        return body;
    }

    private Map<String, Object> prompt(String audioBase, String lang, String text) {
        try {
            return Map.of("audio_url", audioBase + "/" + speech.speak(lang, text));
        } catch (RuntimeException e) {
            return Map.of("text", text);
        }
    }

    /** The bilingual clip for the Exotel Voicemail box greeting. */
    public String recordGreetingClip() {
        return speech.speak("hi", CallPrompts.RECORD_GREETING);
    }
}
