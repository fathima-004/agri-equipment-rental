import { useState } from 'react';
import { sarpanchApi } from '../api';
import { paymentsApi } from '../../shared/payments';
import { useLoad } from '../../shared/useLoad';
import { rupees, dayLabel, time } from '../../shared/format';
import { ErrorNote, Loading } from '../../shared/Status';

const STATUS = {
  AWAITING_PAYMENT: ['Waiting for payment', 'warn'], PAID: ['Paid', 'good'], IN_USE: ['In use', 'good'],
  COMPLETED: ['Returned', 'good'], EXPIRED: ['Released (not paid)', 'bad'], REFUND_DUE: ['Refund due', 'warn'],
};
const GROUP = { AWAITING_PAYMENT: ['Waiting for payment', 'warn'], CONFIRMED: ['Confirmed', 'good'], RELEASED: ['Released', 'bad'] };

function Pay({ group, onDone }) {
  const [checkouts, setCheckouts] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  async function open() {
    setBusy(true); setError(null);
    try { setCheckouts(await sarpanchApi.checkout(group.id)); } catch (x) { setError(x); } finally { setBusy(false); }
  }
  async function simulate(outcome) {
    setBusy(true); setError(null);
    try { for (const c of checkouts) await paymentsApi.sandbox(c.paymentId, outcome); onDone(); }
    catch (x) { setError(x); onDone(); } finally { setBusy(false); }
  }
  if (!checkouts) return <div className="sp-pay">
    <button type="button" className="button primary" disabled={busy} onClick={open}>{busy ? 'Opening…' : `Pay ${rupees(group.dueNowPaise)} now`}</button>
    <ErrorNote error={error}/>
  </div>;
  const sandbox = checkouts.every(c => c.provider === 'SANDBOX');
  return <div className="sandbox-box">
    <strong>{rupees(checkouts.reduce((s, c) => s + c.amountPaise, 0))} for {checkouts.length} booking{checkouts.length === 1 ? '' : 's'}</strong>
    {sandbox ? <>
      <span className="app-muted small">Test payment provider: no real money moves.</span>
      <button type="button" className="button primary" disabled={busy} onClick={() => simulate('success')}>Simulate a successful payment</button>
      <button type="button" className="button secondary" disabled={busy} onClick={() => simulate('failure')}>Simulate a declined payment</button>
    </> : <span className="app-muted small">Pay each booking from its payment page, or at the Dharti counter.</span>}
    <ErrorNote error={error}/>
  </div>;
}

export function BookingsPage({ navigate }) {
  const { data, error, reload } = useLoad(sarpanchApi.groups, 20000);
  if (!data) return error ? <ErrorNote error={error} onRetry={reload}/> : <Loading/>;
  return <>
    <div className="section-title">
      <h1>Group bookings</h1>
      <p className="app-muted">Every farmer also gets this booking under their own farmer ID: in the app, on the phone line and at the counter.</p>
    </div>
    {data.length === 0 && <p className="admin-empty app-muted">No group bookings yet. <button type="button" className="text-button" onClick={() => navigate('/sarpanch/book')}>Book machines</button></p>}
    <ul className="admin-equipment">{data.map(g => {
      const [label, tone] = GROUP[g.status] || [g.status, ''];
      const hold = g.orders.find(o => o.status === 'AWAITING_PAYMENT')?.holdExpiresAt;
      return <li key={g.id} className="job-card">
        <header className="sp-group-head">
          <div>
            <h2>{dayLabel(g.day)} · {g.orders.length} machine{g.orders.length === 1 ? '' : 's'}</h2>
            <p className="app-muted small">Group #{g.id} · {g.plan === 'EMI' ? 'EMI in 3 parts' : 'Paid in full'}{g.discountPercent > 0 ? ` · group rate ${g.discountPercent}% off` : ''}</p>
          </div>
          <div className="admin-price"><strong>{rupees(g.totalPaise)}</strong><span className={'tag ' + tone}>{label}</span></div>
        </header>
        <div className="table-wrap"><table className="data-table">
          <thead><tr><th>Farmer</th><th>Machine</th><th>Unit</th><th className="num">Price</th><th>Status</th></tr></thead>
          <tbody>{g.orders.map(o => { const [l, t] = STATUS[o.status] || [o.status, '']; return <tr key={o.orderId}>
            <td><strong>{o.farmerName}</strong><div className="app-muted small">ID {o.farmerId} · {o.village}</div></td>
            <td>{o.type}</td><td className="mono">{o.machineId}</td><td className="num">{rupees(o.totalPaise)}</td>
            <td><span className={'tag ' + t}>{l}</span></td>
          </tr>; })}</tbody>
        </table></div>
        {g.dueNowPaise > 0 && <>
          {hold && <p className="app-muted small">Machines are held until {time(hold)}. Unpaid ones are released after that.</p>}
          <Pay group={g} onDone={reload}/>
        </>}
      </li>;
    })}</ul>
  </>;
}
