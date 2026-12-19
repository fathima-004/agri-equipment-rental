import { useEffect, useRef, useState } from 'react';
import { DEFAULT_LIMITS, coach, frameCanvas, grab, measure, toJpeg, vision, watchTilt } from './vision';

const TYPES = ['video/mp4', 'video/webm;codecs=vp9', 'video/webm;codecs=vp8', 'video/webm'];

/**
 * Live camera with coaching: the frame border is red with one instruction until the shot is good, then green.
 * At return, `reference` ({url, tilt, image}) adds a faint outline of the checkout shot and move/zoom/turn hints.
 * When the shot has been good for a second it records `seconds` of video and keeps the sharpest frame.
 * onCaptured({clip, still, tilt, sharpness}).
 */
export function GuidedCapture({ reference, limits = DEFAULT_LIMITS, seconds = 3, autoStart = true, debug = false, onCaptured, onCancel }) {
  const videoRef = useRef(null);
  const live = useRef({});
  const [error, setError] = useState('');
  const [hint, setHint] = useState('Starting camera…');
  const [recording, setRecording] = useState(false);
  const [ghost, setGhost] = useState(0.35);
  const [metrics, setMetrics] = useState(null);
  const [aspect, setAspect] = useState(4 / 3);
  const props = useRef({});
  props.current = { reference, limits, seconds, autoStart, onCaptured };

  useEffect(() => {
    const s = live.current = { stop: false, prev: null, align: null, alignAt: 0, alignBusy: false, readySince: 0, tilt: null };
    const stopTilt = watchTilt(tilt => { s.tilt = tilt; });
    let stream, timer;

    (async () => {
      try {
        stream = await navigator.mediaDevices.getUserMedia({
          audio: false, video: { facingMode: { ideal: 'environment' }, width: { ideal: 1280 }, height: { ideal: 720 } },
        });
        if (s.stop) { stream.getTracks().forEach(t => t.stop()); return; }
        s.stream = stream;
        const video = videoRef.current;
        const fit = () => video.videoWidth && setAspect(video.videoWidth / video.videoHeight);
        video.addEventListener('resize', fit);
        video.srcObject = stream;
        await video.play();
        fit();
        if (props.current.reference?.image) {
          const r = props.current.reference.image;
          await vision.setReference({ width: r.width, height: r.height, data: new Uint8ClampedArray(r.data) });
        } else vision.warmUp();
        timer = setInterval(tick, 125);
      } catch (failure) {
        setError(failure?.name === 'NotAllowedError' ? 'Camera permission was refused. Allow the camera for this site and try again.'
          : 'Could not open the camera: ' + (failure?.message ?? failure));
      }
    })();

    function tick() {
      const video = videoRef.current;
      if (!video || video.readyState < 2 || video.videoWidth < 64) return; // some browsers report a 2x2 frame while starting
      const { reference, limits, autoStart } = props.current;
      const frame = grab(video, 320);
      const m = measure(frame, s.prev);
      s.prev = m.gray;
      const now = performance.now();
      if (reference?.image && !s.alignBusy && now - s.alignAt > 250) {
        s.alignBusy = true; s.alignAt = now;
        vision.align(grab(video, 320)).then(result => { s.align = { ...result, at: performance.now() }; s.alignBusy = false; });
      }
      const align = s.align && now - s.align.at < 1200 ? s.align : null;
      const message = coach(m, limits, { tilt: s.tilt, refTilt: reference?.tilt, align, needAlign: !!reference?.image });
      setHint(message);
      if (debug) setMetrics({ ...m, gray: undefined, tilt: s.tilt, align });

      if (message) s.readySince = 0; else s.readySince ||= now;
      if (s.recorder) {
        const score = m.sharpness * (message ? 0.5 : 1);
        if (score > (s.best?.score ?? -1)) s.best = { score, sharpness: m.sharpness, canvas: frameCanvas(video), tilt: s.tilt };
      } else if (autoStart && s.readySince && now - s.readySince > 1000) start();
    }

    s.start = start;
    function start() {
      if (s.recorder || !s.stream) return;
      const type = TYPES.find(t => window.MediaRecorder?.isTypeSupported?.(t));
      const recorder = new MediaRecorder(s.stream, type ? { mimeType: type } : undefined);
      const chunks = [];
      s.best = null;
      recorder.ondataavailable = event => event.data.size && chunks.push(event.data);
      recorder.onstop = async () => {
        if (s.stop) return;
        const best = s.best ?? { canvas: frameCanvas(videoRef.current), sharpness: 0, tilt: s.tilt };
        const clip = new Blob(chunks, { type: (recorder.mimeType || 'video/webm').split(';')[0] });
        const still = await toJpeg(best.canvas);
        s.recorder = null; setRecording(false);
        props.current.onCaptured?.({ clip, still, tilt: best.tilt, sharpness: best.sharpness });
      };
      s.recorder = recorder;
      recorder.start();
      setRecording(true);
      setTimeout(() => recorder.state === 'recording' && recorder.stop(), props.current.seconds * 1000);
    }

    return () => {
      s.stop = true;
      clearInterval(timer); stopTilt();
      if (s.recorder?.state === 'recording') s.recorder.stop();
      stream?.getTracks().forEach(t => t.stop());
    };
  }, [debug]);

  if (error) return <div className="capture-error" role="alert"><p>{error}</p>
    {onCancel && <button type="button" className="button secondary" onClick={onCancel}>Back</button>}</div>;

  const good = !hint;
  return <div className="guided-capture">
    <div className={'capture-frame ' + (recording ? 'recording' : good ? 'good' : 'bad')} style={{ aspectRatio: aspect }}>
      <video ref={videoRef} muted playsInline autoPlay/>
      {reference?.url && ghost > 0 && <img className="capture-ghost" src={reference.url} alt="" style={{ opacity: ghost }}/>}
      <div className="capture-hint" role="status" aria-live="polite">
        {recording ? 'Recording… keep still' : hint ?? (autoStart ? 'Good. Hold it there…' : 'Good. Tap Record.')}
      </div>
    </div>
    <div className="capture-controls">
      {onCancel && <button type="button" className="button secondary" onClick={onCancel} disabled={recording}>Cancel</button>}
      <button type="button" className={'button ' + (good ? 'primary' : 'secondary')} onClick={() => live.current.start?.()} disabled={recording}>
        {recording ? 'Recording…' : good ? `Record ${seconds} s` : 'Record anyway'}
      </button>
      {reference?.url && <label className="capture-ghost-control">Outline
        <input type="range" min="0" max="0.7" step="0.05" value={ghost} onChange={e => setGhost(Number(e.target.value))}/></label>}
    </div>
    {debug && metrics && <pre className="capture-debug">{[
      `light ${metrics.brightness.toFixed(0)}  glare ${(metrics.glare * 100).toFixed(1)}%  sharp ${metrics.sharpness.toFixed(0)}  motion ${metrics.motion.toFixed(1)}`,
      metrics.tilt ? `roll ${metrics.tilt.roll.toFixed(1)}°  pitch ${metrics.tilt.pitch.toFixed(1)}°` + (reference?.tilt ? `  (checkout pitch ${reference.tilt.pitch.toFixed(1)}°)` : '') : 'no tilt sensor',
      metrics.align ? (metrics.align.ok ? `align dx ${metrics.align.dx.toFixed(2)} dy ${metrics.align.dy.toFixed(2)} size ${metrics.align.scale.toFixed(2)} turn ${metrics.align.angle.toFixed(1)}° (${metrics.align.inliers} pts)` : 'align: not found') : '',
    ].join('\n')}</pre>}
  </div>;
}
