import { useEffect, useState } from 'react';
import { GuidedCapture } from './GuidedCapture';
import { CompareView } from './CompareView';
import { DEFAULT_LIMITS, grab, loadImage, sharpestFrame } from './vision';
import { DEFAULT_COMPARE } from './cvCore';
import '../shared/ui.css';
import './inspection.css';

const KEY = 'dharti-inspection-lab';
const saved = (() => { try { return JSON.parse(localStorage.getItem(KEY)) ?? {}; } catch { return {}; } })();
const toDataUrl = blob => new Promise(resolve => { const r = new FileReader(); r.onload = () => resolve(r.result); r.readAsDataURL(blob); });

/**
 * /inspection-lab: try guided capture and checkout/return comparison on a phone, without signing in.
 * Nothing leaves the phone. Shots and tuning are kept in this browser so a return can be shot later.
 */
export default function InspectionLab() {
  const [shots, setShots] = useState({ checkout: saved.checkout ?? null, return: saved.return ?? null });
  const [limits, setLimits] = useState({ ...DEFAULT_LIMITS, ...saved.limits });
  const [compare, setCompare] = useState({ ...DEFAULT_COMPARE, ...saved.compare });
  const [ignore, setIgnore] = useState(saved.ignore ?? []);
  const [mode, setMode] = useState(null); // 'checkout' | 'return' while the camera is open
  const [refImage, setRefImage] = useState(null);
  const [debug, setDebug] = useState(saved.debug ?? true);
  const [error, setError] = useState('');
  const [clips, setClips] = useState({});

  useEffect(() => {
    try { localStorage.setItem(KEY, JSON.stringify({ ...shots, limits, compare, ignore, debug })); }
    catch { setError('This browser is out of space for saved shots; they stay until you reload.'); }
  }, [shots, limits, compare, ignore, debug]);

  useEffect(() => {
    if (!shots.checkout) { setRefImage(null); return; }
    loadImage(shots.checkout.url).then(img => setRefImage(grab(img, 320)));
  }, [shots.checkout?.url]);

  async function keep(phase, { still, clip, tilt, sharpness }) {
    const url = await toDataUrl(still);
    setShots(s => ({ ...s, [phase]: { url, tilt: tilt ?? null, sharpness: sharpness ?? null, at: new Date().toISOString() },
      ...(phase === 'checkout' ? { return: null } : {}) }));
    if (phase === 'checkout') setIgnore([]);
    if (clip) setClips(c => ({ ...c, [phase]: URL.createObjectURL(clip) }));
    setMode(null);
  }

  async function fromFile(phase, file) {
    setError('');
    try {
      const still = file.type.startsWith('video/') ? await sharpestFrame(file) : file;
      await keep(phase, { still });
    } catch (failure) { setError(failure.message); }
  }

  if (mode) return <main className="inspection-lab capture-mode">
    <h1>{mode === 'checkout' ? 'Checkout shot' : 'Return shot'}</h1>
    <p className="app-muted">{mode === 'return' ? 'Line up with the faint checkout outline. Follow the instruction until the border turns green.'
      : 'Frame the part to inspect. Follow the instruction until the border turns green.'}</p>
    <GuidedCapture debug={debug} limits={limits} onCancel={() => setMode(null)} onCaptured={shot => keep(mode, shot)}
      reference={mode === 'return' && shots.checkout ? { url: shots.checkout.url, tilt: shots.checkout.tilt, image: refImage } : null}/>
  </main>;

  const shotCard = (phase, title) => {
    const shot = shots[phase];
    const blocked = phase === 'return' && !shots.checkout;
    return <section className="lab-card">
      <h2>{title}</h2>
      {shot ? <img className="lab-shot" src={shot.url} alt={title}/> : <div className="lab-empty">{blocked ? 'Take the checkout shot first' : 'No shot yet'}</div>}
      {shot && <p className="app-muted lab-meta">{new Date(shot.at).toLocaleString()}{shot.sharpness ? ` · sharpness ${shot.sharpness.toFixed(0)}` : ''}{shot.tilt ? ` · pitch ${shot.tilt.pitch.toFixed(0)}°` : ''}
        {' · '}<a href={shot.url} download={`${phase}.jpg`}>download</a>{clips[phase] && <> · <a href={clips[phase]} download={`${phase}-clip`}>clip</a></>}</p>}
      <div className="lab-actions">
        <button type="button" className="button primary" disabled={blocked || (phase === 'return' && !refImage)} onClick={() => setMode(phase)}>{shot ? 'Retake with camera' : 'Use camera'}</button>
        <label className={'button secondary file-button' + (blocked ? ' disabled' : '')}>Photo or video file
          <input type="file" accept="image/*,video/*" disabled={blocked} onChange={e => { const f = e.target.files?.[0]; e.target.value = ''; if (f) fromFile(phase, f); }}/></label>
      </div>
    </section>;
  };

  const number = (group, set, key, step, label) => <label key={key}>{label}
    <input type="number" step={step} value={group[key]} onChange={e => set(g => ({ ...g, [key]: Number(e.target.value) }))}/></label>;

  return <main className="inspection-lab">
    <header>
      <h1>Inspection lab</h1>
      <p className="app-muted">Try guided capture and the checkout/return compare on the phone. Nothing is uploaded.</p>
    </header>
    {error && <div className="alert" role="alert">{error}</div>}
    <div className="lab-shots">
      {shotCard('checkout', '1. Checkout')}
      {shotCard('return', '2. Return')}
    </div>
    {shots.checkout && shots.return && <section className="lab-card">
      <h2>3. Compare</h2>
      <CompareView checkoutUrl={shots.checkout.url} returnUrl={shots.return.url} ignore={ignore} options={compare}
        onIgnore={box => setIgnore(list => [...list, box])} onRetake={() => setMode('return')}/>
      {ignore.length > 0 && <button type="button" className="button small secondary" onClick={() => setIgnore([])}>Forget {ignore.length} old mark{ignore.length > 1 ? 's' : ''}</button>}
    </section>}
    <details className="lab-card lab-tuning">
      <summary>Tuning</summary>
      <label className="lab-toggle"><input type="checkbox" checked={debug} onChange={e => setDebug(e.target.checked)}/> Show live numbers on the camera</label>
      <div className="lab-grid">
        {number(limits, setLimits, 'dark', 1, 'Too dark below')}
        {number(limits, setLimits, 'bright', 1, 'Too bright above')}
        {number(limits, setLimits, 'glare', 0.01, 'Glare share above')}
        {number(limits, setLimits, 'sharp', 5, 'Blurry below')}
        {number(limits, setLimits, 'still', 0.5, 'Moving above')}
        {number(limits, setLimits, 'level', 1, 'Not level beyond °')}
        {number(limits, setLimits, 'pitch', 1, 'Camera angle off beyond °')}
        {number(limits, setLimits, 'shift', 0.01, 'Off-centre beyond')}
        {number(limits, setLimits, 'size', 0.01, 'Too near/far beyond')}
        {number(limits, setLimits, 'roll', 1, 'Turned beyond °')}
        {number(compare, setCompare, 'threshold', 1, 'Difference threshold')}
        {number(compare, setCompare, 'minArea', 0.0001, 'Smallest box (share)')}
        {number(compare, setCompare, 'grow', 2, 'Join nearby changes (px, odd)')}
      </div>
      <button type="button" className="button small secondary" onClick={() => { setLimits(DEFAULT_LIMITS); setCompare(DEFAULT_COMPARE); }}>Reset tuning</button>
      <button type="button" className="button small secondary" onClick={() => { setShots({ checkout: null, return: null }); setIgnore([]); }}>Clear shots</button>
    </details>
  </main>;
}
