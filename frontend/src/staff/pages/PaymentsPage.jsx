import { useEffect, useState } from 'react';
import { staffApi } from '../api';
import { rupees } from '../../shared/format';
import { COUNTER_METHODS } from '../components/CounterPayment';

/** Walk-in at the counter: hold a unit of this type for a farmer and take payment in one step. */
export function PaymentsPage({ navigate }) {
  const q = new URLSearchParams(location.search);
  const type = q.get('type') || '';
  const [plan, setPlan] = useState(q.get('plan') === 'emi' ? 'EMI' : 'FULL');
  const [farmers, setFarmers] = useState([]);
  const [price, setPrice] = useState(null);
  const [farmerId, setFarmerId] = useState('');
  const [day, setDay] = useState(new Date().toLocaleDateString('en-CA', { timeZone: 'Asia/Kolkata' }));
  const [method, setMethod] = useState('CASH');
  const [reference, setReference] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [done, setDone] = useState(null);

  useEffect(() => {
    staffApi.farmers().then(list => { setFarmers(list); setFarmerId(list[0]?.id || ''); }, e => setError(e.message));
    staffApi.home().then(h => {
      const item = h.inventory.find(i => i.type === type);
      if (item) setPrice(item.ratePaisePerHour * 8);
    }, () => {});
  }, [type]);

  const first = price == null ? null : plan === 'EMI' ? price - 2 * Math.floor(price / 3) : price;

  async function submit(event) {
    event.preventDefault();
    setBusy(true); setError('');
    try { setDone(await staffApi.walkIn({ type, farmerId, day, plan, method, reference: reference.trim() || null })); }
    catch (e) { setError(e.message); }
    finally { setBusy(false); }
  }

  if (done) return <section className="app-empty large">
    <strong>Paid · order #{done.orderId}</strong>
    <p>The {type.toLowerCase()} is held for the farmer. Hand it over from Bookings (QR + video).</p>
    <button type="button" className="button primary" onClick={() => navigate('/staff/bookings')}>Go to Bookings</button>
  </section>;

  return <form className="walkin" onSubmit={submit}>
    <div className="section-title"><h1>Walk-in · {type}</h1><p className="app-muted">Hold a unit and take payment at the counter.</p></div>
    <label>Farmer
      <select value={farmerId} onChange={e => setFarmerId(e.target.value)} required>
        {farmers.map(f => <option key={f.id} value={f.id}>{f.name} · {f.village} · {f.phone}</option>)}
      </select>
    </label>
    <label>Day
      <input type="date" value={day} min={new Date().toLocaleDateString('en-CA', { timeZone: 'Asia/Kolkata' })} onChange={e => setDay(e.target.value)} required/>
    </label>
    <label>Plan
      <select value={plan} onChange={e => setPlan(e.target.value)}>
        <option value="FULL">Pay in full{price != null ? ` · ${rupees(price)}` : ''}</option>
        <option value="EMI">EMI in 3 parts{first != null ? ` · ${rupees(first)} now` : ''}</option>
      </select>
    </label>
    <label>Paid by
      <select value={method} onChange={e => setMethod(e.target.value)}>
        {COUNTER_METHODS.map(([v, l]) => <option key={v} value={v}>{l}</option>)}
      </select>
    </label>
    {method !== 'CASH' && <label>UTR / slip no.<input value={reference} maxLength={80} onChange={e => setReference(e.target.value)}/></label>}
    {error && <div className="alert" role="alert">{error}</div>}
    <div className="check-actions">
      <button type="submit" className="button primary" disabled={busy || !farmerId}>{busy ? 'Saving…' : first != null ? `Record ${rupees(first)} and hold unit` : 'Record payment'}</button>
      <button type="button" className="button secondary" onClick={() => navigate('/staff')}>Cancel</button>
    </div>
  </form>;
}
