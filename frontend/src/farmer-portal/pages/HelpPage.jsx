import { useCallback, useState } from 'react';
import { farmerApi } from '../api';
import { useLoad } from '../../shared/useLoad';
import { ago } from '../../shared/format';
import { ErrorNote, Loading } from '../../shared/Status';
import { CATEGORY } from '../status';
import { VoiceInput } from '../../shared/FieldTools';

const STATUS = { OPEN: { label: 'We will call you', tone: 'warn' }, CALLED_BACK: { label: 'Called back', tone: 'good' } };

export function HelpPage() {
  const load = useCallback(() => Promise.all([farmerApi.complaints(), farmerApi.history()]), []);
  const { data, error, reload } = useLoad(load);
  const [category, setCategory] = useState('BREAKDOWN');
  const [machineId, setMachineId] = useState('');
  const [description, setDescription] = useState('');
  const [busy, setBusy] = useState(false);
  const [failure, setFailure] = useState(null);
  const [sent, setSent] = useState(false);
  if (!data) return error ? <ErrorNote error={error} onRetry={reload}/> : <Loading/>;
  const [complaints, history] = data;
  const booked = [...history.orders.map(o => ({ machineId: o.machineId, type: o.machineType })), ...history.otherBookings];
  const units = [...new Map(booked.filter(b => b.machineId).map(b => [b.machineId, b])).values()];

  async function submit(event) {
    event.preventDefault();
    setBusy(true); setFailure(null); setSent(false);
    try {
      await farmerApi.complain({ category, machineId: machineId || null, description: description.trim() });
      setDescription(''); setMachineId(''); setSent(true);
      await reload();
    } catch (e) { setFailure(e); }
    finally { setBusy(false); }
  }

  return <>
    <div className="section-title">
      <h1>Help</h1>
      <p className="app-muted">Tell us what went wrong. The Dharti office will call you back.</p>
    </div>
    <div className="help-grid">
      <form className="help-form" onSubmit={submit}>
        <h2>Raise a complaint</h2>
        <label>What is it about?
          <select value={category} onChange={event => setCategory(event.target.value)}>
            {Object.entries(CATEGORY).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
          </select>
        </label>
        <label><span>Which machine? <span className="app-muted">(optional)</span></span>
          <select value={machineId} onChange={event => setMachineId(event.target.value)}>
            <option value="">Not about one machine</option>
            {units.map(b => <option key={b.machineId} value={b.machineId}>{b.machineId} · {b.type}</option>)}
          </select>
        </label>
        <label>What happened?
          <textarea rows={4} maxLength={500} required minLength={5} value={description}
            onChange={event => setDescription(event.target.value)} placeholder="e.g. The tractor stopped after one hour and the operator left."/>
        </label>
        <VoiceInput onText={text => setDescription(d => (d ? d + ' ' : '') + text)}/>
        <span className="app-muted small">{description.length}/500</span>
        <ErrorNote error={failure}/>
        {sent && <p className="check-ok" role="status">Sent. The office will call you back.</p>}
        <button type="submit" className="button primary" disabled={busy || description.trim().length < 5}>{busy ? 'Sending…' : 'Send complaint'}</button>
        <p className="app-muted small">Or call the Dharti office: give a missed call and we will ring you back.</p>
      </form>
      <section>
        <h2>Your complaints</h2>
        {complaints.length === 0 ? <p className="app-muted">None so far.</p> :
          <ul className="row-list">
            {complaints.map(c => {
              const status = STATUS[c.status] || { label: c.status, tone: 'muted' };
              return <li key={c.id} className="row-card static">
                <div className="row-main">
                  <strong>{CATEGORY[c.category] || c.category}{c.machineId ? ` · ${c.machineId}` : ''}</strong>
                  {c.description && <span>{c.description}</span>}
                  <span className="app-muted small">{ago(c.createdAt)}{c.source === 'CALL' ? ' · by phone' : ''}</span>
                </div>
                <span className={'tag ' + status.tone}>{status.label}</span>
              </li>;
            })}
          </ul>}
      </section>
    </div>
  </>;
}
