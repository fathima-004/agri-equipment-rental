import { useCallback, useState } from 'react';
import { staffApi } from '../api';
import { useLoad } from '../../shared/useLoad';
import { ago, when } from '../../shared/format';
import { Empty, ErrorNote, Loading } from '../../shared/Status';

const REASON = { MISSED_CALL: 'Missed call', COMPLAINT: 'Complaint', ID_NOT_VERIFIED: 'Could not verify farmer', NO_DATE_FOUND: 'No free date found' };

export function MissedCallsPage() {
  const load = useCallback(() => Promise.all([staffApi.callbacks(true), staffApi.farmers()]), []);
  const { data, error, reload } = useLoad(load, 30000);
  const [closing, setClosing] = useState(null);
  const [note, setNote] = useState('');
  const [busy, setBusy] = useState(false);
  const [failure, setFailure] = useState(null);
  if (!data) return error ? <ErrorNote error={error} onRetry={reload}/> : <Loading/>;
  const [callbacks, farmers] = data;
  const names = Object.fromEntries(farmers.map(f => [f.id, f]));
  const open = callbacks.filter(c => c.status === 'OPEN').sort((a, b) => a.createdAt.localeCompare(b.createdAt));
  const done = callbacks.filter(c => c.status === 'DONE').slice(0, 20);

  async function finish(event) {
    event.preventDefault();
    setBusy(true); setFailure(null);
    try { await staffApi.callbackDone(closing, note.trim() || null); setClosing(null); setNote(''); await reload(); }
    catch (e) { setFailure(e); }
    finally { setBusy(false); }
  }

  return <>
    <ErrorNote error={error || failure} onRetry={reload}/>
    <div className="section-title">
      <h1>Missed calls</h1>
      <span className="count-pill">{open.length}</span>
      <p className="app-muted">Call these farmers back, oldest first.</p>
    </div>
    {open.length === 0 ? <Empty title="Everyone has been called back."/> :
      <ul className="row-list">
        {open.map(c => {
          const farmer = names[c.farmerId];
          return <li key={c.id} className="row-card static column">
            <div className="row-line">
              <div className="row-main">
                <strong>{farmer ? farmer.name : 'Unknown number'}{farmer ? ' · ' + farmer.village : ''}</strong>
                <span className="app-muted small">{REASON[c.reason] || c.reason} · {ago(c.createdAt)}</span>
              </div>
              <a className="button secondary" href={'tel:+91' + c.phone}>Call {c.phone}</a>
              {closing !== c.id && <button type="button" className="button primary" onClick={() => { setClosing(c.id); setNote(''); }}>Called back</button>}
            </div>
            {closing === c.id && <form className="note-form" onSubmit={finish}>
              <label htmlFor={'note-' + c.id}>What happened? (optional)</label>
              <input id={'note-' + c.id} maxLength={300} value={note} onChange={event => setNote(event.target.value)} placeholder="e.g. Booked T3 for Monday"/>
              <button type="submit" className="button primary" disabled={busy}>{busy ? 'Saving…' : 'Save'}</button>
              <button type="button" className="text-button" onClick={() => setClosing(null)}>Cancel</button>
            </form>}
          </li>;
        })}
      </ul>}
    {done.length > 0 && <details className="done-list">
      <summary>Called back ({done.length})</summary>
      <ul className="row-list">
        {done.map(c => <li key={c.id} className="row-card static done">
          <div className="row-main"><strong>{names[c.farmerId]?.name || c.phone}</strong>
            <span className="app-muted small">{when(c.doneAt)}{c.note ? ' · ' + c.note : ''}</span></div>
        </li>)}
      </ul>
    </details>}
  </>;
}
