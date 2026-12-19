import { useEffect, useMemo, useState } from 'react';
import { sarpanchApi } from '../api';
import { rupees, dayLabel } from '../../shared/format';
import { ErrorNote, Loading } from '../../shared/Status';

const iso = d => d.toLocaleDateString('en-CA', { timeZone: 'Asia/Kolkata' });
const plus = n => { const d = new Date(); d.setDate(d.getDate() + n); return iso(d); };
const newKey = () => (crypto.randomUUID ? crypto.randomUUID() : String(Date.now()) + Math.random().toString(16).slice(2)).replace(/[^A-Za-z0-9-]/g, '');

/** Farmers down the side, machines across the top: tick who needs what on the chosen day. */
export function BookPage({ home, navigate }) {
  const [day, setDay] = useState(plus(1));
  const [free, setFree] = useState(null);
  const [picked, setPicked] = useState({});
  const [plan, setPlan] = useState('FULL');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const [key, setKey] = useState(newKey);

  useEffect(() => {
    let live = true;
    setFree(null);
    sarpanchApi.availability(day).then(r => live && setFree(Object.fromEntries(r.map(x => [x.type, x.free]))), e => live && setError(e));
    return () => { live = false; };
  }, [day]);

  const toggle = (farmerId, type) => {
    setKey(newKey());
    setPicked(p => { const k = farmerId + '|' + type; const n = { ...p }; if (n[k]) delete n[k]; else n[k] = true; return n; });
  };
  const items = Object.keys(picked).map(k => { const [farmerId, type] = k.split('|'); return { farmerId, type }; });
  const count = type => items.filter(i => i.type === type).length;
  const rate = home.groupRate;
  const discount = items.length >= rate.minMachines ? rate.discountPercent : 0;
  const total = useMemo(() => items.reduce((sum, i) => {
    const m = home.machines.find(x => x.type === i.type);
    return sum + m.dayPricePaise - Math.floor(m.dayPricePaise * discount / 100);
  }, 0), [items, discount, home.machines]);
  const over = free ? home.machines.filter(m => count(m.type) > (free[m.type] ?? 0)) : [];

  async function book() {
    setBusy(true); setError(null);
    try {
      await sarpanchApi.book({ day, plan, items }, key);
      navigate('/sarpanch/bookings');
    } catch (x) { setError(x); } finally { setBusy(false); }
  }

  if (home.members.length === 0) return <>
    <div className="section-title"><h1>Book machines</h1></div>
    <p className="admin-empty app-muted">Add farmers to your group first. <button type="button" className="text-button" onClick={() => navigate('/sarpanch')}>Go to My group</button></p>
  </>;

  return <>
    <div className="section-title">
      <h1>Book machines</h1>
      <p className="app-muted">Pick the day, then tick the machines each farmer needs. Each farmer gets their own booking and receipt.</p>
    </div>
    <div className="admin-filters">
      <label>Day<input type="date" value={day} min={plus(0)} max={plus(60)} onChange={e => { setDay(e.target.value); setKey(newKey()); }}/></label>
      <label>Payment<select value={plan} onChange={e => { setPlan(e.target.value); setKey(newKey()); }}>
        <option value="FULL">Pay in full now</option><option value="EMI">EMI: 3 parts (first part now)</option></select></label>
      <span className="app-muted small">{dayLabel(day)}</span>
    </div>
    {!free ? <Loading/> : <div className="table-wrap"><table className="data-table sp-matrix">
      <thead><tr><th>Farmer</th>{home.machines.map(m => <th key={m.type} className={count(m.type) > (free[m.type] ?? 0) ? 'sp-over' : undefined}>
        <img src={m.photoUrl} alt=""/>
        <span>{m.type}</span>
        <small>{rupees(m.dayPricePaise)}/day</small>
        <small className={(free[m.type] ?? 0) === 0 ? 'bad-text' : undefined}>{count(m.type)} of {free[m.type] ?? 0} free</small>
      </th>)}</tr></thead>
      <tbody>{home.members.map(f => <tr key={f.id}>
        <td><strong>{f.name}</strong><div className="app-muted small">ID {f.id} · {f.village}</div></td>
        {home.machines.map(m => {
          const on = !!picked[f.id + '|' + m.type];
          const full = !on && count(m.type) >= (free[m.type] ?? 0);
          return <td key={m.type} className="sp-cell">
            <label className={'sp-tick' + (on ? ' on' : '')}>
              <input type="checkbox" checked={on} disabled={full} onChange={() => toggle(f.id, m.type)}
                aria-label={`${m.type} for ${f.name}`}/>
            </label>
          </td>;
        })}
      </tr>)}</tbody>
    </table></div>}

    <div className="sp-summary">
      <div>
        <strong>{items.length} machine{items.length === 1 ? '' : 's'} · {rupees(total)}</strong>
        <span className="app-muted small">
          {discount > 0 ? `Group rate: ${discount}% off every machine.`
            : rate.discountPercent > 0 ? `Add ${Math.max(0, rate.minMachines - items.length)} more for ${rate.discountPercent}% off.` : ''}
          {plan === 'EMI' && items.length > 0 ? ' First of 3 parts is due now.' : ''}
          {' '}Machines are held for 15 minutes after booking until paid.
        </span>
      </div>
      <button type="button" className="button primary" disabled={busy || items.length === 0 || over.length > 0 || !home.profileComplete} onClick={book}>
        {busy ? 'Booking…' : `Book ${items.length || ''} machine${items.length === 1 ? '' : 's'}`}
      </button>
    </div>
    {over.length > 0 && <p className="bad-text small">Not enough {over.map(m => m.type.toLowerCase()).join(', ')} free on this day.</p>}
    <ErrorNote error={error}/>
  </>;
}
