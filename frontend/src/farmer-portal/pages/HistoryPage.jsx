import { farmerApi } from '../api';
import { useLoad } from '../../shared/useLoad';
import { dayLabel, rupees, when } from '../../shared/format';
import { Empty, ErrorNote, Loading } from '../../shared/Status';
import { BOOKING_STATUS } from '../status';

const SOURCE = { APP: 'Booked in app', CALL: 'Booked by phone', SEED: 'Booked at counter' };

export function HistoryPage() {
  const { data, error, reload } = useLoad(farmerApi.history);
  if (!data) return error ? <ErrorNote error={error} onRetry={reload}/> : <Loading/>;
  return <>
    <ErrorNote error={error} onRetry={reload}/>
    <div className="section-title">
      <h1>My bookings</h1>
      <span className="count-pill">{data.length}</span>
      <p className="app-muted">Every machine you have booked, newest day first.</p>
    </div>
    {data.length === 0 ? <Empty title="No bookings yet."/> :
      <ul className="row-list">
        {data.map(b => {
          const status = BOOKING_STATUS[b.status] || { label: b.status, tone: 'muted' };
          return <li key={b.bookingId} className="row-card static">
            {b.photoUrl && <img src={b.photoUrl} alt=""/>}
            <div className="row-main">
              <strong>{b.machineId} · {b.type} · {dayLabel(b.day)}</strong>
              <span className="app-muted small">
                {SOURCE[b.source] || b.source}
                {b.plan && ` · ${b.plan === 'EMI' ? 'EMI' : 'Pay in full'} · ${rupees(b.amountPaise)}`}
                {b.startedAt && ` · taken ${when(b.startedAt)}`}
                {b.returnedAt && ` · returned ${when(b.returnedAt)}`}
              </span>
            </div>
            <span className={'tag ' + status.tone}>{status.label}</span>
          </li>;
        })}
      </ul>}
  </>;
}
