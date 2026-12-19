import { useState } from 'react';
import { staffApi } from '../api';
import { useLoad } from '../../shared/useLoad';
import { ago, when } from '../../shared/format';
import { Empty, ErrorNote, Loading } from '../../shared/Status';
import { VoiceInput } from '../../shared/FieldTools';

/** Fixed: the cost and details typed from the workshop bill, and a photo of it. The cost comes off this machine's profit. */
function BillForm({ task, onDone, onCancel }) {
  const [rupees, setRupees] = useState('');
  const [details, setDetails] = useState('');
  const [photo, setPhoto] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  async function save(event) {
    event.preventDefault(); setBusy(true); setError('');
    try {
      const t = await fetch('/api/login/csrf', { credentials: 'same-origin' }).then(r => r.json());
      const form = new FormData();
      form.append('rupees', rupees); form.append('details', details.trim());
      if (photo) form.append('photo', photo);
      const r = await fetch(`/api/staff/maintenance/${task.id}/bill`, { method: 'POST', credentials: 'same-origin', headers: { [t.header]: t.token }, body: form });
      if (!r.ok) throw new Error((await r.json().catch(() => ({}))).message || 'Could not save the bill.');
      onDone();
    } catch (e) { setError(e.message); } finally { setBusy(false); }
  }
  return <form className="bill-form" onSubmit={save}>
    <label>Bill amount (₹)<input type="number" min="0" step="1" required value={rupees} onChange={e => setRupees(e.target.value)}/></label>
    <label>Bill details<textarea rows={2} maxLength={300} required value={details} onChange={e => setDetails(e.target.value)}
      placeholder="e.g. Sharma Motors: hydraulic seal ₹850, oil 2 L ₹600, labour ₹400"/></label>
    <VoiceInput onText={text => setDetails(d => (d ? d + ' ' : '') + text)}/>
    <label>Photo of the bill<input type="file" accept="image/*" capture="environment" onChange={e => setPhoto(e.target.files[0] || null)}/></label>
    {error && <p className="check-bad">{error}</p>}
    <div className="bill-actions"><button type="button" className="button secondary" onClick={onCancel}>Cancel</button>
      <button type="submit" className="button primary" disabled={busy}>{busy ? 'Saving…' : 'Save bill and mark fixed'}</button></div>
  </form>;
}

const SOURCE = { RETURN_CHECK: 'Found at return', SERVICE_DUE: 'Service due', COMPLAINT: 'Complaint' };

export function MaintenancePage() {
  const { data, error, reload } = useLoad(staffApi.maintenance);
  const [busy, setBusy] = useState(null);
  const [failure, setFailure] = useState(null);
  const [billing, setBilling] = useState(null);
  if (!data) return error ? <ErrorNote error={error} onRetry={reload}/> : <Loading/>;
  const open = data.filter(t => t.status === 'OPEN');
  const done = data.filter(t => t.status === 'DONE');

  async function fixed(id) {
    setBusy(id); setFailure(null);
    try { await staffApi.maintenanceDone(id); await reload(); }
    catch (e) { setFailure(e); }
    finally { setBusy(null); }
  }

  return <>
    <ErrorNote error={error || failure} onRetry={reload}/>
    <div className="section-title">
      <h1>Maintenance</h1>
      <span className="count-pill">{open.length}</span>
      <p className="app-muted">These units cannot be rented until they are marked fixed.</p>
    </div>
    {open.length === 0 ? <Empty title="All machines are fit to rent."/> :
      <ul className="row-list">
        {open.map(t => <li key={t.id} className="row-card static">
          {t.photoUrl && <img src={t.photoUrl} alt=""/>}
          <div className="row-main">
            <strong>{t.machineId} · {t.type}</strong>
            <span>{t.issue}</span>
            <span className="app-muted small">{t.source === 'COMPLAINT' && t.issue.includes('reported by operator') ? 'Operator report' : SOURCE[t.source]} · {ago(t.reportedAt)}</span>
          </div>
          <span className={'tag ' + (t.priority === 'HIGH' ? 'bad' : t.priority === 'MEDIUM' ? 'warn' : 'muted')}>{t.priority.toLowerCase()}</span>
          {billing !== t.id && <span className="bill-buttons">
            <button type="button" className="button primary" onClick={() => setBilling(t.id)}>Fixed: add bill</button>
            <button type="button" className="text-button" disabled={busy === t.id} onClick={() => fixed(t.id)}>
              {busy === t.id ? 'Saving…' : 'Fixed, no cost'}</button></span>}
          {billing === t.id && <BillForm task={t} onCancel={() => setBilling(null)} onDone={() => { setBilling(null); reload(); }}/>}
        </li>)}
      </ul>}
    {done.length > 0 && <details className="done-list">
      <summary>Fixed recently ({done.length})</summary>
      <ul className="row-list">
        {done.map(t => <li key={t.id} className="row-card static done">
          <div className="row-main"><strong>{t.machineId} · {t.issue}</strong><span className="app-muted small">Fixed {when(t.doneAt)}</span></div>
        </li>)}
      </ul>
    </details>}
  </>;
}
