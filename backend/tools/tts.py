"""Speak one sentence into an 8 kHz mono WAV for Exotel. Usage: tts.py <hi|en> <out.wav> (text on stdin)."""
import asyncio
import os
import subprocess
import sys

import edge_tts
import imageio_ffmpeg

VOICES = {"hi": "hi-IN-SwaraNeural", "en": "en-IN-NeerjaNeural"}


async def main(lang, out):
    text = sys.stdin.buffer.read().decode("utf-8").strip()
    mp3 = out + ".mp3"
    await edge_tts.Communicate(text, VOICES[lang]).save(mp3)
    subprocess.run([imageio_ffmpeg.get_ffmpeg_exe(), "-y", "-loglevel", "error", "-i", mp3,
                    "-ar", "8000", "-ac", "1", "-c:a", "pcm_s16le", out + ".part.wav"], check=True)
    os.remove(mp3)
    os.replace(out + ".part.wav", out)


asyncio.run(main(sys.argv[1], sys.argv[2]))
