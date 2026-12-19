import { useState } from 'react';
import { staffApi } from '../api';
import { rupees } from '../../shared/format';

export const COUNTER_METHODS = [['CASH', 'Cash'], ['UPI_QR', 'UPI (shop QR)'], ['CARD_POS', 'Card machine']];

/** Staff record money taken at the counter. The server prices it; staff only say how it was paid. */
export function CounterPayment({ bookingId, pricePaise, onPaid }) {
  const [plan, setPlan] = useState('FULL');
  const [method, setMethod] = useState('CASH');
  const [reference, setReference] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const first = plan === 'EMI' ? pricePaise - 2 * Math.floor(pricePaise / 3) : pricePaise;

  async function save(event) {
    event.preventDefault();
    setBusy(true); setError('');
    try { await staffApi.counterPayment(bookingId, { plan, method, reference: reference.trim() || null }); onPaid(); }
    catch (e) { setError(e.message); }
    finally { setBusy(false); }
  }

  return <form className="check-step counter-pay" onSubmit={save}>
    <div className="check-step-head">
      <span className="check-dot">₹</span>
      <div><strong>Take payment first</strong><p>The machine cannot leave until it is paid.</p></div>
    </div>
    <div className="pay-grid">
      <label>Plan
        <select value={plan} onChange={e => setPlan(e.target.value)}>
          <option value="FULL">Full · {rupees(pricePaise)}</option>
          <option value="EMI">EMI · {rupees(first)} now, 2 more parts</option>
        </select>
      </label>
      <label>Paid by
        <select value={method} onChange={e => setMethod(e.target.value)}>
          {COUNTER_METHODS.map(([v, l]) => <option key={v} value={v}>{l}</option>)}
        </select>
      </label>
      {method !== 'CASH' && <label>UTR / slip no.
        <input value={reference} maxLength={80} onChange={e => setReference(e.target.value)} placeholder="e.g. 4321 0987 6543"/>
      </label>}
    </div>
    {error && <p className="check-bad" role="alert">{error}</p>}
    <button type="submit" className="button primary" disabled={busy}>{busy ? 'Saving…' : `Record ${rupees(first)} received`}</button>
  </form>;
}
