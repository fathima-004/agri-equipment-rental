import { useEffect, useRef, useState } from 'react';
import { GuidedCapture } from './GuidedCapture';
import { CompareView } from './CompareView';
import { inspectionApi } from './api';
import { grab, loadImage, sharpestFrame } from './vision';
import './inspection.css';

const marksKey = machine => 'dharti-old-marks:' + machine;
const loadMarks = machine => { try { return JSON.parse(localStorage.getItem(marksKey(machine))) ?? []; } catch { return []; } };

/**
 * The video step of staff checkout and return, with guided capture.
 * Checkout: a guided shot (or an uploaded clip) is stored; its id goes to onUploaded.
 * Return: the machine's checkout clip is loaded, its outline guides the return shot, and the two are compared.
 * onDamage(count, text) reports how many changes staff confirmed as damage (0 when none).
 * Same props as the old VideoStep, so it drops into BookingModal and RentalModal.
 */
export function InspectionStep({ machine, phase, value, onUploaded, onDamage, since, sample }) {
  const returning = phase === 'RETURN';
  const [open, setOpen] = useState(false);
  const [busy, setBusy] = useState('');
  const [error, setError] = useState('');
  const [still, setStill] = useState(null); // this shot's frame (object URL)
  const [reference, setReference] = useState(null); // {url, image} of the checkout shot
  const [referenceNote, setReferenceNote] = useState(returning ? 'Loading the checkout shot…' : '');
  const [marks, setMarks] = useState(() => loadMarks(machine));
  const saveTimer = useRef(null);
  const latest = useRef({ onDamage });
  latest.current.onDamage = onDamage;

  useEffect(() => () => { if (still) URL.revokeObjectURL(still); }, [still]);
  useEffect(() => { localStorage.setItem(marksKey(machine), JSON.stringify(marks)); }, [machine, marks]);

  useEffect(() => {
    if (!returning) return;
    let gone = false, url;
    (async () => {
      const checkout = await inspectionApi.lastCheckout(machine, since);
      if (!checkout) { if (!gone) setReferenceNote('No checkout video for this machine, so there is nothing to compare with. Record the return as usual.'); return; }
      const frame = await sharpestFrame(await inspectionApi.clip(checkout.id));
      url = URL.createObjectURL(frame);
      const image = grab(await loadImage(url), 320);
      if (!gone) { setReference({ url, image, recordedAt: checkout.recordedAt }); setReferenceNote(''); }
    })().catch(failure => { if (!gone) setReferenceNote(failure.message + ' The return can still be recorded.'); });
    return () => { gone = true; if (url) URL.revokeObjectURL(url); };
  }, [machine, returning, since]);

  async function store(clip, frame, step) {
    setError(''); setOpen(false); setBusy('Saving the video…');
    onUploaded(null); latest.current.onDamage?.(0, '');
    try {
      setStill(frame ? URL.createObjectURL(frame) : null);
      const saved = await inspectionApi.upload({ machine, step, phase, clip });
      onUploaded(saved.id);
    } catch (failure) { setError(failure.message); }
    finally { setBusy(''); }
  }

  async function chooseFile(event) {
    const file = event.target.files?.[0];
    event.target.value = '';
    if (!file) return;
    if (file.size > 50 * 1024 * 1024) { setError('That video is over 50 MB. Record a shorter one.'); return; }
    setBusy('Reading the video…');
    let frame = null;
    try { frame = await sharpestFrame(file); } catch { /* compare is skipped; the clip is still stored */ }
    await store(file, frame, 'walkaround');
  }

  function decided({ changeScore, boxes }) {
    const confirmed = boxes.filter(b => b.decision === 'confirmed');
    latest.current.onDamage?.(confirmed.length,
      confirmed.length ? `Video inspection: ${confirmed.length} damaged area${confirmed.length > 1 ? 's' : ''} confirmed against the checkout shot.` : '');
    if (!value || (changeScore == null && boxes.length === 0)) return;
    clearTimeout(saveTimer.current);
    saveTimer.current = setTimeout(() => inspectionApi.saveComparison(value, changeScore ?? 0,
      boxes.map(({ x, y, w, h, area, manual, decision }) => ({ x: +x.toFixed(4), y: +y.toFixed(4), w: +w.toFixed(4), h: +h.toFixed(4), area: area && +area.toFixed(5), manual: !!manual, decision })))
      .catch(() => {}), 800);
  }

  const title = returning ? 'Video of the machine as it comes back' : 'Video of the machine before it leaves';
  const help = returning
    ? 'Stand where the checkout shot was taken. Line up with the faint outline and follow the instruction until the border turns green.'
    : 'Frame the whole machine from the side you will check at return. Follow the instruction until the border turns green.';

  return <div className="check-step inspection-step">
    <div className="check-step-head">
      <span className={'check-dot' + (value ? ' done' : '')}>{value ? '✓' : '2'}</span>
      <div><strong>{title}</strong><p>{help}</p></div>
    </div>
    {returning && referenceNote && <p className="app-muted" role="status">{referenceNote}</p>}

    {open ? <div className="capture-with-sample">
      <GuidedCapture limits={undefined} onCancel={() => setOpen(false)}
        reference={returning && reference ? { url: reference.url, image: reference.image } : null}
        onCaptured={shot => store(shot.clip, shot.still, 'guided')}/>
      <aside className="capture-sample">
        <strong>{returning && reference ? 'Match the checkout shot' : 'Sample shot'}</strong>
        {(returning && reference ? reference.url : sample) && <img src={returning && reference ? reference.url : sample} alt="Sample of the shot to take"/>}
        <ul>
          <li>Whole machine in frame, side view</li>
          <li>2–3 steps away, phone level</li>
          <li>Daylight, no sun straight into the lens</li>
          <li>Hold still until the border turns green</li>
        </ul>
      </aside>
    </div>
      : <div className="lab-actions">
        <button type="button" className="button primary" disabled={!!busy || (returning && !reference && referenceNote.startsWith('Loading'))}
          onClick={() => setOpen(true)}>{value ? 'Retake guided shot' : 'Start guided shot'}</button>
        <label className="button secondary file-button">Upload a video instead
          <input type="file" accept="video/mp4,video/webm,video/quicktime" capture="environment" onChange={chooseFile} disabled={!!busy}/></label>
      </div>}

    {busy && <p className="app-muted" role="status">{busy}</p>}
    {error && <p className="check-bad" role="alert">{error}</p>}
    {value && !busy && !returning && <p className="check-ok" role="status">Video saved.</p>}
    {!returning && still && !open && <img className="inspection-thumb" src={still} alt="Checkout shot"/>}

    {returning && value && !busy && !open && (still && reference
      ? <CompareView auto checkoutUrl={reference.url} returnUrl={still} ignore={marks}
          onIgnore={box => setMarks(list => [...list, box])} onRetake={() => setOpen(true)} onDecided={decided}/>
      : <p className="check-ok" role="status">Video saved.{reference ? ' Could not read a frame from it, so no compare.' : ''}</p>)}
  </div>;
}
