import { farmerApi } from '../api';
import { useLoad } from '../../shared/useLoad';
import { dayLabel, rupees, when } from '../../shared/format';
import { Empty, ErrorNote, Loading } from '../../shared/Status';
import { ORDER_STATUS, PAYMENT_STATUS } from '../../shared/payments';
import { BOOKING_STATUS } from '../status';

const SOURCE = { CALL: 'Booked by phone', SEED: 'Booked at counter', COUNTER: 'Booked at counter' };

/** Item history: every order (with its instalments and its own history), then older bookings without an order. */
export function HistoryPage({ navigate }) {
  const { data, error, reload } = useLoad(farmerApi.history);
  if (!data) return error ? <ErrorNote error={error} onRetry={reload}/> : <Loading/>;
  const count = data.orders.length + data.otherBookings.length;
  return <>
    <ErrorNote error={error} onRetry={reload}/>
    <div className="section-title">
      <h1>My bookings</h1>
      <span className="count-pill">{count}</span>
      <p className="app-muted">Every machine you have booked, newest first. Open one to see its history.</p>
    </div>
    {count === 0 ? <Empty title="No bookings yet."/> : <ul className="row-list">
      {data.orders.map(o => {
        const status = ORDER_STATUS[o.status] || { label: o.status, tone: 'muted' };
        const next = o.instalments.find(i => i.paymentId === o.nextPaymentId);
        const canPay = next && !['EXPIRED', 'REFUND_DUE'].includes(o.status);
        return <li key={o.orderId} className="row-card static column">
          <div className="row-line">
            {o.photoUrl && <img src={o.photoUrl} alt=""/>}
            <div className="row-main">
              <strong>{o.machineId} · {o.machineType} · {dayLabel(o.rentalDay)}</strong>
              <span className="app-muted small">
                {o.plan === 'EMI' ? 'EMI' : 'Pay in full'} · {rupees(o.paidPaise)} of {rupees(o.totalPaise)} paid
                {o.startedAt && ` · taken ${when(o.startedAt)}`}{o.returnedAt && ` · returned ${when(o.returnedAt)}`}
              </span>
            </div>
            <span className={'tag ' + status.tone}>{status.label}</span>
            {canPay && <button type="button" className="button secondary"
              onClick={() => navigate(`/farmer/payments?payment=${o.nextPaymentId}`)}>Pay {rupees(next.amountPaise)}</button>}
          </div>
          <details className="order-details">
            <summary>Order #{o.orderId} history</summary>
            {o.instalments.length > 1 && <ul className="instalments">
              {o.instalments.map(i => <li key={i.paymentId}>
                Part {i.instalmentNo}: {rupees(i.amountPaise)} · {i.paidAt ? `paid ${when(i.paidAt)}` : `due ${dayLabel(i.dueDate)}`}
                <span className={'tag ' + (PAYMENT_STATUS[i.status]?.tone || '')}>{PAYMENT_STATUS[i.status]?.label || i.status}</span>
              </li>)}
            </ul>}
            <ol className="timeline">
              {o.events.map((e, n) => <li key={n}><span className="app-muted small">{when(e.at)}</span> {e.note}</li>)}
            </ol>
          </details>
        </li>;
      })}
      {data.otherBookings.map(b => {
        const status = BOOKING_STATUS[b.status] || { label: b.status, tone: 'muted' };
        return <li key={'b' + b.bookingId} className="row-card static">
          {b.photoUrl && <img src={b.photoUrl} alt=""/>}
          <div className="row-main">
            <strong>{b.machineId} · {b.type} · {dayLabel(b.day)}</strong>
            <span className="app-muted small">{SOURCE[b.source] || b.source} · pay at the counter</span>
          </div>
          <span className={'tag ' + status.tone}>{status.label}</span>
        </li>;
      })}
    </ul>}
  </>;
}
