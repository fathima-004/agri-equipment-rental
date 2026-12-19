import { useEffect, useRef, useState } from 'react';

async function read(r) {
  const body = await r.json().catch(() => ({}));
  if (!r.ok) throw new Error(body.message || 'Request failed. Try again.');
  return body;
}

export async function postJson(url, body) {
  const t = await fetch('/api/login/csrf', { credentials: 'same-origin' }).then(read);
  return read(await fetch(url, { method: 'POST', credentials: 'same-origin',
    headers: { 'Content-Type': 'application/json', [t.header]: t.token }, body: JSON.stringify(body) }));
}

/** What the fields need, month by month (Malwa, Madhya Pradesh): soybean in kharif, wheat in rabi. */
export const CROP_CALENDAR = {
  1: { season: 'Rabi', work: 'Wheat and gram growing: irrigation', machines: ['Water pump', 'Battery sprayer'] },
  2: { season: 'Rabi', work: 'Wheat ripening: spraying, last irrigation', machines: ['Water pump', 'Battery sprayer'] },
  3: { season: 'Rabi harvest', work: 'Wheat harvest, then clear the straw (no burning)', machines: ['Harvester', 'Straw reaper'] },
  4: { season: 'Rabi harvest', work: 'Last wheat harvest and straw', machines: ['Harvester', 'Straw reaper', 'Tractor'] },
  5: { season: 'Summer', work: 'Deep ploughing before the rains: service machines now', machines: ['Tractor'] },
  6: { season: 'Kharif sowing', work: 'Rotavator to ready fields; sow soybean only after 100 mm rain', machines: ['Tractor', 'Seed drill'] },
  7: { season: 'Kharif sowing', work: 'Late soybean sowing, first weeding', machines: ['Seed drill', 'Tractor', 'Battery sprayer'] },
  8: { season: 'Kharif', work: 'Whitefly and yellow mosaic: spray at once', machines: ['Battery sprayer', 'Water pump'] },
  9: { season: 'Kharif', work: 'Pest spraying, drain extra water', machines: ['Battery sprayer', 'Water pump'] },
  10: { season: 'Kharif harvest', work: 'Soybean harvest, then ready fields for wheat', machines: ['Harvester', 'Tractor'] },
  11: { season: 'Rabi sowing', work: 'Wheat and gram sowing, first irrigation', machines: ['Seed drill', 'Tractor', 'Water pump'] },
  12: { season: 'Rabi', work: 'Wheat irrigation and weeding', machines: ['Water pump', 'Battery sprayer'] },
};

/** This month and next in the fields, so staff and the owner keep the right machines ready. */
export function CropMonth() {
  const m = new Date().getMonth() + 1, next = m % 12 + 1;
  const name = k => new Date(2026, k - 1, 1).toLocaleString('en-IN', { month: 'long' });
  return <div className="crop-month">
    <div><span className="app-muted small">{name(m)} · {CROP_CALENDAR[m].season}</span>
      <strong>{CROP_CALENDAR[m].work}</strong><span>Busy now: {CROP_CALENDAR[m].machines.join(', ')}</span></div>
    <div><span className="app-muted small">Next: {name(next)} · {CROP_CALENDAR[next].season}</span>
      <strong>{CROP_CALENDAR[next].work}</strong><span>Get ready: {CROP_CALENDAR[next].machines.join(', ')}</span></div>
  </div>;
}

/** The office rain gauge: sow soybean only after 100 mm since 1 June. Staff record the day's rain here. */
export function RainGauge({ canRecord = false }) {
  const [rain, setRain] = useState(null);
  const [mm, setMm] = useState('');
  const [error, setError] = useState('');
  useEffect(() => { fetch('/api/rain', { credentials: 'same-origin' }).then(read).then(setRain).catch(() => {}); }, []);
  if (!rain) return null;
  const pct = Math.min(100, rain.totalMm / rain.neededMm * 100);
  async function record(event) {
    event.preventDefault(); setError('');
    try { setRain(await postJson('/api/staff/rain', { mm: Number(mm) })); setMm(''); } catch (e) { setError(e.message); }
  }
  return <div className={'rain-gauge' + (rain.readyToSow ? ' ready' : '')}>
    <div className="rain-head"><strong>Rain since 1 June: {rain.totalMm} mm</strong>
      <span>{rain.readyToSow ? 'Ready to sow soybean (100 mm reached).' : `Sow soybean only after ${rain.neededMm} mm (agriculture department). ${Math.round(rain.neededMm - rain.totalMm)} mm to go.`}</span></div>
    <div className="rain-bar"><span style={{ width: pct + '%' }}/></div>
    {canRecord && <form onSubmit={record} className="rain-form">
      <label>Today's rain (mm)<input type="number" min="0" max="500" step="0.1" required value={mm} onChange={e => setMm(e.target.value)}/></label>
      <button type="submit" className="button secondary">Save</button>
      {error && <span className="check-bad">{error}</span>}
    </form>}
  </div>;
}

const Recognition = typeof window !== 'undefined' && (window.SpeechRecognition || window.webkitSpeechRecognition);

async function toEnglish(text) {
  if (!('Translator' in self)) return null;   // Chrome's on-device translator (desktop Chrome 138+)
  try {
    const translator = await self.Translator.create({ sourceLanguage: 'hi', targetLanguage: 'en' });
    return await translator.translate(text);
  } catch { return null; }
}

/**
 * Speak instead of typing: Hindi (or English) speech becomes text, and Hindi is also put into English
 * so the office can read it. onText(text) receives "Hindi text (English: ...)" or the English text.
 */
export function VoiceInput({ onText }) {
  const [lang, setLang] = useState('hi-IN');
  const [state, setState] = useState('');
  const rec = useRef(null);
  if (!Recognition) return <span className="app-muted small">Voice typing needs Chrome.</span>;
  function start() {
    const r = new Recognition();
    r.lang = lang; r.interimResults = false; r.maxAlternatives = 1;
    r.onresult = async e => {
      const said = e.results[0][0].transcript;
      if (lang === 'hi-IN') {
        setState('Translating…');
        const english = await toEnglish(said);
        onText(english ? `${said} (English: ${english})` : said);
      } else onText(said);
      setState('');
    };
    r.onerror = e => setState(e.error === 'not-allowed' ? 'Allow the microphone to use voice.' : 'Did not catch that. Try again.');
    r.onend = () => setState(s => s === 'Listening…' ? '' : s);
    rec.current = r; r.start(); setState('Listening…');
  }
  return <span className="voice-input">
    <select value={lang} onChange={e => setLang(e.target.value)} aria-label="Language you will speak">
      <option value="hi-IN">हिंदी</option><option value="en-IN">English</option>
    </select>
    <button type="button" className="button secondary" onClick={state === 'Listening…' ? () => rec.current?.stop() : start}>
      {state === 'Listening…' ? '■ Stop' : '🎤 Speak'}</button>
    {state && <span className="app-muted small">{state}</span>}
  </span>;
}

/** Operators free to drive, today and the next two days (staff only). */
export function DriversFree() {
  const [rows, setRows] = useState(null);
  useEffect(() => { fetch('/api/staff/drivers', { credentials: 'same-origin' }).then(read).then(setRows).catch(() => {}); }, []);
  if (!rows) return null;
  const days = [...new Set(rows.map(r => r.day))];
  const label = (d, i) => i === 0 ? 'Today' : i === 1 ? 'Tomorrow' : new Date(d).toLocaleDateString('en-IN', { weekday: 'short', day: 'numeric' });
  return <p className="drivers-line"><strong>Operators free:</strong>
    {days.map((d, i) => <span key={d}>{label(d, i)}: {rows.filter(r => r.day === d).map(r =>
      <span key={r.type} className={r.free === 0 ? 'bad-text' : undefined}> {r.type} {r.free}</span>)}</span>)}</p>;
}
