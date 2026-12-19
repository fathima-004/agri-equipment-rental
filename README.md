# Agri Equipment Rental Management System

**Odoo Hackathon · Team 21** · fathima-004, Pankaj0304

> The digital backbone of a farm-machinery rental business that has outgrown phone calls and a khata.

> **Status:** planning. This document describes what we are building. Nothing below is implemented yet.

---

## 1. The problem

**Dharti Agri Rentals** hires out farm machines to about **1,200 small farmers across 40 villages** near Indore. Farmers grow soybean in the monsoon and wheat in winter.

**Fleet:** 8 tractors, 5 seed drills, 2 combine harvesters, 2 straw reapers and a store of small tools, run by 10 operators.

| Service | Price | How it works |
|---|---|---|
| Tractor + Rotavator | ₹1,000 / hour | Machine + Dharti's operator + diesel, at the farmer's field |
| Seed Drill | ₹900 / acre | Pulled by a Dharti tractor with an operator |
| Combine Harvester | ₹2,000 / acre | With an operator |
| Small Tools (sprayers, pumps) | ₹300 / day | Taken home against a ₹1,000 deposit |

**How things run today:** requests come in by call, missed call and WhatsApp voice note, and get forgotten. The schedule is in a diary only the manager can read. Acres and hours are argued over at payment time. Dues are written in a khata (credit book). Nobody knows which machine makes money.

### Dharti is not a marketplace

Dharti **owns** every machine and employs every operator. We are building internal software for one rental business. There are no third-party owners and no commission.

Most of the revenue is **field work done by Dharti's operators, priced by the hour or acre**. Only small tools are rented the classic way, going out and coming back. Generic rental software handles only that second case. This system is built for both.

---

## 2. Core principle

> **Every action is tied to a verified identity and recorded on one timeline.**

| Who or what | How it is identified |
|---|---|
| Farmer | Phone number, the same across every channel |
| Equipment | A QR code on every unit, in several places |
| Handover | QR scan + guided photo capture + OTP |
| Work done | Job sheet: hour meter, acres, photo, farmer OTP |

Request → booking → handover → job → bill → payment → return all appear on **one timeline per farmer and per machine**. This replaces the khata and the diary. The dashboard, dispute evidence and the "no request is lost" guarantee all come from it.

---

## 3. How it works

```
STAGE 1: CAPTURE (one inbox for every channel)
  WhatsApp messages · calls · missed calls · voice notes · walk-ins
  → each contact is saved immediately, before any processing
  → matched to the farmer by phone number
  → OUTPUT: intent + details (machine, field, date…)

STAGE 2: ROUTE BY INTENT
  ├─ A) Booking and scheduling
  │     ├─ Small tools  → store counter: QR scan, guided check-out photos, deposit, rental timer starts
  │     └─ Big machines → dispatch with operator, OTP start, job sheet, OTP finish
  ├─ B) Complaints  → answered from data when possible · breakdowns → maintenance · the rest → staff
  ├─ C) Payments    → bill, khata balance, history
  └─ D) Questions   → availability and booking status answered from the database

STAGE 3: RETURN AND CLOSE
  Small tools:  QR scan → guided check-in photos → compare with check-out → staff decide on damage
                → deposit settled automatically → back to available
  Big machines: meter and acres recorded → bill generated → maintenance check by engine hours
```

---

## 4. Modules (mapped to the problem statement)

### 4.1 Request intake: *Calls before the monsoon*
- One inbox for every channel. A **channel simulator** stands in for the WhatsApp number, calls and missed calls in the demo.
- Every contact is **saved before it is processed**. A request can be merged or closed, but never lost.
- Hindi voice notes are converted to text. A **rule-based Hindi parser** pulls out machine, village, area and date. Fields it isn't sure about are highlighted for staff.
- **Farmers and fields:** each field is saved once in **acres**, converted from bigha using the village's district rate, with crop and an optional khasra (land record) number. Returning farmers never repeat themselves.
- **Hindi confirmation** for every booking, sent as a prefilled WhatsApp message.

### 4.2 Booking and scheduling: *After the 100 mm rain*
- The booking moves through **Requested → Confirmed → In progress → Done → Billed → Paid**, or Cancelled.
- **No double booking**, enforced by a PostgreSQL exclusion constraint on the machine and time range, not only by app code.
- **Dispatch board:** machines and operators against time, including **travel time between villages**.
- **Fair token queue**, visible to everyone through a public read-only page. Any queue override needs a reason, which is written to the audit log.
- **Group bookings** (for example a sarpanch booking for 20 families) at the agreed group rate.
- Operator availability, so leave days don't get booked.

### 4.3 Field operations: *Stuck in the black soil*
- **Operator view on the phone** (installable web app, not a separate portal):
  - today's jobs
  - **job sheet:** start and end hour meter, acres done, idle time with a reason, photo of the finished field, **farmer confirms with an OTP**
  - availability toggle
  - **my earnings**, calculated from their job sheets
- **The bill is generated from the job sheet.**
- **Diesel log** against the machine and job, flagged when litres per hour run unusually high.
- A **pre-start check** (oil, coolant, tyres, belts, hydraulics) before every job.

### 4.4 Tool counter: *Whitefly in August*
- **Store manager view:** pending pickups, pending returns, overdue list.
- **Check-out:** scan the unit's QR, take the **guided photos** set for that tool type ("1. tank, 2. nozzle, 3. battery…"), complete the checklist, collect the deposit. The rental timer starts.
- **Check-in:** the QR **must match the unit on the loan**. Guided photos are retaken and shown **side by side** with the check-out photos.
- **Damage:** a person decides. Any AI flag is only a suggestion. A **damage rate card** sets the charges. Late days are charged separately. Damage comes out of the ₹1,000 deposit and the rest is refunded automatically.
- At all times: which tool is with which farmer, and who is late.

### 4.5 Maintenance: *The wheat harvest in March*
- Servicing is scheduled **by engine hours**. Overdue machines are blocked from booking.
- **Spare parts** have minimum stock levels and a "prepare for season" list.
- **Breakdown button:** opens a repair job, alerts the mechanic, and notifies the farmers waiting in line, offering them a reschedule.
- **Straw reaper follow-up:** when a harvest job is finished, a straw reaper booking is drafted automatically, because stubble burning now costs farmers their Kisan Samman Nidhi and MSP sales.
- **Health score (0–100)** for each unit, from servicing record, breakdowns, damage history and diesel trend.

### 4.6 Money: *The owner, after the wheat is sold*
- **One clear bill per farmer**, listing each job, acre and hour. **0% GST**, since farm machinery hire is exempt.
- **Digital khata:** running balance per farmer, with payment by cash, UPI or **"pay after mandi"** credit, and **reminders until paid**.
- Operator pay from logged hours. Tracking for the **40% harvester subsidy claim** and the tractor loan EMIs.
- **Owner dashboard** for today, this week and this season: income and running cost per machine, how busy each machine is, idle machines, **money owed by village**, and a shareable report link.

---

## 5. Roles

| Role | Login | Can do |
|---|---|---|
| **Admin / owner** | Google account on an admin allowlist, plus a test login for judges | Everything. Add equipment and the guided photo templates for each type, generate QR labels, see all payments and earnings, block farmers, manage the admin list. |
| **Store manager** | Staff login | Inbox, bookings, tool check-out and check-in, ID verification at the counter |
| **Operator** | Phone + PIN | Today's jobs, job sheet, diesel log, breakdown button, earnings |
| **Mechanic** | Staff login | Breakdown alerts, service due list, spare parts used |
| **Farmer** | Phone OTP, no app needed | Bills, amount due, history, booking status, through a link sent on WhatsApp |

---

## 6. Identity and privacy

Farmers are verified in a way that fits how they live, and kept within the **DPDP Act 2023**.

- **Identity is the phone number.** Farmers log in with a phone OTP, simulated in the demo.
- **ID check at the counter on the first visit.** The farmer chooses one: Voter ID, ration card, Aadhaar, Kisan Credit Card, driving licence or PAN. **No single ID is required.** Many small farmers have no PAN, and Aadhaar can't legally be made mandatory.
- **We store only:** the ID type, its **last 4 digits**, the name as printed on the ID, who verified it and when, and the consent date. We never store a full Aadhaar number or any biometrics.
- **Verify, then delete:** an uploaded scan of the ID is deleted automatically once staff mark it verified. Only the record that the check was done is kept.
- **Trust that builds over time:** on-time returns, damage history and paid dues decide the deposit amount and "pay after mandi" credit limits. A blocked user is the lowest trust level. New farmers in a group booking can be vouched for by the group leader.
- **Retention:** ID details are deleted 2 years after the farmer's last rental.
- **Future:** paid KYC through DigiLocker via a licensed provider, only for large credit amounts.

---

## 7. Hindi without API keys

| Need | Approach |
|---|---|
| Screens | `hi.json` dictionary with a हिंदी / English toggle, using the Noto Sans Devanagari font stored in the project |
| Confirmations | Our own Hindi templates, sent through `wa.me` prefilled WhatsApp links |
| Speech to text | The browser's built-in speech recognition set to Hindi (`hi-IN`), or Whisper running in the browser |
| Understanding the text | Our own rule-based parser: machine names, units (बीघा / एकड़), dates (आज / कल / परसों), numbers, and loose matching against village names |
| Voice prompt | A recorded human voice |

The app works fully **without any API keys**. Outside services (telephony, LLMs, speech-to-text) are optional add-ons behind interfaces, configured in `.env`, with built-in fallbacks.

---

## 8. Tech stack

| Layer | Choice | Why |
|---|---|---|
| App | **Next.js (App Router) + TypeScript** | Frontend and backend in one codebase, suited to a 2-person team |
| Database | **PostgreSQL** | Exclusion constraints to stop double bookings, JSON fields for checklists, `SKIP LOCKED` for the job queue |
| ORM | **Prisma** (plus one hand-written SQL migration for the constraint) | Type-safe, fast to work with |
| Validation | **Zod** | One set of rules for forms, APIs and parser output |
| UI | **Tailwind + shadcn/ui** | Consistent and quick to build |
| Charts | **Recharts** | Owner dashboard |
| Background jobs | **pg-boss** (a job queue in Postgres) | Intake pipeline, reminders, message outbox, with no Redis |
| QR | `html5-qrcode`, `qrcode` | Scanning in the phone's browser, printable labels |
| Files | Local `/uploads` | No outside storage service |
| Operator view | Installable web app (PWA) | No separate mobile app |

**Not used:** backend-as-a-service tools (Firebase or Supabase), and MongoDB, because the data is relational and needs constraints.

---

## 9. Data model (outline)

```
Village(name, district, bigha_to_acre)        TravelTime(from, to, minutes)
Farmer(name, name_as_per_id, phone, village, id_type, id_last4, id_verified_by/at, consent_at, trust_score, blocked)
Field(farmer, village, acres, crop, khasra_no)        FarmerGroup(name, leader, agreed_rate)
Equipment(type, unit_code, qr, pricing_mode: hour|acre|day, engine_hours, service_interval, health_score, status)
InspectionTemplate(equipment_type, steps[])           Operator(name, phone, hourly_pay, available)
Request(channel, phone, raw_text/audio, intent, extracted, status)   ← saved first, never deleted
Booking(token_no, farmer, field, equipment, operator, slot, state, group, override_reason)
Handover(booking, kind: checkout|checkin, qr_scanned, photos[], checklist, grade)
JobSheet(booking, meter_start, meter_end, acres_done, idle_minutes, photo, farmer_otp_at)
ToolLoan(equipment, farmer, out_at, due_at, in_at, deposit, late_fee, damage, refund)
DieselLog(equipment, job, litres, cost)
MaintenanceOrder(equipment, trigger: hours|breakdown|checklist, parts[], state)   SparePart(stock, min_level)
Complaint(farmer, booking, category, status, resolution)
Invoice(farmer, lines[], tax=0) · Payment(mode: cash|upi|post_mandi) · LedgerEntry
OperatorPay · Loan/EMI · SubsidyClaim
Message(outbox: template, channel, status) · AuditLog(entity, action, user, diff, at)
```

---

## 10. Build priorities (16 hours, 2 people)

1. **Core:** intake inbox and simulator, farmers and fields, booking with no double booking, tool counter, operator job sheet, billing and khata, owner dashboard
2. **Next:** maintenance and the breakdown flow, complaints, guided photo templates, QR labels, Hindi interface
3. **Extra:** AI damage suggestion, straw reaper auto-draft, subsidy and EMI tracking, live telephony

---

## 11. Repository conventions

- Everything goes on the **single `main` branch** (hackathon rule). Commit small and often, and pull before you push.
- Secrets go only in `.env`, never committed. Required variable names are listed in `.env.example`.
- The app must run without any external keys.
