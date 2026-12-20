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
import java.time.temporal.ChronoUnit;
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

    enum Step { LANG, ID, CONFIRM, MENU, MACHINE, DATE, DATE_END, MONTH, OFFER, STATUS, CTYPE, RECORD, STAFF, END }

    static final class CallState {
        String lang = "hi";
        Step step = Step.LANG;
        String prompt = CallPrompts.WELCOME;
        FarmData.Farmer farmer;
        int idTries;
        int errors;
        String machine;
        LocalDate from;
        LocalDate to;
        int dateTries;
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
                for (String type : data.machineTypes()) {
                    clips.add(new String[] {lang, CallPrompts.askDate(lang, CallPrompts.machine(lang, type))});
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
        // Exotel gives the Passthru 5 s and the Gather URL another 5 s: wait at most 3.8 s in each,
        // so a new clip has about 7.6 s to be made and neither request times out (a slow Passthru goes to staff).
        speech.speakWithin(s.lang, prompt, 1500);   // start the clip; the question (Gather) waits for the rest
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

    static final int MAX_DAYS = 30;

    /** Day and month typed together (DDMM, e.g. 2512): the next such date on or after notBefore, within a year. */
    public static Optional<LocalDate> dayMonth(String digits, LocalDate notBefore) {
        if (!digits.matches("\\d{4}")) return Optional.empty();
        int d = Integer.parseInt(digits.substring(0, 2));
        int m = Integer.parseInt(digits.substring(2));
        for (int year = notBefore.getYear(); year <= notBefore.getYear() + 1; year++) {
            if (m < 1 || m > 12 || !YearMonth.of(year, m).isValidDay(d)) return Optional.empty();
            LocalDate date = LocalDate.of(year, m, d);
            if (!date.isBefore(notBefore)) return Optional.of(date);
        }
        return Optional.empty();
    }

    /** Bookings open this far ahead; a start date beyond it is almost always a past date typed by mistake. */
    static final int MAX_AHEAD_DAYS = 180;

    private void startDate(CallState s, String digits) {
        LocalDate today = LocalDate.now(IST);
        Optional<LocalDate> from = dayMonth(digits, today).filter(d -> !d.isAfter(today.plusDays(MAX_AHEAD_DAYS)));
        if (from.isEmpty()) { again(s, CallPrompts.badDate(s.lang)); return; }
        s.from = from.get();
        s.errors = 0;
        go(s, Step.DATE_END, CallPrompts.askEndDate(s.lang, machineName(s), s.from));
    }

    private void endDate(String sid, String phone, CallState s, String digits) {
        Optional<LocalDate> to = dayMonth(digits, s.from);
        if (to.isEmpty() || to.get().isAfter(s.from.plusDays(MAX_DAYS - 1L))) {
            again(s, CallPrompts.badEndDate(s.lang, s.from));
            return;
        }
        s.to = to.get();
        s.errors = 0;
        if (data.isFree(s.machine, s.from, s.to)) { book(sid, phone, s); return; }
        if (s.dateTries++ == 0) go(s, Step.DATE, CallPrompts.fullTryAgain(s.lang, machineName(s), s.from, s.to));
        else go(s, Step.MONTH, CallPrompts.askMonth(s.lang, machineName(s), s.from, s.to));
    }

    private void book(String sid, String phone, CallState s) {
        Optional<FarmData.Booking> booking = data.book(s.farmer.id(), s.machine, s.from, s.to, "CALL");
        if (booking.isPresent()) {
            var b = booking.get();
            go(s, Step.END, CallPrompts.booked(s.lang, machineName(s), b.unit(), b.day(), b.lastDay(), b.number()));
        } else {
            callback(phone, s, "NO_DATE_FOUND", null, "nodate:" + sid);
            go(s, Step.END, CallPrompts.noneInMonth(s.lang, machineName(s), s.from.getMonthValue()));
        }
    }

    /** One lock per call: while a key press is being handled, the next question waits for it (Exotel may run the Passthru async). */
    private final Map<String, java.util.concurrent.locks.ReentrantLock> busy = new ConcurrentHashMap<>();

    /** Per call: when a question was last given out and when a key press last came in. */
    private final Map<String, long[]> seen = new ConcurrentHashMap<>();
    private final ThreadLocal<Long> gatherDeadline = new ThreadLocal<>();

    private java.util.concurrent.locks.ReentrantLock lock(String sid) { return busy.computeIfAbsent(sid, k -> new java.util.concurrent.locks.ReentrantLock()); }

    /** Passthru P1: act on the key(s) pressed. Returns true when the call must go to the staff Connect box (302). */
    public boolean step(String sid, String phone, String digits) {
        var l = lock(sid);
        l.lock();
        seen.computeIfAbsent(sid, k -> new long[2])[1] = System.nanoTime();
        try { return stepNow(sid, phone, digits); } finally { l.unlock(); }
    }

    private boolean stepNow(String sid, String phone, String digits) {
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
                                        b.unit(), b.day(), b.lastDay(), b.number(), b.status()));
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
                    s.dateTries = 0;
                    go(s, Step.DATE, CallPrompts.askDate(s.lang, machineName(s)));
                }
                case DATE -> startDate(s, digits);
                case DATE_END -> endDate(sid, phone, s, digits);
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
                    int days = (int) ChronoUnit.DAYS.between(s.from, s.to) + 1;
                    Optional<LocalDate> best = data.earliestFree(s.machine, from, ym.atEndOfMonth(), days);
                    if (best.isPresent()) {
                        s.from = best.get();
                        s.to = s.from.plusDays(days - 1L);
                        s.errors = 0;
                        go(s, Step.OFFER, CallPrompts.offer(s.lang, machineName(s), s.from, s.to));
                    } else {
                        callback(phone, s, "NO_DATE_FOUND", null, "nodate:" + sid);
                        go(s, Step.END, CallPrompts.noneInMonth(s.lang, machineName(s), m));
                    }
                }
                case OFFER -> {
                    if ("1".equals(digits)) book(sid, phone, s);
                    else if ("2".equals(digits)) s.step = Step.STAFF;
                    else again(s, CallPrompts.offer(s.lang, machineName(s), s.from, s.to));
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
        // A key press still being handled (slow step: availability check, booking, new voice clip): wait for it, so the
        // caller hears the next question and not the same one again. Exotel allows 5 s; give up waiting after 4.5 s.
        gatherDeadline.set(System.currentTimeMillis() + 4500);   // Exotel allows 5 s for this request
        var l = lock(sid);
        long[] t = seen.computeIfAbsent(sid, k -> new long[2]);
        try {
            // The key press for the last question may not have arrived yet: give it up to 1.5 s.
            for (int i = 0; i < 15 && t[0] != 0 && t[1] < t[0] && !l.isLocked(); i++) Thread.sleep(100);
            if (l.tryLock(3500, java.util.concurrent.TimeUnit.MILLISECONDS)) l.unlock();
        } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        t[0] = System.nanoTime();
        CallState s = state(sid);
        Map<String, Object> body = new LinkedHashMap<>();
        String lang = s.step == Step.LANG ? "hi" : s.lang;
        body.put("gather_prompt", prompt(audioBase, lang, s.step == Step.STAFF ? CallPrompts.sorry(lang) : s.prompt));
        switch (s.step) {
            case ID -> { body.put("max_input_digits", 6); body.put("finish_on_key", "#"); }
            case DATE, DATE_END -> { body.put("max_input_digits", 4); body.put("finish_on_key", "#"); }
            case MONTH -> { body.put("max_input_digits", 2); body.put("finish_on_key", "#"); }
            // Exotel's new Flow Builder rejects an empty finish_on_key; one digit ends the input anyway.
            default -> { body.put("max_input_digits", 1); body.put("finish_on_key", "#"); }
        }
        boolean ending = s.step == Step.END || s.step == Step.STAFF;
        body.put("input_timeout", ending ? 1 : 10);
        if (!ending) body.put("repeat_menu", 1);
        return body;
    }

    /** DHARTI_CALL_VOICE=text makes Exotel read the prompts with its own voice instead of our clips. */
    private final boolean exotelVoice = "text".equalsIgnoreCase(System.getenv("DHARTI_CALL_VOICE"));

    private Map<String, Object> prompt(String audioBase, String lang, String text) {
        if (exotelVoice) {
            return Map.of("text", CallPrompts.WELCOME.equals(text)
                    ? "Welcome to Dharti Agri Rentals. For Hindi, press 1. For English, press 2." : text);
        }
        Long deadline = gatherDeadline.get();
        long wait = deadline == null ? 3800 : Math.max(0, deadline - System.currentTimeMillis());
        return speech.speakWithin(lang, text, wait)
                .<Map<String, Object>>map(clip -> Map.of("audio_url", audioBase + "/" + clip))
                .orElseGet(() -> Map.of("text", text));
    }

    /** The bilingual clip for the Exotel Voicemail box greeting. */
    public String recordGreetingClip() {
        return speech.speak("hi", CallPrompts.RECORD_GREETING);
    }
}
