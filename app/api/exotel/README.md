# Exotel voice intake

The dedicated listener binds to loopback port 35882. Only forward this port through the tunnel.
Keep the missed-call path on the existing Hangup flow. Use a separate Voicemail flow for speech.

## Local setup on Windows

Use the seeded database and the existing INTAKE_TOKEN and EXOTEL_PATH_KEY.
Generate EXOTEL_VOICE_KEY independently with 24 random bytes encoded as 48 lowercase hex characters.
Keep keys in the ignored .env and keep webhook links private.

```powershell
python -m venv build/exotel/speech
build/exotel/speech/Scripts/python.exe -m pip install faster-whisper==1.2.1
build/exotel/speech/Scripts/python.exe -c "from faster_whisper import WhisperModel; WhisperModel('small',device='cpu',compute_type='int8')"
node --env-file=.env --import tsx app/api/exotel/listen.ts
```

SPEECH_PYTHON overrides the Python path. SPEECH_MODEL selects a cached multilingual model or
local directory. SPEECH_LANGUAGE can force hi for a Hindi-only demo. The default is automatic detection.

## Trial test

Use Call Start → Voicemail → Passthru → Hangup on both outcomes. In the greeting explain that
the message will be recorded and transcribed for staff review. Ask the caller to give equipment,
village, area and date after the beep and press #. Use a consenting test caller.
Point Passthru to the tunnel origin plus /api/webhooks/exotel/voice/<EXOTEL_VOICE_KEY>.
Refresh both links if the temporary tunnel hostname changes.

The listener saves the caller first and acknowledges Exotel before downloading audio.
Only direct HTTPS recordings.exotel.com/exotelrecordings/<account>/<file>.mp3 or .wav links
are accepted. Files over 8 MiB or two minutes require manual review. Audio stays in memory.
Exotel retains its own recording. The database stores caller, transcript and draft.
No booking is created and no balance is disclosed.

A blank call with no draft needs review if it persists. Check for a missing or private RecordingUrl,
an unsupported host, silence, a full queue or a listener restart. Review the audio in Exotel Inbox.
A repeat callback with the same CallSid and caller can retry unfinished work.
The in-memory queue does not retain recording links across restarts.

Run the webhook tests with node --env-file=.env --import tsx --test tests/api/exotel.test.ts.
To exercise the actual model, set EXOTEL_TEST_AUDIO to a local synthetic recording of
“I need a tractor tomorrow for two acres. What is my balance?” before running the tests.
