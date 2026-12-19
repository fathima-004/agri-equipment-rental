"""Speak one sentence for Exotel. Usage: tts.py <hi|en> <out.mp3|out.wav> (text on stdin).

tts.py --serve keeps running and reads one JSON request per line: {"id", "lang", "out", "text"}.
It answers "<id> ok" or "<id> err <message>" per request, so the library loads only once.
"""
import asyncio
import json
import os
import subprocess
import sys

import edge_tts
import imageio_ffmpeg

VOICES = {"hi": "hi-IN-SwaraNeural", "en": "en-IN-NeerjaNeural"}


async def speak(lang, out, text):
    if out.endswith(".mp3"):
        # MP3 straight from edge-tts: Exotel plays this format.
        await edge_tts.Communicate(text, VOICES[lang]).save(out + ".part")
        os.replace(out + ".part", out)
        return
    mp3 = out + ".mp3"
    await edge_tts.Communicate(text, VOICES[lang]).save(mp3)
    subprocess.run([imageio_ffmpeg.get_ffmpeg_exe(), "-y", "-loglevel", "error", "-i", mp3,
                    "-ar", "8000", "-ac", "1", "-c:a", "pcm_s16le", out + ".part.wav"], check=True)
    os.remove(mp3)
    os.replace(out + ".part.wav", out)


async def one(req):
    try:
        await speak(req["lang"], req["out"], req["text"])
        reply = f"{req['id']} ok"
    except Exception as e:  # report, keep serving
        reply = f"{req['id']} err {str(e).splitlines()[0] if str(e) else type(e).__name__}"
    sys.stdout.write(reply + "\n")
    sys.stdout.flush()


async def serve():
    loop = asyncio.get_running_loop()
    tasks = set()
    while True:
        line = await loop.run_in_executor(None, sys.stdin.buffer.readline)
        if not line:
            break
        if line.strip():
            task = asyncio.create_task(one(json.loads(line.decode("utf-8"))))
            tasks.add(task)
            task.add_done_callback(tasks.discard)
    if tasks:
        await asyncio.wait(tasks)


if sys.argv[1:] == ["--serve"]:
    asyncio.run(serve())
else:
    asyncio.run(speak(sys.argv[1], sys.argv[2], sys.stdin.buffer.read().decode("utf-8").strip()))
