"""Read a short voice recording on stdin. Never persist audio or download models at runtime."""
import io
import os
import sys

import av
import numpy as np
from faster_whisper import WhisperModel

with av.open(io.BytesIO(sys.stdin.buffer.read()), options={"protocol_whitelist": "pipe"}) as audio:
    converter = av.AudioResampler(format="flt", layout="mono", rate=16000)
    samples = []
    count = 0
    for frame in audio.decode(audio=0):
        for chunk in converter.resample(frame):
            count += chunk.samples
            if count > 16000 * 120:
                raise ValueError("Call longer than two minutes")
            samples.append(chunk.to_ndarray().flatten())

model = WhisperModel(os.getenv("SPEECH_MODEL", "small"), device="cpu",
                     compute_type="int8", local_files_only=True)
segments, _ = model.transcribe(np.concatenate(samples), language=os.getenv("SPEECH_LANGUAGE") or None,
                               vad_filter=True, beam_size=3, condition_on_previous_text=False)
print(" ".join(segment.text.strip() for segment in segments))
