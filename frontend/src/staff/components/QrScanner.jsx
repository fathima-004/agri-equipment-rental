import { useEffect, useRef, useState } from 'react';
import jsQR from 'jsqr';

/** Reads the unit's QR sticker with the camera (jsQR on video frames). Typing the code is the fallback. */
export function QrScanner({ expected, value, onScan }) {
  const video = useRef(null);
  const canvas = useRef(null);
  const [scanning, setScanning] = useState(false);
  const [error, setError] = useState('');
  const [typed, setTyped] = useState('');

  useEffect(() => {
    if (!scanning) return undefined;
    let stream; let frame; let stopped = false;
    (async () => {
      try {
        stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' }, audio: false });
        if (stopped) return;
        video.current.srcObject = stream;
        await video.current.play();
        const tick = () => {
          if (stopped) return;
          const v = video.current; const c = canvas.current;
          if (v.readyState >= 2 && v.videoWidth) {
            c.width = v.videoWidth; c.height = v.videoHeight;
            const context = c.getContext('2d', { willReadFrequently: true });
            context.drawImage(v, 0, 0);
            const found = jsQR(context.getImageData(0, 0, c.width, c.height).data, c.width, c.height);
            if (found?.data) { onScan(found.data); setScanning(false); return; }
          }
          frame = requestAnimationFrame(tick);
        };
        tick();
      } catch {
        setError('Camera not available. Type the code printed under the QR instead.');
        setScanning(false);
      }
    })();
    return () => { stopped = true; cancelAnimationFrame(frame); stream?.getTracks().forEach(t => t.stop()); };
  }, [scanning, onScan]);

  const unit = value ? value.trim().toUpperCase().replace(/^DHARTI:/, '') : null;
  const matches = unit && unit === expected.toUpperCase();

  return <div className="check-step">
    <div className="check-step-head">
      <span className={'check-dot' + (matches ? ' done' : '')}>{matches ? '✓' : '1'}</span>
      <div><strong>Scan the QR sticker</strong><p>Confirms this is unit {expected}.</p></div>
    </div>
    {scanning && <div className="qr-view"><video ref={video} muted playsInline/><span className="qr-frame" aria-hidden="true"/></div>}
    <canvas ref={canvas} hidden/>
    {unit && <p className={matches ? 'check-ok' : 'check-bad'} role="status">
      {matches ? `Scanned ${unit}. Matches.` : `Scanned ${unit}, but this is ${expected}. Scan the right machine.`}
    </p>}
    {error && <p className="check-bad" role="alert">{error}</p>}
    <div className="check-actions">
      <button type="button" className="button secondary" onClick={() => { setError(''); setScanning(s => !s); }}>
        {scanning ? 'Stop camera' : unit ? 'Scan again' : 'Open camera'}
      </button>
      <form className="qr-typed" onSubmit={event => { event.preventDefault(); if (typed.trim()) onScan(typed.trim()); }}>
        <label className="sr-only" htmlFor={'qr-' + expected}>Code on the sticker</label>
        <input id={'qr-' + expected} value={typed} onChange={event => setTyped(event.target.value)} placeholder="or type code, e.g. T3"/>
        <button type="submit" className="button secondary">Use</button>
      </form>
    </div>
  </div>;
}
