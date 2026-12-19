# Call agent (Exotel) and video inspection

## Packages
- `call/`: Hindi/English keypad call agent, complaints, officer callback list.
- `call/data/FarmData.java`: the only way the call agent reads farmers, machines and bookings.
- `tempdata/`: TEMPORARY implementation of FarmData (`temp_*` tables + demo seed). Replace it with the real
  backend by implementing FarmData and deleting `TemporaryFarmData` (or marking the new class `@Primary`).
- `video/`: guided video inspection clips (upload, list, store comparison result, play back).
- Migration `V2__call_video_tempdata.sql`. The next migration must be V3.

## Run
Needs Python with `pip install edge-tts imageio-ffmpeg` (voice clips).

    $env:DHARTI_CALL_KEY = "<48 lowercase hex characters, kept private>"
    $env:DHARTI_PUBLIC_URL = "https://<tunnel host>"
    .\mvnw.cmd spring-boot:run

Expose port 8080 with a tunnel (cloudflared or ngrok). Base URL for Exotel:
`https://<tunnel host>/api/call/exotel/<DHARTI_CALL_KEY>`

## Call flow
1 Hindi / 2 English → farmer ID + name check → 1 book / 2 status / 3 complaint.
Book: machine → start date → end date (day and month typed together then #, e.g. 2512# = 25 Dec; same date = one day,
at most 30 days) → if no single unit is free for the whole range, another start date → if still full, a month →
earliest free range of the same length offered. The booking ends with: payment details are in the app, pay there,
and an SMS reminder comes once an operator is assigned.
Status: last booking read out; 1 = talk to staff. Complaint: type → saved + officer callback → 1 = talk to the officer now.
Wrong ID twice, no free date, complaints and missed calls go to the officer callback list.

## Exotel flow (new Flow Builder, flow "Dharti360 Call Agent")
| Box | Applet | URL | Exits |
|---|---|---|---|
| G | Gather, prompt "From a URL" | `<base>/gather` | Digits entered → P, No input / URL failed → end |
| P | Passthru | `<base>/step` | Success (200) → back to G, Failed (302) → C |
| C | Connect, group Support, 30 s | | ends |

Exotel has no Voicemail box in this account, so a complaint is saved (with an officer callback) as soon as the
caller picks the type; pressing 1 then rings the officer. `/recorded` can attach a recording if one is ever passed.
Missed-call flow: add a Passthru to `<base>/missed` to put missed calls on the callback list.

## Staff / officer API (signed in)
- `GET /api/call/callbacks` (open, oldest first), `POST /api/call/callbacks/{id}/done` `{note}`
- `GET /api/call/complaints`
- `GET /api/temp/bookings`, `PATCH /api/temp/bookings/{id}` `{status}`, `GET /api/temp/farmers`, `/api/temp/machines`
- `POST /api/video/inspections` (multipart: machine, step, phase, clip, changeScore?, boxes?), `GET`, `PATCH /{id}`, `GET /{id}/clip`

## Timing (why calls used to drop)

Exotel gives the Passthru and the Gather URL 5 s each. A slow Passthru takes the Failed branch, which is the
staff Connect box. Each waits at most 3.8 s for a new voice clip; `tools/tts.py --serve` stays running so a clip
takes about 2 s. The Gather must send `finish_on_key` "#" (the new builder rejects an empty one), and the audio
endpoint answers HEAD as well as GET.
