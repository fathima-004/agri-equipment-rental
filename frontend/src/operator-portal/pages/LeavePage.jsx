import { useState } from 'react';
import { operatorApi, clock } from '../api';
import { useLoad } from '../../shared/useLoad';
import { dayLabel } from '../../shared/format';
import { ErrorNote, Loading } from '../../shared/Status';

const todayIso = () => new Date().toLocaleDateString('en-CA', { timeZone: 'Asia/Kolkata' });

export function LeavePage() {
  const { data, error, reload } = useLoad(operatorApi.leaves);
  const [day, setDay] = useState(todayIso());
  const [wholeDay, setWholeDay] = useState(true);
  const [from, setFrom] = useState('09:00');
  const [to, setTo] = useState('13:00');
  const [reason, setReason] = useState('');
  const [busy, setBusy] = useState(false);
  const [failure, setFailure] = useState(null);
  const [result, setResult] = useState(null);

  async function submit(event) {
    event.preventDefault();
    setBusy(true); setFailure(null); setResult(null);
    try {
      setResult(await operatorApi.applyLeave({ day, wholeDay, from: wholeDay ? null : from, to: wholeDay ? null : to, reason: reason.trim() || null }));
      setReason('');
      reload();
    } catch (e) { setFailure(e); } finally { setBusy(false); }
  }

  async function cancel(id) {
    setFailure(null);
    try { await operatorApi.cancelLeave(id); reload(); } catch (e) { setFailure(e); }
  }

  return <>
    <div className="section-title">
      <h1>Leave</h1>
      <p className="app-muted">Take a whole day or a few hours off. Jobs in that time go to another operator.</p>
    </div>
    <div className="op-grid">
      <form className="op-form" onSubmit={submit}>
        <h2>Apply for leave</h2>
        <label>Day<input type="date" value={day} min={todayIso()} onChange={e => setDay(e.target.value)} required/></label>
        <fieldset className="op-choice">
          <legend>How long?</legend>
          <label><input type="radio" checked={wholeDay} onChange={() => setWholeDay(true)}/> Whole day</label>
          <label><input type="radio" checked={!wholeDay} onChange={() => setWholeDay(false)}/> Some hours</label>
        </fieldset>
        {!wholeDay && <div className="op-hours">
          <label>From<input type="time" value={from} min="05:00" max="21:00" onChange={e => setFrom(e.target.value)} required/></label>
          <label>To<input type="time" value={to} min="05:00" max="21:00" onChange={e => setTo(e.target.value)} required/></label>
        </div>}
        <label><span>Reason <span className="app-muted">(optional)</span></span>
          <input value={reason} maxLength={200} onChange={e => setReason(e.target.value)} placeholder="e.g. Family wedding"/>
        </label>
        <ErrorNote error={failure}/>
        {result && <p className="check-ok" role="status">
          Leave approved.{result.releasedJobs > 0 && ` ${result.releasedJobs} job${result.releasedJobs > 1 ? 's' : ''} handed back`}
          {result.releasedJobs > 0 && (result.reassigned === result.releasedJobs ? ', already given to another operator.'
            : `; the office will find someone for ${result.releasedJobs - result.reassigned}.`)}
        </p>}
        <button type="submit" className="button primary" disabled={busy}>{busy ? 'Sending…' : 'Apply'}</button>
      </form>
      <section>
        <h2>Your leave</h2>
        {!data ? (error ? <ErrorNote error={error} onRetry={reload}/> : <Loading/>) : data.length === 0 ? <p className="app-muted">None yet.</p> :
          <ul className="row-list">
            {data.map(l => <li key={l.id} className="row-card static">
              <div className="row-main">
                <strong>{dayLabel(l.day)} · {l.wholeDay ? 'Whole day' : `${clock(l.from)} – ${clock(l.to)}`}</strong>
                {l.reason && <span>{l.reason}</span>}
                {l.releasedJobs > 0 && <span className="app-muted small">{l.releasedJobs} job{l.releasedJobs > 1 ? 's' : ''} handed back</span>}
              </div>
              <span className={'tag ' + (l.status === 'APPROVED' ? 'good' : 'muted')}>{l.status === 'APPROVED' ? 'Approved' : 'Cancelled'}</span>
              {l.canCancel && <button type="button" className="text-button" onClick={() => cancel(l.id)}>Cancel</button>}
            </li>)}
          </ul>}
      </section>
    </div>
  </>;
}
