# Dharti360 · The khata that can't lie

**Odoo Hackathon · Team 21 · fathima-004 and Pankaj0304 · 2 developers · 16 hours**

Dharti Agri Rentals owns 8 tractors, 5 seed drills, 2 combine harvesters, 2 straw reapers and a store of small tools, and employs 10 operators. It serves about 1,200 farmers in 40 villages near Indore. Today a missed call disappears, an hour stuck in mud becomes a disputed bill, a cracked sprayer goes straight to the next farmer, and dues live in a paper khata.

**Dharti360 makes every rupee and every hour traceable to its proof.** On the owner's dashboard you can click any number, for example the dues owed by one village, and follow it to the farmer, the invoice line, the job sheet, and the meter photos and farmer OTP behind it. The database itself refuses bad data: double bookings, dispatching a machine that is overdue for service, editing frozen terms, and unbalanced money.

> **Honesty note.** This is a plan written before coding. Each scope row below is marked **Planned** and is changed to **Built** only when it works on live Postgres data. Anything simulated (phone channels, the UPI confirmation, the demo OTP, pre-recorded clips) is **labelled in the UI**. Every dashboard figure is computed from transactions created by our own domain functions; nothing is hard-coded. Items under *Roadmap* are not claimed.

### Odoo's guidelines, and where this plan meets them

| Guideline | How we meet it |
|---|---|
| **Must:** real-time or dynamic data, no static JSON | All data lives in Postgres, created through our own domain functions (season seed, not JSON). The dashboard and dispatch board update live over SSE. → [Integrity](#integrity-enforced-by-the-database) |
| **Must:** responsive, clean UI with a consistent colour scheme and layout | One design-token set (plum/teal, 4 px spacing scale, two type sizes), shadcn components everywhere, phone screens (counter, operator, farmer) built mobile-first at 360 px; dispatch board and dashboard are desktop screens that scroll horizontally on a phone. → [UI and navigation](#ui-and-navigation) |
| **Must:** validate user input robustly | Three layers: form, server (shared Zod schemas) and database (CHECK, UNIQUE, exclusion, triggers). Clear Hindi/English errors from one shared error map. → [Validation](#validation) |
| **Must:** intuitive navigation, proper menu placement and spacing | A role-based sidebar with at most 6 items, breadcrumbs, one primary action per screen in the same place, and a bottom tab bar on phones. → [UI and navigation](#ui-and-navigation) |
| **Must:** proper Git use by every member | Both commit from hour 1 on `main`, with small feature commits named by convention. Each file has an owner, and every test is written by the person who wrote the feature. → [Delivery](#delivery) |
| **Nice:** backend APIs, data model, local database | Documented REST endpoints, a normalised schema with SQL constraints, and Postgres running locally in Docker. → [API](#api) |
| **Nice:** understand AI and code snippets | Every file has an owner who can explain it. AI-assisted code is reviewed and adapted before commit, and the concepts are listed in [What we can explain](#what-we-can-explain). |
| **Nice:** offline / local first | Runs entirely on one laptop with no internet: local Postgres, OpenCV.js and fonts bundled (no CDN), and phones on the laptop's hotspot over **local HTTPS** (needed for cameras). The operator's job-sheet draft survives loss of signal. → [Local first](#local-first) |
| **Nice:** trendy tech only where it adds value | Each library is justified by a requirement: OpenCV.js for inspection, SSE for live boards, exclusion constraints for double booking. No AI model, blockchain or cloud service included for show. |

[Scope](#scope) · [Integrity](#integrity-enforced-by-the-database) · [Intake](#1-intake) · [Dispatch](#2-dispatch-and-fair-queue) · [Field jobs](#3-field-job-sheet) · [Counter](#4-tool-counter-and-video-inspection) · [Maintenance](#5-maintenance-and-breakdowns) · [Money](#6-money-ledger-and-owner-dashboard) · [Access](#access-and-privacy) · [Architecture](#architecture) · [Delivery](#delivery) · [Tests](#tests) · [Demo](#demo)

---

## Scope

**Two deep journeys, plus thin but real flows for every scene in the brief**, all written to one event timeline and one ledger.

| Journey | Starts | Evidence | Ends |
|---|---|---|---|
| **Field work** (tractor, drill, harvester, reaper, with Dharti's operator) | Operator starts the job, farmer confirms with an OTP | Meter readings, approved pauses, acres, field photo, diesel | Farmer confirms the job sheet, the bill is posted, engine hours update |
| **Take-home tool** (sprayer, pump) | QR scan, guided capture, deposit, handover | Custody timestamps, before/after frames | Return stops the clock, inspection controls reissue, settlement controls the refund |

| Scene in the brief | Feature | Status |
|---|---|---|
| **Calls before the monsoon** | Channel simulator → missed-call callback ticket · typed Hindi/Hinglish parser · field saved once in acres (bigha factor per district) · group booking for 20 families at an agreed rate · Hindi confirmation via `wa.me` | Planned |
| **After the 100 mm rain** | Dispatch board (machines + operators, travel buffers) · fair token queue with public board · overrides need a reason and approver · **rain-day reschedule** for a village · operator leave | Planned |
| **Stuck in the black soil** | Operator phone job sheet: meter photos, approved pause, acres, field photo, farmer OTP → bill · diesel log per machine and job · **diesel anomaly flag** | Planned |
| **Whitefly in August** | 40 requests vs 12 sprayers: waitlist in token order · QR checkout/return · late days · **video compare-and-box** · damage from deposit · overdue escalation | Planned |
| **Wheat harvest in March** | Service due by engine hours (**DB blocks dispatch**) · spare-part reorder flag · breakdown → mechanic alert → waiting farmers notified · unfinished acres reassigned · **straw reaper booking created automatically** | Planned |
| **After the wheat is sold** | One itemised bill per farmer · cash / UPI (simulated) / **pay after mandi** · reminders · 0% GST · operator pay from job hours · **subsidy claim** states · **loan EMI** in "cash out next 30 days" · live dashboard with **drill-down** · CSV export | Planned |

**Rates from the brief:** tractor + rotavator ₹1,000 per billable hour · seed drill ₹900 per acre · harvester ₹2,000 per acre · small tools ₹300 per day with a ₹1,000 deposit. The terms agreed at booking are **frozen on the booking**, so later rate changes never alter an existing bill.

### Money rules

| Rule | Decision |
|---|---|
| Amounts | **Integer paise** everywhere (`bigint`), formatted only for display. No floating point. |
| Billable hours | Engine hours minus approved pauses, rounded to the nearest 0.25 h |
| Acres | Serviced acres to 2 decimals, confirmed by the farmer's OTP |
| Tool days | Counted from handover to receipt. **A 2-hour grace period**, then each started day is charged (rounded up) |
| Late days | Charged at the day rate as a separate invoice line |
| Group rate | Stored on the parent group agreement and **copied and frozen onto each child job** at confirmation |
| Damage | Lower of the repair cost and the component's pre-rental value, from the versioned rate card, only after staff confirmation |
| Tax | 0% GST for farm machinery hire, stored as a configurable rate |

---

## Integrity enforced by the database

These rules live in Postgres (raw SQL migrations), not only in application code. Each one is demonstrated live in the **"Try to break it" panel**, which attempts the bad action and shows the constraint name Postgres returned.

| Rule | Mechanism | Panel button |
|---|---|---|
| A machine, attachment or operator is never promised twice, **travel time included on both sides** | `blocked_from = starts_at - travel_before` and `blocked_to = ends_at + travel_after`. `travel_before` comes from **the same resource's previous reservation's village** to this job's village (the depot if there is none), and `travel_after` to the next one, looked up in `travel_time` and stored on each row, then `EXCLUDE USING gist (resource_id WITH =, tstzrange(blocked_from, blocked_to, '[)') WITH &&) WHERE state IN ('HELD','CONFIRMED','ACTIVE')` on `resource_reservation`. One row per resource, all inserted in one transaction | Book the same tractor from two tabs |
| A machine past its service limit can't be dispatched | `BEFORE INSERT/UPDATE` trigger on `job` compares `engine_hours` with `next_service_at` | Dispatch the harvester that's 80 h overdue |
| Agreed terms can't change after confirmation | Trigger rejects updates to `booking.terms` (rate, pricing mode, deposit) once `state <> 'REQUESTED'` | Edit a confirmed bill's rate |
| Money always balances | Double-entry `ledger_line` rows. A **deferred constraint trigger** checks `SUM(debit) = SUM(credit)` per `journal_entry` at commit | Post an unbalanced entry |
| State changes follow the allowed path | `booking_transition` table of allowed (from, to) pairs plus a trigger | Jump a booking from Requested to Paid |
| Webhooks and scans are processed once | `UNIQUE (provider, event_id)` on events, `UNIQUE (asset_id) WHERE state = 'ACTIVE'` on rentals | Replay the same scan or webhook |

**Season clock.** An `app_clock` table holds the simulated time, and every piece of code reads time through one `now()` helper (built by hour 3, with base fixtures). An admin control advances it (June → August → March). Once both journeys work (hour 8), the **season seed calls our own domain functions** (create booking, start job, return tool, record payment) to generate about 300 bookings across the season, including diesel fills, damages and partial payments. No static JSON. Every number on the dashboard, including "Rampur dues" and the diesel flag, comes from these transactions.

---

## 1. Intake

- **One inbox for every channel.** A labelled channel simulator posts WhatsApp messages, voice-note transcripts, calls, missed calls and walk-ins to the same intake API a real provider would use. Every event is **saved before processing**, de-duplicated by `(provider, event_id)`, and stays visible until it is resolved.
- **A missed call creates a callback ticket** with an owner and a due time. **It never creates a booking by itself.**
- **Typed Hindi/Hinglish parser (rule-based, no API key):** machine aliases (रोटावेटर, सीड ड्रिल, हार्वेस्टर, स्प्रेयर), Hindi numerals, **बीघा → acres using the village's district factor**, आज/कल/परसों resolved in India time, and village names matched loosely. It outputs intents with per-field confidence, and staff correct anything highlighted. *"कल दो दिन के लिए स्प्रेयर चाहिए, और मेरा कितना बाकी है?"* ("I need a sprayer for two days from tomorrow, and how much do I owe?") becomes two tasks: a booking draft and a dues query. The dues query requires the farmer to be verified first.
- **Farmers and fields:** each field is saved once with its original unit, the conversion factor and its source, and acres. Returning farmers never repeat themselves. A family sharing a phone is asked who is calling.
- **Group booking:** one parent agreement with child jobs per family, the agreed group rate, and individual balances.
- **Confirmation** in Hindi through a prefilled `wa.me` link, tracked as drafted → sent. *Optional, last:* a voice button using the browser's speech recognition, labelled "uses Google speech service, needs internet".

## 2. Dispatch and fair queue

- **Dispatch board:** a resource timeline (tractors, drills, harvesters, operators) with travel buffers drawn between villages from a `travel_time` table. A **Move** action on a job picks a new resource or slot; moving into a clash is refused by the exclusion constraint.
- **Fair queue:** order is **agricultural deadline first, then original request time**. The **public board** shows tokens and estimated windows only, never names, phones or balances. An override (the sarpanch's cousin) needs a reason and an approver, and the board shows both.
- **Rain day:** choose a village and a date. Affected bookings move forward in queue order, work in progress stays frozen, the old slot is kept until a new one is secured, and every affected farmer gets a Hindi draft. The 100 mm advisory is a configurable trigger.
- **Capacity is explained on screen**: "20 requests, 5 drills → at most 5 seed-drill jobs at once".

## 3. Field job sheet

A mobile view in the same app (installable as a PWA) for the operator:

1. **Pre-start check** (oil, coolant, tyres, belts, hydraulics). A failed critical item blocks dispatch and opens a repair.
2. **Start:** opening meter photo, then the **farmer's job OTP** (separate from login OTPs; shown on screen in demo mode).
3. **Work:** approved pauses with a reason (stuck in mud) and diesel fills (litres, price, meter, receipt photo).
4. **Finish:** closing meter, acres done, field photo, farmer OTP. **The calculation is shown in Hindi.**
5. **Post:** the bill comes from the job sheet. Engine hours, operator pay and service due update separately.

**Example:** meter 1,240 → 1,245, with 1 approved hour stuck in mud. That's 5 engine hours, 4 billed, **₹4,000**.
**Diesel anomaly:** litres per engine hour compared with the fleet median for that machine type, over at least 5 fills. Anything beyond 1.5× is **flagged for review** with the sample size shown ("1.8× median, 7 fills"), never treated as proof of theft.
**Operator view:** today's jobs · availability and leave · **my earnings** from approved hours.

## 4. Tool counter and video inspection

**Equipment register:** each model sets its rate, deposit, components and a **versioned guided-capture template**. Each unit gets an asset ID, serial number and **QR labels**. Batteries and chargers are scanned as separate components. **Scanning the wrong unit or a swapped battery blocks the handover.**

**Checkout:** scan → guided capture (a short clip per step: front/back, tank seams, battery and charger, hose and nozzle, spray test) → deposit and acknowledgement → **the timer starts at physical handover**. The template version is pinned to the rental.

**Return:** scan → **the timer stops at the moment of receipt**, even if upload or inspection is slow → the same template is captured again → comparison.

**Compare-and-box (image alignment and difference, not "AI"):**
runs in the browser in a **Web Worker with OpenCV.js**, for each step:
1. Pick the sharpest frame (Laplacian variance). Blurry or dark frames are **retaken at the counter**.
2. Align the return frame to the checkout frame (ORB keypoints, RANSAC homography, warp).
3. Absolute difference, threshold and morphology → changed regions. Areas marked as **existing damage at checkout are masked out**.
4. Changed area above the step's threshold → **red box** and "suspected"; below → "pass"; quality-gate failure → "retake".

Staff see checkout and return frames side by side and choose **Confirm damage / Old mark / Retake**. **Nothing is charged automatically.** Confirmed damage picks a line from the **versioned damage rate card**. The spray test is always required, because video can't see internal faults. *Fallback:* if alignment fails on a pair, the same screen offers a manual "mark the damage" tool, labelled as manual. The demo uses a **pre-recorded clip pair, and we say so**. The fixture clips are shot on a **fixed stand against a plain printed background** with the same lighting at checkout and return, so alignment is reliable. Thresholds are tuned on those clips at the hour-5 checkpoint.

**Settlement (sprayer 3 days late, cracked tank):** hire 2 × ₹300 = ₹600 · late 3 × ₹300 = ₹900 · damage = lower of ₹250 repair and ₹640 pre-rental tank value = ₹250 → **deposit refund ₹750, amount due ₹1,500**. If responsibility isn't established, the full deposit is returned and the unit stays quarantined.

**Demand and overdue:** 40 requests vs 12 sprayers → 12 confirmed, 28 waitlisted. Each clean return offers the unit to the next token in order with an `offer_expires_at` of 2 hours (on the season clock). The worker loop moves an expired offer to the next token, and staff can also confirm or skip; every expiry and skip is recorded. Overdue tools escalate: reminder 24 h and 2 h before due → follow-up on day 1 late → manager on day 3 → **recovery case on day 7** (the silent pump-holder) → affected future bookings are contacted.

## 5. Maintenance and breakdowns

- **Service by engine hours:** each unit has an interval and `next_service_at`. The trigger blocks dispatch past the limit, and the board shows hours remaining.
- **Spare parts:** stock, reorder level and compatible models. Parts below reorder level are flagged on the dashboard.
- **Breakdown button** (operator): the job is paused, a **repair order** goes to the mechanic with photo and location, the harvester leaves the schedule, a belt is reserved or a purchase request raised, and **the 3 waiting farmers get Hindi drafts** offering new windows.
- **Partial work:** 3 of 5 acres done → only 2 acres reassigned. The farmer gets one bill of ₹10,000, allocated ₹6,000 / ₹4,000 between the two machines.
- **Straw reaper:** completing a harvest job **automatically creates a linked straw-reaper booking** awaiting farmer confirmation, because stubble burning costs farmers their Kisan Samman Nidhi and MSP sales.
- **Complaints:** one ticket form linked to the booking, asset or invoice, with category, status and resolution. The category "equipment stopped working" also flags the unit for inspection.

## 6. Money: ledger and owner dashboard

**Double-entry ledger.** Every money event posts a balanced journal entry.

| Event | Debit | Credit |
|---|---|---|
| Job billed ₹4,000 | Farmer receivable 4,000 | Hire revenue 4,000 |
| Deposit taken ₹1,000 | Cash 1,000 | **Deposit liability** 1,000 |
| Damage ₹250 approved | Deposit liability 250 | Damage recovery 250 |
| Refund ₹750 | Deposit liability 750 | Cash 750 |
| UPI ₹2,000 received | UPI clearing 2,000 | Farmer receivable 2,000 |

Deposits are a **liability, not revenue**. Entries are append-only: corrections are reversing entries, never edits.

- **Invoices:** one itemised bill per farmer (each job, acre, hour, late day, adjustment), with **0% GST** (the tax rate is configurable).
- **Proof QR on every bill:** each printed or shared Hindi bill carries a QR code. The farmer scans it and sees the **farmer-safe proof** for every line: meter photos, approved pause and reason, acres, the time of their OTP confirmation, and for tools the checkout and return frames. It uses a signed, read-only link that **expires after 90 days** and contains no other farmers' data, staff-only notes or damage-review comments. In the demo the QR encodes the laptop's network address (phone on the laptop's hotspot), tested at hour 13. The khata that can't lie, on the farmer's own phone.
- **Payments:** cash with a numbered receipt · UPI through a **labelled simulated confirmation** with an idempotency key · **pay after mandi**, which stores the crop and agreed date. Partial payments are allocated across invoices.
- **Reminders:** 3 days before, on the due date and after a miss. Cancelled automatically when paid. Paused while disputed.
- **Operator pay:** one query over approved job-sheet hours × the operator's rate.
- **Subsidy claim:** the 40% harvester subsidy moves Draft → Submitted → Verified → Approved → Paid (or Rejected → Resubmitted), with a timeline. Expected subsidy is **never counted as cash**.
- **Loan EMI:** due dates feed a **"cash out, next 30 days"** panel next to expected collections.

**Owner dashboard** (today · week · season, filtered by village and machine), **live over SSE**:
- **Which machines made money:** revenue minus diesel, operator pay and repairs (operating contribution)
- **Which sat idle:** productive hours ÷ available hours
- **Who owes us:** dues by village and age
- **Can we cover the next EMI**
- **Should we match the Punjab crews' rate:** our cost per acre vs their quote
- **Demand we lost:** requests declined for capacity

**Every figure drills down** to farmer → invoice line → job sheet or rental → evidence. **Export to CSV** to share the numbers.

---

## Access and privacy

| Role | Sign-in | Can do |
|---|---|---|
| Admin / owner | Email + password (bcrypt, session cookie) | Everything: equipment, templates, QR labels, rates, approvals, restrictions, all money, dashboard |
| Store manager | Email + password | Inbox, bookings, counter, inspections, ID check |
| Operator | Phone + PIN | Job sheet, diesel, breakdown, earnings |
| Mechanic | Email + password | Repair orders, service queue, parts |
| Farmer | Phone + demo OTP (shown on screen and labelled "demo OTP", never called verified) | Own bookings, bills, deposit status, complaints |

- **Seeded accounts** exist for every role and are listed on the login page in demo mode. Permissions are checked on **every server action**, including in demo mode. Google sign-in for staff is on the roadmap.
- **Farmer ID at the counter, first visit only:** staff check any one ID (Voter ID, ration card, Aadhaar, KCC, driving licence or PAN). We store the **type, last 4 digits, verifier, time and consent**, never a full Aadhaar number, Aadhaar OTP or ID scan. **No Aadhaar verification is simulated.**
- **Restrictions** (credit, bookings, equipment) record the reason, approver and expiry. A whole family sharing a phone is never blocked automatically.
- Evidence files sit outside the public web root and are served only after a role check. OTPs and secrets never appear in logs.

---

## UI and navigation

- **Design tokens, defined once** as CSS variables: plum `#714B67` (primary), teal `#017E84` (links and focus), surface `#FFFFFF` / `#F8F9FA`, text `#212529`, divider `#DEE2E6`, plus status colours that always come with an icon and label (due, overdue, failed, done). A **4 px spacing scale** (4, 8, 12, 16, 24, 32), 14 px tables on desktop, 16 px controls and 44 px tap targets on phones. Fonts: system sans and Noto Sans Devanagari, bundled locally.
- **Navigation by role**, with at most 6 items each:

| Role | Menu (desktop sidebar, bottom tab bar on phones) |
|---|---|
| Owner | Dashboard · Dispatch · Bookings · Money · Fleet · Settings |
| Store manager | Inbox · Counter · Bookings · Overdue · Farmers |
| Operator | Today · Job sheet · Earnings |
| Mechanic | Repairs · Service due · Parts |
| Farmer | Home · Bills · Bookings · Help |

- **The same layout on every screen:** breadcrumb and title top left, **one primary action top right**, then search, filters and group-by, then the content. Records open with a **stage bar** (Requested → … → Paid), tabs, and an activity timeline.
- **Responsive scope, stated honestly:** the counter, operator, mechanic and farmer screens are built for a 360 px phone first. The **dispatch board and owner dashboard are desktop screens**; on a phone they stay usable with horizontal scroll and stacked cards, but we demo them on the laptop.
- **Language toggle** (हिंदी / English) and the clock control sit in the top bar, in the same place everywhere.
- **Empty, loading and error states** are designed for every list, so a screen never looks broken or blank.

## Validation

Every input is checked in **three layers**, so bad data can't get in through the UI, the API or a script:

| Layer | What it does |
|---|---|
| Form | The same **Zod schema** as the server, with errors shown inline as the user types. One shared Zod error map turns each error into a message key from `hi.json` / `en.json`, so no form has hand-written messages |
| Server | Every server action and API route parses input with Zod and **rejects anything that fails**. Role checks run before any write |
| Database | `CHECK`, `NOT NULL`, `UNIQUE`, foreign keys, the exclusion constraint and the triggers. The final guarantee |

**Examples of rules:**
- Phone: 10 digits starting 6–9. Duplicate farmer phones are allowed only with an explicit "family member" flag.
- Field area: greater than 0 and at most 200 acres. A bigha entry needs a district factor.
- Meter: end ≥ start, and a jump over 24 h in one job is refused. **Acres done ≤ the field's acres.**
- Pauses: an approved pause can't exceed the job's duration, and every pause needs a reason.
- Dates: return after pickup, and no booking in the past on the season clock.
- Money: integer paise, never negative. A refund can't exceed the deposit held. A payment can't exceed the amount due without an explicit advance.
- Diesel: litres between 1 and 400, price within a configured range.
- ID: last 4 digits only, exactly 4 digits. A full 12-digit number is refused.
- OTP: 6 digits, expires after 5 minutes, at most 3 attempts.
- Uploads: images and short clips only, size-limited, with the type checked on the server.
- Parser output is treated like user input: a person confirms it before it becomes a booking.

## Local first

The whole system runs **on one laptop with no internet**, which matches how Dharti's store works in a village:
- **Postgres in Docker** on the laptop, with the Postgres and Node images **pulled before the event** (Docker needs internet to fetch images). A native Postgres install is the fallback. No cloud database, no backend-as-a-service tool.
- **OpenCV.js, fonts and icons bundled** in the app. Nothing loads from a CDN.
- **Phones connect over the laptop's hotspot via local HTTPS.** Browsers allow the camera (guided capture, QR scanning) only on HTTPS or localhost, so the app is served with a **mkcert** certificate and its root certificate is installed on the demo phones. This is set up and tested in hours 0–3, **on the exact phones we'll demo with** (Android preferred; an iPhone needs the profile installed and full trust switched on in Settings). The proof QR is shown on a team phone with the certificate installed, because a judge's own phone would show a certificate warning.
- **The operator's job-sheet draft survives loss of signal:** it's kept in the phone's localStorage and sent with a **Retry** button carrying an idempotency key, so a double submit never creates two jobs. (Full offline use with a service worker is on the roadmap; we don't claim it.)
- The only feature that needs internet is the optional voice button (browser speech service), and it's labelled as such.

## API

Server actions serve our own UI. **REST routes are built only where something outside the UI calls them**: the channel simulator, the operator phone's retry, the farmer's proof QR and the CSV export. All bodies are Zod-validated, and every route checks the caller's role. Other actions (bookings, moves, rentals, inspections, payments) are the same domain functions, called as server actions, and can be exposed as routes later.

| Method & path | Purpose |
|---|---|
| `POST /api/intake/events` | Channel simulator or provider webhook; idempotent on `(provider, event_id)` |
| `POST /api/jobs/:id/start` · `/finish` | Operator job sheet with meter, photos and farmer OTP; idempotency key required |
| `GET /api/proof/:token` | Read-only farmer proof behind the bill QR |
| `GET /api/reports/dashboard.csv` | Export with the filters applied |

## Architecture

**One Next.js (TypeScript) app + PostgreSQL.** Two people, one codebase and one language, so either of us can explain any file.

| Layer | Choice |
|---|---|
| App | Next.js App Router, server actions, Zod validation |
| UI | Tailwind + shadcn/ui (including its data-table for every list) in an Odoo-inspired back-office layout: plum `#714B67`, teal `#017E84`, search and filters, stage bars, activity thread. **No Odoo logo, name or wording anywhere in the app**; the product is Dharti360. |
| Data | PostgreSQL + Prisma for models. **Constraints, triggers and the exclusion rule are in raw SQL migrations** (Prisma can't express them) |
| Live updates | Server-Sent Events from an outbox table |
| Vision | OpenCV.js in a Web Worker. Fallback: a ~50-line Python script that writes results to the DB, used only if the hour 5 checkpoint fails |
| QR | `html5-qrcode` (scan), `qrcode` (labels) |
| Jobs | Transactional outbox + one worker loop (reminders, notifications, offers) |

**One answer, given by both of us:**
- **"Why Next.js?"** Two people, one language, one codebase, so either of us can explain any file. Every business rule that matters is enforced in Postgres, so the framework is replaceable. We can show you the SQL.
- **"Why not Odoo?"** Odoo could model job sheets. What we needed is guarantees at the database level: a per-resource exclusion constraint that includes travel time, a ledger that can't be unbalanced, frozen terms and blocked dispatch, enforced by Postgres. Plus the video inspection and a Hindi parser for the store counter. Building our own stack let us prove those in 16 hours.

```
app/            role views (admin, counter, operator, mechanic, farmer), simulator, try-to-break-it
lib/domain/     booking, dispatch, job, rental, inspection, ledger, maintenance (pure functions + transactions)
lib/parser/     Hindi/Hinglish intent parser + tests
lib/vision/     OpenCV.js worker: quality gate, align, diff, box
prisma/         schema + migrations/ (raw SQL: exclusion, triggers, ledger balance) + seed via domain functions
messages/       hi.json, en.json, Hindi message templates
tests/          integration tests against a real Postgres
```

---

## Delivery

**Ownership:** Pankaj owns the database, domain logic, dispatch board and money screens. Fathima owns the app shell, store counter, video inspection, operator job sheet, inbox UI and owner dashboard.

**Tests are written in the same block as their feature**, not saved for the end.

| Hours | Pankaj | Fathima | Checkpoint |
|---|---|---|---|
| 0–3 | Schema, SQL migrations (exclusion with travel on both sides, service trigger, frozen terms, ledger balance, transitions), `app_clock` + `now()`, **base fixtures** (fleet, villages, travel times, farmers, fields) | App shell, shared components (shadcn data-table), role logins, hi/en strings with one Zod error map, **mkcert HTTPS and camera access tested on a real phone** | **Hour 3: the clock runs, base fixtures load, both views read them** |
| 3–5 | Booking + reservation transaction (travel from the previous job), group agreements, queue, intake API, parser · tests: `double-booking`, `parser`, `group-rate` | Counter: QR, guided capture, **OpenCV.js pipeline on the fixture pair** | **Hour 5: the fixture pair gives "pass" and "suspected", or we switch to the fallback** |
| 5–8 | Rental custody, money rules, settlement, ledger postings, waitlist with expiring offers · tests: `ledger`, `money-rules`, `job-billing`, `idempotency` | Return comparison screen, operator job sheet (draft kept through signal loss, retry with idempotency key) | **Hour 8: one sprayer and one tractor job run end to end with bills, then the season seed generates ~300 bookings through the domain functions** |
| 8–11 | Dispatch board (data + UI), Move, rain day, breakdown, straw reaper, diesel anomaly query · tests: `rain-day`, `service-block` | Owner dashboard + drill-down + SSE (start on base fixtures plus the bookings from the hour-8 journeys, then switch to the season seed) | |
| 11–13 | Payments, reminders, subsidy, EMI, operator pay, complaints form · test: `permissions` | Inbox UI, diesel-flag display, try-to-break-it panel, **proof QR on bills**, vision helper tests | |
| 13–14 | Run all tests and fix failures | **15-minute hallway test:** hand the phone to someone outside the team, watch them book and return a tool unaided, fix the first three things they stumble on · fixture reset, stopwatch rehearsal | **Hour 14: feature freeze, and record a full backup demo run** |
| 14–16 | Rehearse twice, record the submission video | | |

**Git:** both commit **from hour 1, small and often**, to the single `main` branch, pulling with rebase before each push. Messages follow `feat:`, `fix:`, `test:` and `chore:` and name the module (`feat(ledger): post refund entry`). Each commit is one feature or fix that builds. Each person commits their own work, so the history shows who built what. **Only Pankaj edits `schema.prisma` and the migrations** (Fathima asks for a field, and he adds it) to avoid conflicts. Both commit at least every 45 minutes, and `git shortlog -sn` is checked at each checkpoint (hours 3, 5, 8, 11). Nobody pushes the other's work. Secrets stay in `.env`, with variable names in `.env.example`. **If Fathima's hours 11–13 slip:** cut the proof QR first, never the try-to-break-it panel. The 360 px layout is built into each screen as it's made (mobile first), not left as a polish pass. **If we're behind at hour 8:** keep the constraints, the two journeys, the ledger and the video; then add scene flows in demo order; the voice button goes last.

## Tests

Real automated tests in `tests/`, run against Postgres:

1. `double-booking.test.ts`: two concurrent reservations for the last sprayer; exactly one commits. A tractor with an overlapping travel buffer is rejected. Inserting a job between two others updates the next job's travel buffer in the same transaction, or rolls back if that creates a clash.
2. `ledger.test.ts`: an unbalanced journal entry fails at commit. The ₹750 refund / ₹1,500 due scenario produces the expected balances.
3. `job-billing.test.ts`: 1,240 → 1,245 with 1 approved pause gives ₹4,000. Partial harvest gives one ₹10,000 bill split 6,000 / 4,000.
4. `idempotency.test.ts`: the same webhook or scan replayed creates one event, one receipt and one ledger entry.
5. `service-block.test.ts`: dispatching a machine past `next_service_at` raises the trigger error.
6. `parser.test.ts`: 15 Hindi/Hinglish phrases → expected intents, acres and dates.
7. `permissions.test.ts`: a store account can't read another farmer's invoice or call admin actions.
8. `validation.test.ts`: meter end below start, acres above the field size, a 12-digit ID and an over-limit refund are each rejected by both the Zod schema and the database.
9. `money-rules.test.ts`: amounts stay integer paise; a return 2 h 10 min late is charged 1 extra day, and one within the 2-hour grace period is charged none.
10. `group-rate.test.ts`: changing the parent group rate after confirmation doesn't change any child job's frozen rate.
11. `rain-day.test.ts`: rescheduling a village keeps the original queue order and never creates an overlap.

## Demo

6 minutes, 5 beats, on a phone and a laptop, rehearsed with a stopwatch. A **full backup recording** made at hour 14 is kept ready in case anything fails live. The live capture happens only if a beat finishes early.

| Time | Beat |
|---|---|
| 0:00–1:30 | **Monsoon.** Missed call → callback ticket. Typed *"12 बीघा रोटावेटर कल"* ("12 bigha, rotavator, tomorrow") → parsed → booking → Hindi WhatsApp confirmation. Rain day: the fair queue and public board reschedule a village |
| 1:30–2:45 | **Field job.** Operator phone: meter 1,240 → 1,245, 1 h stuck in mud, farmer OTP → **₹4,000 bill**. The diesel flag shows on another tractor, with its sample size |
| 2:45–3:45 | **August.** Sprayer back 3 days late: **red box on the crack** (labelled pre-recorded pair; a live capture only if time allows) → staff confirm → **₹750 back, ₹1,500 due**. An old-scratch return gets the **full deposit** and the next token gets an expiring offer. The farmer scans the **proof QR** on the bill and sees the evidence |
| 3:45–5:15 | **March + owner.** Harvester breaks → mechanic alerted → 3 farmers notified → straw reaper booked. Dashboard updates live; click **the village with the largest dues in the seed** down to the meter photo and OTP (checked before rehearsal) |
| 5:15–6:00 | **Try to break it:** double booking, overdue dispatch, frozen terms and an unbalanced entry, all refused by Postgres with constraint names on screen. *"The khata that can't lie."* |

## What we can explain

Both of us can explain, in front of the code:
- **Travel time:** taken from the resource's previous job village to the next job village using a village-to-village table (not live GPS). Each reservation stores the travel minutes it used, and inserting a job between two others rechecks both gaps in the same transaction.
- **Exclusion constraints:** `btree_gist` lets a GiST index combine `=` on the resource ID with `&&` (overlap) on a `tstzrange`; `'[)'` lets one booking end exactly when the next starts.
- **Double-entry:** every entry's debits equal its credits. A deferred constraint trigger checks this at commit, so a multi-line entry can be built inside one transaction.
- **Outbox pattern:** the state change and the notification row commit together, so a crash can't lose or duplicate a message.
- **Image alignment:** ORB finds keypoints, RANSAC rejects bad matches, and a homography warps one view onto the other before differencing.

## Roadmap (not claimed)

Google sign-in for staff · read-only share links for owner reports · drag-and-drop dispatch · live WhatsApp and telephony provider · Razorpay checkout and lender EMI · local Whisper for voice notes · trained defect detectors · GPS acreage · full offline sync for every role · OR-Tools scheduling · DigiLocker KYC for large credit.
