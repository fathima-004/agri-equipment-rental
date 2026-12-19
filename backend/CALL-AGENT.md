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
Book: machine → date → if full another date → if full again a month → earliest free date offered.
Status: last booking read out; 1 = talk to staff. Complaint: type → recorded → officer callback.
Wrong ID twice, no free date, complaints and missed calls go to the officer callback list.

## Exotel flow (App Bazaar)
| Box | Applet | URL | Exits |
|---|---|---|---|
| G | Gather, "configure parameters dynamically" | `<base>/gather` | digits → P1, no input → Hangup |
| P1 | Passthru | `<base>/step` | 200 → P2, 302 → Connect (staff phone) |
| P2 | Passthru | `<base>/route` | 200 → G, 302 → Voicemail |
| VM | Voicemail (greeting: `<base>/greeting` clip) | | → P3 |
| P3 | Passthru | `<base>/recorded` | → G |
| C | Connect to staff phone | | → Hangup |

Missed-call flow: add a Passthru to `<base>/missed` before its Hangup.

## Staff / officer API (signed in)
- `GET /api/call/callbacks` (open, oldest first), `POST /api/call/callbacks/{id}/done` `{note}`
- `GET /api/call/complaints`
- `GET /api/temp/bookings`, `PATCH /api/temp/bookings/{id}` `{status}`, `GET /api/temp/farmers`, `/api/temp/machines`
- `POST /api/video/inspections` (multipart: machine, step, phase, clip, changeScore?, boxes?), `GET`, `PATCH /{id}`, `GET /{id}/clip`
