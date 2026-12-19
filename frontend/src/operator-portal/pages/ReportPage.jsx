import { useEffect, useState } from 'react';
import { operatorApi, CATEGORY } from '../api';
import { ago, dayLabel } from '../../shared/format';
import { ErrorNote, Loading } from '../../shared/Status';

export function ReportPage() {
  const [vehicles, setVehicles] = useState(null);
  const [complaints, setComplaints] = useState([]);
  const [machineId, setMachineId] = useState(new URLSearchParams(location.search).get('machine') || '');
  const [category, setCategory] = useState('ENGINE');
  const [unsafe, setUnsafe] = useState(false);
  const [description, setDescription] = useState('');
  const [busy, setBusy] = useState(false);
  const [failure, setFailure] = useState(null);
  const [sent, setSent] = useState(false);

  useEffect(() => {
    operatorApi.vehicles().then(list => {
      setVehicles(list);
      setMachineId(current => list.some(v => v.machineId === current) ? current : list[0]?.machineId || '');
    }, setFailure);
    operatorApi.complaints().then(setComplaints, setFailure);
  }, []);

  async function submit(event) {
    event.preventDefault();
    setBusy(true); setFailure(null); setSent(false);
    try {
      const saved = await operatorApi.complain({ machineId, category, unsafe, description: description.trim() });
      setComplaints(list => [saved, ...list]);
      setDescription(''); setUnsafe(false); setSent(true);
    } catch (e) { setFailure(e); } finally { setBusy(false); }
  }

  if (!vehicles) return failure ? <ErrorNote error={failure}/> : <Loading/>;

  return <>
    <div className="section-title">
      <h1>Report a problem</h1>
      <p className="app-muted">Something wrong with a machine you drive? The workshop sees it straight away.</p>
    </div>
    <div className="op-grid">
      <form className="op-form" onSubmit={submit}>
        <h2>Vehicle complaint</h2>
        {vehicles.length === 0 ? <p className="app-muted">You have no vehicles from the last 30 days.</p> : <>
          <label>Which vehicle?
            <select value={machineId} onChange={e => setMachineId(e.target.value)} required>
              {vehicles.map(v => <option key={v.machineId} value={v.machineId}>{v.machineId} · {v.type} · {dayLabel(v.lastDay)}</option>)}
            </select>
          </label>
          <label>What is wrong?
            <select value={category} onChange={e => setCategory(e.target.value)}>
              {Object.entries(CATEGORY).map(([v, l]) => <option key={v} value={v}>{l}</option>)}
            </select>
          </label>
          <label>Describe it
            <textarea rows={4} maxLength={500} required minLength={5} value={description}
              onChange={e => setDescription(e.target.value)} placeholder="e.g. Left brake pulls hard when loaded."/>
          </label>
          <label className="op-check"><input type="checkbox" checked={unsafe} onChange={e => setUnsafe(e.target.checked)}/>
            <span>Not safe to drive. Stop bookings for this vehicle.</span></label>
          <ErrorNote error={failure}/>
          {sent && <p className="check-ok" role="status">Sent to the workshop.</p>}
          <button type="submit" className="button primary" disabled={busy || description.trim().length < 5}>{busy ? 'Sending…' : 'Send'}</button>
        </>}
      </form>
      <section>
        <h2>Your reports</h2>
        {complaints.length === 0 ? <p className="app-muted">None so far.</p> :
          <ul className="row-list">
            {complaints.map(c => <li key={c.id} className="row-card static">
              <div className="row-main">
                <strong>{c.machineId} · {CATEGORY[c.category] || c.category}{c.unsafe ? ' · unsafe' : ''}</strong>
                <span>{c.description}</span>
                <span className="app-muted small">{ago(c.createdAt)}</span>
              </div>
              <span className={'tag ' + (c.maintenanceStatus === 'DONE' ? 'good' : 'warn')}>{c.maintenanceStatus === 'DONE' ? 'Fixed' : 'With the workshop'}</span>
            </li>)}
          </ul>}
      </section>
    </div>
  </>;
}
