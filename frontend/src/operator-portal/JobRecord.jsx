import { useEffect, useState } from 'react';
import { rupees } from '../shared/format';

const base = '/api/operator/portal/jobs/';
async function read(r) {
  const body = await r.json().catch(() => ({}));
  if (!r.ok) throw new Error(body.message || 'Request failed. Try again.');
  return body;
}
const csrf = () => fetch('/api/login/csrf', { credentials: 'same-origin' }).then(read);
async function send(path, body, json = true) {
  const t = await csrf();
  return read(await fetch(base + path, {
    method: 'POST', credentials: 'same-origin',
    headers: json ? { 'Content-Type': 'application/json', [t.header]: t.token } : { [t.header]: t.token },
    body: json ? JSON.stringify(body) : body,
  }));
}

/**
 * The job record on the operator's phone: hour meter at start, then end reading, acres, diesel and a field photo,
 * then the farmer checks the bill and confirms with the last 4 digits of their phone.
 */
export function JobRecord({ job, onChange }) {
  const [record, setRecord] = useState(null);
  const [form, setForm] = useState({ meter: '', meterEnd: '', acres: '', diesel: '', code: '' });
  const [photo, setPhoto] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const set = key => e => setForm(f => ({ ...f, [key]: e.target.value }));

  useEffect(() => {
    fetch(base + job.id + '/record', { credentials: 'same-origin' }).then(read).then(setRecord).catch(() => {});
  }, [job.id, job.status]);

  async function run(action) {
    setBusy(true); setError('');
    try { setRecord(await action()); onChange(); } catch (e) { setError(e.message); } finally { setBusy(false); }
  }

  const begin = () => run(() => send(job.id + '/begin', { meter: Number(form.meter) }));
  const complete = () => run(() => {
    const data = new FormData();
    data.append('meterEnd', form.meterEnd); data.append('acres', form.acres);
    if (form.diesel) data.append('diesel', form.diesel);
    if (photo) data.append('photo', photo);
    return send(job.id + '/complete', data, false);
  });
  const confirm = () => run(() => send(job.id + '/confirm', { code: form.code }));

  const err = error && <p className="check-bad" role="alert">{error}</p>;
  if (job.canStart) return <div className="job-record">
    <label>Hour meter at start<input type="number" inputMode="decimal" step="0.1" value={form.meter} onChange={set('meter')} placeholder="e.g. 1240.5"/></label>
    {err}
    <button type="button" className="button primary" disabled={busy || form.meter === ''} onClick={begin}>{busy ? 'Starting…' : 'Start job'}</button>
  </div>;

  if (job.canFinish) return <div className="job-record">
    {record?.meterStart != null && <p className="app-muted small">Started at meter {record.meterStart}</p>}
    <div className="job-record-grid">
      <label>Hour meter at end<input type="number" inputMode="decimal" step="0.1" value={form.meterEnd} onChange={set('meterEnd')}/></label>
      <label>Area covered (acres)<input type="number" inputMode="decimal" step="0.01" value={form.acres} onChange={set('acres')}/></label>
      <label>Diesel filled (litres)<input type="number" inputMode="decimal" step="0.1" value={form.diesel} onChange={set('diesel')} placeholder="0 if none"/></label>
      <label className="button secondary file-button">{photo ? '✓ Field photo taken' : 'Photo of the finished field'}
        <input type="file" accept="image/*" capture="environment" onChange={e => setPhoto(e.target.files?.[0] ?? null)}/></label>
    </div>
    {err}
    <button type="button" className="button primary" disabled={busy || !form.meterEnd || !form.acres || !photo} onClick={complete}>{busy ? 'Saving…' : 'Finish job'}</button>
  </div>;

  if (!record || record.billPaise == null) return null;
  return <div className="job-record">
    <h3>Bill for {record.farmerName || 'the farmer'}</h3>
    <table className="job-bill"><tbody>
      {record.meterStart != null && <tr><td>Hour meter</td><td>{record.meterStart} → {record.meterEnd}</td></tr>}
      <tr><td>Area</td><td>{record.areaAcres} acres</td></tr>
      {record.dieselLitres != null && <tr><td>Diesel filled</td><td>{record.dieselLitres} L</td></tr>}
      {record.bill.map(l => <tr key={l.text}><td>{l.text}</td><td>{rupees(l.paise)}</td></tr>)}
      <tr className="total"><td>Total</td><td>{rupees(record.billPaise)}</td></tr>
    </tbody></table>
    {record.hasPhoto && <img className="job-photo" src={base + job.id + '/photo'} alt="Finished field"/>}
    {record.farmerConfirmedAt ? <p className="check-ok" role="status">Farmer confirmed. The bill was sent to them by SMS.</p> : <>
      <label>Farmer: type the last 4 digits of your phone to confirm
        <input type="text" inputMode="numeric" maxLength={4} value={form.code} onChange={set('code')}/></label>
      {err}
      <button type="button" className="button primary" disabled={busy || form.code.length !== 4} onClick={confirm}>{busy ? 'Confirming…' : 'Farmer confirms'}</button>
    </>}
  </div>;
}
