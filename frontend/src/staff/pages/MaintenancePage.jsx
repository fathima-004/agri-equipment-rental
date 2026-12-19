import { useState } from 'react';
import { staffApi } from '../api';
import { useLoad } from '../../shared/useLoad';
import { ago, when } from '../../shared/format';
import { Empty, ErrorNote, Loading } from '../../shared/Status';

const SOURCE = { RETURN_CHECK: 'Found at return', SERVICE_DUE: 'Service due', COMPLAINT: 'Complaint' };

export function MaintenancePage() {
  const { data, error, reload } = useLoad(staffApi.maintenance);
  const [busy, setBusy] = useState(null);
  const [failure, setFailure] = useState(null);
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
          <button type="button" className="button secondary" disabled={busy === t.id} onClick={() => fixed(t.id)}>
            {busy === t.id ? 'Saving…' : 'Mark fixed'}
          </button>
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
