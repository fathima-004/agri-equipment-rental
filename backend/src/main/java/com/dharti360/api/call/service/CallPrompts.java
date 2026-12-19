package com.dharti360.api.call.service;

import java.time.LocalDate;
import java.util.List;

/** Everything the call agent says, in Hindi ("hi") and English ("en"). */
public final class CallPrompts {
    private CallPrompts() {}

    private static final List<String> MONTHS_HI = List.of("जनवरी", "फ़रवरी", "मार्च", "अप्रैल", "मई", "जून",
            "जुलाई", "अगस्त", "सितंबर", "अक्टूबर", "नवंबर", "दिसंबर");
    private static final List<String> MONTHS_EN = List.of("January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December");
    /** Hindi names of FarmData.machineTypes(), same order. */
    private static final java.util.Map<String, String> MACHINE_HI = java.util.Map.of(
            "Tractor", "ट्रैक्टर", "Seed drill", "सीड ड्रिल", "Harvester", "हार्वेस्टर", "Straw reaper", "स्ट्रॉ रीपर",
            "Battery sprayer", "बैटरी स्प्रेयर", "Water pump", "पानी पंप");
    public static final List<String> COMPLAINTS = List.of("BREAKDOWN", "OPERATOR_ABSENT", "WRONG_BILL", "OTHER");

    static String t(String lang, String hi, String en) { return "hi".equals(lang) ? hi : en; }

    public static String machine(String lang, String type) {
        return "hi".equals(lang) ? MACHINE_HI.getOrDefault(type, type) : type;
    }

    public static String date(String lang, LocalDate d) {
        return d.getDayOfMonth() + " " + ("hi".equals(lang) ? MONTHS_HI : MONTHS_EN).get(d.getMonthValue() - 1);
    }

    public static String month(String lang, int m) {
        return ("hi".equals(lang) ? MONTHS_HI : MONTHS_EN).get(m - 1);
    }

    public static final String WELCOME =
            "नमस्ते, धरती एग्री रेंटल्स में आपका स्वागत है। हिंदी के लिए 1 दबाइए। For English, press 2.";

    /** Plays in the Exotel Voicemail box before the complaint is recorded (both languages). */
    public static final String RECORD_GREETING =
            "बीप के बाद अपनी शिकायत बताइए, फिर हैश दबाइए। After the beep, tell us your complaint, then press hash.";

    public static String askId(String lang) {
        return t(lang, "कृपया अपना किसान आईडी नंबर दबाइए, और फिर हैश दबाइए।",
                "Please type your farmer ID number, then press hash.");
    }

    public static String idWrong(String lang) {
        return t(lang, "यह आईडी नंबर नहीं मिला। कृपया दोबारा अपना किसान आईडी नंबर दबाइए, फिर हैश।",
                "We could not find that ID. Please type your farmer ID number again, then press hash.");
    }

    public static String idFailed(String lang) {
        return t(lang, "माफ़ कीजिए, हम आपकी पहचान नहीं कर पाए। हमारे अधिकारी जल्दी आपको वापस कॉल करेंगे। धन्यवाद।",
                "Sorry, we could not verify you. Our officer will call you back soon. Thank you.");
    }

    public static String confirmName(String lang, String name) {
        return t(lang, "क्या आप " + name + " जी हैं? हाँ के लिए 1, नहीं के लिए 2 दबाइए।",
                "Are you " + name + "? Press 1 for yes, 2 for no.");
    }

    public static String menu(String lang, String name) {
        String hello = name == null ? "" : t(lang, "धन्यवाद " + name + " जी। ", "Thank you, " + name + ". ");
        return hello + t(lang, "मशीन बुक करने के लिए 1 दबाइए। अपनी बुकिंग की जानकारी के लिए 2 दबाइए। शिकायत दर्ज करने के लिए 3 दबाइए।",
                "To book a machine, press 1. For the status of your booking, press 2. To make a complaint, press 3.");
    }

    public static String askMachine(String lang) {
        return t(lang, "कौन सी मशीन चाहिए? ट्रैक्टर के लिए 1, सीड ड्रिल के लिए 2, हार्वेस्टर के लिए 3, स्ट्रॉ रीपर के लिए 4, बैटरी स्प्रेयर के लिए 5, पानी पंप के लिए 6 दबाइए।",
                "Which machine do you need? Tractor, press 1. Seed drill, press 2. Harvester, press 3. Straw reaper, press 4. Battery sprayer, press 5. Water pump, press 6.");
    }

    /** "25 दिसंबर" or "25 से 27 दिसंबर तक" style range. */
    public static String range(String lang, LocalDate from, LocalDate to) {
        if (from.equals(to)) return t(lang, date(lang, from) + " को", "on " + date(lang, from));
        return t(lang, date(lang, from) + " से " + date(lang, to) + " तक", "from " + date(lang, from) + " to " + date(lang, to));
    }

    public static String askDate(String lang, String machine) {
        return t(lang, machine + " किस तारीख से चाहिए? तारीख और महीना एक साथ दबाइए, जैसे 25 दिसंबर के लिए 2 5 1 2, फिर हैश दबाइए।",
                "From which date do you need the " + machine + "? Type the day and the month together, for example 2 5 1 2 for 25 December, then press hash.");
    }

    public static String askEndDate(String lang, String machine, LocalDate from) {
        return t(lang, date(lang, from) + " से। " + machine + " किस तारीख तक चाहिए? उसी तरह तारीख और महीना दबाइए, फिर हैश। सिर्फ़ एक दिन के लिए वही तारीख दबाइए।",
                "From " + date(lang, from) + ". Until which date do you need the " + machine + "? Type the day and month the same way, then press hash. For one day only, type the same date.");
    }

    public static String badDate(String lang) {
        return t(lang, "यह तारीख सही नहीं है, या निकल चुकी है। आज से अगले छह महीने के अंदर की तारीख, तारीख और महीना एक साथ दबाइए, जैसे 2 5 1 2, फिर हैश।",
                "That date is not valid or has passed. Type a date within the next six months, day and month together, for example 2 5 1 2, then press hash.");
    }

    public static String badEndDate(String lang, LocalDate from) {
        return t(lang, "आखिरी तारीख " + date(lang, from) + " या उसके बाद की होनी चाहिए, और ज़्यादा से ज़्यादा 30 दिन। फिर से दबाइए।",
                "The last date must be on or after " + date(lang, from) + ", and at most 30 days. Please type it again.");
    }

    public static String fullTryAgain(String lang, String machine, LocalDate from, LocalDate to) {
        return t(lang, range(lang, from, to) + " कोई " + machine + " खाली नहीं है। किस दूसरी तारीख से चाहिए? तारीख और महीना दबाइए, फिर हैश।",
                "No " + machine + " is free " + range(lang, from, to) + ". From which other date do you need it? Type the day and month, then press hash.");
    }

    public static String askMonth(String lang, String machine, LocalDate from, LocalDate to) {
        return t(lang, range(lang, from, to) + " भी " + machine + " खाली नहीं है। आपको किस महीने में चाहिए? महीने का नंबर दबाइए, जैसे दिसंबर के लिए 1 2, फिर हैश।",
                machine + " is not free " + range(lang, from, to) + " either. In which month do you need it? Type the month number, for example 1 2 for December, then press hash.");
    }

    public static String offer(String lang, String machine, LocalDate from, LocalDate to) {
        return t(lang, "आपको सबसे जल्दी " + range(lang, from, to) + " " + machine + " मिल सकता है। इसे बुक करने के लिए 1 दबाइए। स्टाफ से बात करने के लिए 2 दबाइए।",
                "The earliest you can get a " + machine + " is " + range(lang, from, to) + ". Press 1 to book it. Press 2 to talk to our staff.");
    }

    public static String noneInMonth(String lang, String machine, int m) {
        return t(lang, month(lang, m) + " में इतने दिनों के लिए कोई " + machine + " खाली नहीं है। हमारे अधिकारी जल्दी आपको कॉल करके दूसरी तारीख बताएँगे। धन्यवाद।",
                "No " + machine + " is free for those days in " + month(lang, m) + ". Our officer will call you soon with another date. Thank you.");
    }

    public static String booked(String lang, String machine, String unit, LocalDate from, LocalDate to, long number) {
        return t(lang, "आपकी बुकिंग हो गई। " + machine + ", " + range(lang, from, to) + "। मशीन नंबर " + unit + "। आपका बुकिंग नंबर " + number + " है। "
                        + "भुगतान की पूरी जानकारी धरती ऐप में मिलेगी, और भुगतान भी वहीं से कीजिए। ऑपरेटर तय होते ही भुगतान की याद दिलाने के लिए आपके फ़ोन पर SMS आएगा। धन्यवाद।",
                "Your booking is done. " + machine + ", " + range(lang, from, to) + ". Machine number " + unit + ". Your booking number is " + number + ". "
                        + "The payment details will be in the Dharti app, please pay there. Once an operator is assigned, you will get an SMS reminder to pay. Thank you.");
    }

    public static String status(String lang, String machine, String unit, LocalDate d, LocalDate last, long number, String status) {
        String state = switch (status) {
            case "CONFIRMED" -> t(lang, "पक्की है", "confirmed");
            case "ON_THE_WAY" -> t(lang, "मशीन रास्ते में है", "on the way");
            case "DONE" -> t(lang, "काम पूरा हो गया है", "completed");
            case "CANCELLED" -> t(lang, "रद्द हो गई है", "cancelled");
            default -> t(lang, "दर्ज है, स्टाफ पुष्टि करेगा", "booked, waiting for staff to confirm");
        };
        return t(lang, "आपकी आखिरी बुकिंग, नंबर " + number + ", " + machine + " " + unit + ", " + range(lang, d, last) + ", अभी " + state + "। स्टाफ से बात करने के लिए 1 दबाइए। बाकी के लिए फ़ोन रख दीजिए।",
                "Your last booking, number " + number + ", " + machine + " " + unit + ", " + range(lang, d, last) + ", is " + state + ". To talk to our staff, press 1. Otherwise you can hang up.");
    }

    public static String noBooking(String lang) {
        return t(lang, "आपकी कोई बुकिंग नहीं मिली। बुक करने के लिए दोबारा कॉल करें। धन्यवाद।",
                "We found no booking for you. Call again to book. Thank you.");
    }

    public static String askComplaint(String lang) {
        return t(lang, "शिकायत किस बारे में है? मशीन खराब हुई तो 1, ऑपरेटर नहीं आया तो 2, बिल गलत है तो 3, कुछ और हो तो 4 दबाइए।",
                "What is the complaint about? Machine broke down, press 1. Operator did not come, press 2. Wrong bill, press 3. Something else, press 4.");
    }

    public static String complaintSaved(String lang, long number) {
        return t(lang, "आपकी शिकायत नंबर " + number + " दर्ज हो गई है। हमारे अधिकारी आपको वापस कॉल करेंगे। अभी अधिकारी से बात करने के लिए 1 दबाइए, नहीं तो फ़ोन रख दीजिए।",
                "Your complaint number " + number + " is registered. Our officer will call you back. To talk to the officer now, press 1. Otherwise you can hang up.");
    }

    public static String sorry(String lang) {
        return t(lang, "माफ़ कीजिए, समझ नहीं आया। कृपया दोबारा कॉल करें। धन्यवाद।",
                "Sorry, we did not get that. Please call again. Thank you.");
    }

    public static String bye(String lang) { return t(lang, "धन्यवाद।", "Thank you."); }

    public static String retry(String lang, String prompt) {
        return t(lang, "माफ़ कीजिए, फिर से। ", "Sorry, once more. ") + prompt;
    }
}
