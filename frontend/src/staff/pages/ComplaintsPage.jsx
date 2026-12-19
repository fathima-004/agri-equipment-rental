import { useCallback } from 'react';
import { staffApi } from '../api';
import { useLoad } from '../../shared/useLoad';
import { ago } from '../../shared/format';
import { Empty, ErrorNote, Loading } from '../../shared/Status';

const CATEGORY = { BREAKDOWN: 'Machine broke down', OPERATOR_ABSENT: 'Operator did not come', WRONG_BILL: 'Wrong bill', OTHER: 'Other' };
const STATUS = { OPEN: 'Waiting for call-back', CALLED_BACK: 'Called back' };

export function ComplaintsPage() {
  const load = useCallback(() => Promise.all([staffApi.complaints(), staffApi.farmers()]), []);
  const { data, error, reload } = useLoad(load, 60000);
  if (!data) return error ? <ErrorNote error={error} onRetry={reload}/> : <Loading/>;
  const [complaints, farmers] = data;
  const names = Object.fromEntries(farmers.map(f => [f.id, f]));
  const open = complaints.filter(c => c.status === 'OPEN').length;

  return <>
    <ErrorNote error={error} onRetry={reload}/>
    <div className="section-title">
      <h1>Complaints</h1>
      <span className="count-pill">{open}</span>
      <p className="app-muted">From the phone line and the farmer app. Each one also sits in Missed calls as a call-back.</p>
    </div>
    {complaints.length === 0 ? <Empty title="No complaints yet."/> :
      <ul className="row-list">
        {complaints.map(c => {
          const farmer = names[c.farmerId];
          return <li key={c.id} className="row-card static">
            <div className="row-main">
              <strong>{CATEGORY[c.category] || c.category}{c.machineId ? ` · ${c.machineId}` : ''}</strong>
              {c.description && <span className="complaint-text">“{c.description}”</span>}
              <span>{farmer ? `${farmer.name} · ${farmer.village}` : 'Unknown caller'} · <a href={'tel:+91' + c.phone}>{c.phone}</a></span>
              <span className="app-muted small">{ago(c.createdAt)} · {c.source === 'APP' ? 'Farmer app' : `Phone, spoke ${c.language === 'hi' ? 'Hindi' : 'English'}`}
                {c.recordingUrl && <> · <a href={c.recordingUrl} target="_blank" rel="noreferrer">Recording</a></>}</span>
            </div>
            <span className={'tag ' + (c.status === 'OPEN' ? 'warn' : 'good')}>{STATUS[c.status] || c.status}</span>
          </li>;
        })}
      </ul>}
  </>;
}
