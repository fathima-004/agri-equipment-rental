import { useState } from 'react';
import { adminApi } from '../api';
import { useLoad } from '../../shared/useLoad';
import { rupees, when } from '../../shared/format';
import { ErrorNote, Loading } from '../../shared/Status';

const toPaise = rupeesText => rupeesText === '' ? null : Math.round(Number(rupeesText) * 100);

function Reprice({ item, onSaved }) {
  const [rate, setRate] = useState(String(item.ratePaisePerHour / 100));
  const [deposit, setDeposit] = useState(String(item.depositPaise / 100));
  const [reason, setReason] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  async function save(e) {
    e.preventDefault(); setBusy(true); setError(null);
    try { onSaved(await adminApi.reprice(item.type, { ratePaisePerHour: toPaise(rate), depositPaise: toPaise(deposit), reason })); setReason(''); }
    catch (x) { setError(x); } finally { setBusy(false); }
  }
  return <form className="admin-inline" onSubmit={save}>
    <label>₹ per hour<input type="number" min="10" step="1" value={rate} onChange={e => setRate(e.target.value)} required/></label>
    <label>Deposit ₹<input type="number" min="0" step="1" value={deposit} onChange={e => setDeposit(e.target.value)} required/></label>
    <label>Reason<input value={reason} maxLength={200} onChange={e => setReason(e.target.value)} placeholder="e.g. Diesel price rise" required/></label>
    <button className="button primary" disabled={busy}>{busy ? 'Saving…' : 'Change price'}</button>
    <ErrorNote error={error}/>
  </form>;
}

function AddUnits({ item, onSaved }) {
  const [count, setCount] = useState(1);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  async function add() {
    setBusy(true); setError(null);
    try { onSaved(await adminApi.addUnits(item.type, Number(count))); } catch (x) { setError(x); } finally { setBusy(false); }
  }
  return <div className="admin-inline">
    <label>Add units<input type="number" min="1" max="20" value={count} onChange={e => setCount(e.target.value)}/></label>
    <button type="button" className="button secondary" disabled={busy} onClick={add}>{busy ? 'Adding…' : 'Add'}</button>
    <ErrorNote error={error}/>
  </div>;
}

const blank = { type: '', nameHi: '', description: '', specs: '', rate: '', deposit: '0', requiresOperator: false, unitPrefix: '', units: 1, photoUrl: '' };

function NewEquipment({ onSaved }) {
  const [f, setF] = useState(blank);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const set = k => e => setF({ ...f, [k]: e.target.type === 'checkbox' ? e.target.checked : e.target.value });
  async function save(e) {
    e.preventDefault(); setBusy(true); setError(null);
    try {
      await adminApi.createEquipment({ type: f.type, nameHi: f.nameHi, description: f.description, specs: f.specs,
        ratePaisePerHour: toPaise(f.rate), depositPaise: toPaise(f.deposit), requiresOperator: f.requiresOperator,
        unitPrefix: f.unitPrefix, units: Number(f.units), photoUrl: f.photoUrl || null });
      setF(blank); onSaved();
    } catch (x) { setError(x); } finally { setBusy(false); }
  }
  return <form className="op-form admin-new" onSubmit={save}>
    <h2>Add a new product</h2>
    <div className="admin-grid">
      <label>Name<input value={f.type} onChange={set('type')} required maxLength={40} placeholder="e.g. Rotavator"/></label>
      <label>Hindi name<input value={f.nameHi} onChange={set('nameHi')} required maxLength={60} placeholder="e.g. रोटावेटर"/></label>
      <label>₹ per hour<input type="number" min="10" value={f.rate} onChange={set('rate')} required/></label>
      <label>Deposit ₹<input type="number" min="0" value={f.deposit} onChange={set('deposit')} required/></label>
      <label>Unit code<input value={f.unitPrefix} onChange={set('unitPrefix')} required maxLength={3} placeholder="e.g. RV"/></label>
      <label>Units<input type="number" min="1" max="20" value={f.units} onChange={set('units')} required/></label>
    </div>
    <label>Description<input value={f.description} onChange={set('description')} required maxLength={400}/></label>
    <label>Specs<input value={f.specs} onChange={set('specs')} required maxLength={200} placeholder="e.g. 42 blades · 1.8 m"/></label>
    <label><span>Photo <span className="app-muted">(optional: /equipment/… or https://…)</span></span><input value={f.photoUrl} onChange={set('photoUrl')}/></label>
    <label className="op-check"><input type="checkbox" checked={f.requiresOperator} onChange={set('requiresOperator')}/><span>Needs a driver (operators are assigned)</span></label>
    <ErrorNote error={error}/>
    <button className="button primary" disabled={busy}>{busy ? 'Adding…' : 'Add product'}</button>
  </form>;
}

export function EquipmentPage() {
  const { data, error, reload } = useLoad(adminApi.equipment);
  const [open, setOpen] = useState(null);
  if (!data) return error ? <ErrorNote error={error} onRetry={reload}/> : <Loading/>;
  return <>
    <div className="section-title">
      <h1>Equipment and prices</h1>
      <p className="app-muted">A new price applies to new orders only. Orders already placed, paid or part-paid keep their price.</p>
    </div>
    <ul className="admin-equipment">
      {data.map(item => <li key={item.type} className="job-card">
        <header className="job-head">
          <img src={item.photoUrl} alt=""/>
          <div>
            <h2>{item.type} <span className="app-muted">· {item.nameHi}</span></h2>
            <p className="app-muted small">{item.specs}{item.requiresOperator ? ' · with operator' : ''}</p>
          </div>
          <div className="admin-price"><strong>{rupees(item.ratePaisePerHour)}/h</strong><span className="app-muted small">{rupees(item.dayPricePaise)} a day · deposit {rupees(item.depositPaise)}</span></div>
        </header>
        <div className="admin-units">{item.units.map(u => <span key={u.id} className={'tag ' + (u.state === 'OUT' ? 'warn' : u.state === 'MAINTENANCE' ? 'bad' : 'good')}>{u.id}</span>)}</div>
        <button type="button" className="text-button" onClick={() => setOpen(open === item.type ? null : item.type)}>{open === item.type ? 'Close' : 'Change price or add units'}</button>
        {open === item.type && <div className="admin-edit">
          <Reprice item={item} onSaved={reload}/>
          <AddUnits item={item} onSaved={reload}/>
          {item.priceHistory.length > 0 && <>
            <h3>Price history</h3>
            <ul className="timeline">{item.priceHistory.map(h => <li key={h.id}><span className="app-muted small">{when(h.happenedAt)} · {h.actorName}</span> {h.beforeValue} → {h.afterValue} ({h.note})</li>)}</ul>
          </>}
        </div>}
      </li>)}
    </ul>
    <NewEquipment onSaved={reload}/>
  </>;
}
