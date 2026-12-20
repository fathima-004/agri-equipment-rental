import { useEffect, useState } from 'react';
import { DataTable } from './DataTable';
import { rupees } from '../../shared/format';
import { CropMonth } from '../../shared/FieldTools';
import { MonthChart, TypeChart } from './Charts';

const monthName = m => new Date(m + '-01').toLocaleString('en-IN', { month: 'short', year: 'numeric' });

/** Which machines made money, which sat idle, and who still owes us, for the report's period. Copy the table to share it. */
const NEXT = { SUBMITTED: 'SANCTIONED', SANCTIONED: 'RECEIVED' };

async function moveClaim(machineId, status) {
  const t = await fetch('/api/login/csrf', { credentials: 'same-origin' }).then(r => r.json());
  const r = await fetch('/api/admin/owner/subsidy/' + machineId, { method: 'POST', credentials: 'same-origin',
    headers: { 'Content-Type': 'application/json', [t.header]: t.token }, body: JSON.stringify({ status }) });
  if (!r.ok) throw new Error('Could not update the claim.');
}

export function OwnerPanel({ range }) {
  const [data, setData] = useState(null);
  const [tick, setTick] = useState(0);
  const [error, setError] = useState('');
  useEffect(() => {
    setError('');
    fetch(`/api/admin/owner?from=${range.from}&to=${range.to}`, { credentials: 'same-origin' })
      .then(r => r.ok ? r.json() : Promise.reject(new Error('Could not load the owner report.')))
      .then(setData).catch(e => setError(e.message));
  }, [range.from, range.to, tick]);
  if (error) return <p className="check-bad">{error}</p>;
  if (!data) return null;
  const total = k => data.machines.reduce((s, m) => s + (m[k] || 0), 0);
  const owed = data.owedByVillage.reduce((s, v) => s + v.owed_paise, 0);
  function share() {
    const lines = ['Dharti Agri Rentals ' + range.from + ' to ' + range.to,
      'Income ' + rupees(total('income_paise')) + ', diesel ' + rupees(total('diesel_cost_paise')) + ', net ' + rupees(total('net_paise')),
      'Owed: ' + data.owedByVillage.map(v => `${v.village} ${rupees(v.owed_paise)}`).join(', ')];
    navigator.clipboard?.writeText(lines.join('\n'));
  }
  return <section>
    <h2>Owner view: money per machine</h2>
    <div className="stat-row">
      <div className="stat"><span>Income</span><strong>{rupees(total('income_paise'))}</strong></div>
      <div className="stat"><span>Diesel cost</span><strong>{rupees(total('diesel_cost_paise'))}</strong></div>
      <div className="stat"><span>Repairs</span><strong>{rupees(total('maintenance_paise'))}</strong></div>
      <div className="stat"><span>Operator wages</span><strong>{rupees(total('operator_pay_paise'))}</strong></div>
      <div className="stat"><span>{total('net_paise') < 0 ? 'Loss' : 'Profit'}</span><strong className={total('net_paise') < 0 ? 'bad-text' : undefined}>{rupees(total('net_paise'))}</strong></div>
      <div className="stat"><span>Owed to us</span><strong className={owed > 0 ? 'bad-text' : undefined}>{rupees(owed)}</strong></div>
    </div>
    <Insights machines={data.machines}/>
    <p className="app-muted small">Profit = income − diesel − repairs (from staff's bills) − operator wages. Income = orders + job bills from the operator's record + late and damage charges. Diesel at {rupees(data.dieselPaisePerLitre)}/L. Busy = booked days in the period. No GST on farm machine hire.
      {' '}<button type="button" className="text-button" onClick={share}>Copy summary to share</button></p>
    <DataTable columns={['machine_id', 'type', 'income_paise', 'diesel_litres', 'diesel_cost_paise', 'maintenance_paise', 'operator_pay_paise', 'net_paise', 'busy_days', 'busy_percent', 'engine_hours']} rows={data.machines}/>
    <h2>Profit and loss by month</h2>
    <div className="admin-two charts"><MonthChart months={data.months}/><TypeChart machines={data.machines}/></div>
    <table className="data-table"><thead><tr><th>Month</th><th>Income</th><th>Diesel</th><th>Repairs</th><th>Operator wages</th><th>Profit / loss</th></tr></thead>
      <tbody>{data.months.length === 0 ? <tr><td colSpan={6} className="app-muted">Nothing in this period.</td></tr> : data.months.map(m => <tr key={m.month}>
        <td><strong>{monthName(m.month)}</strong></td><td>{rupees(m.income_paise)}</td><td>{rupees(m.diesel_paise)}</td><td>{rupees(m.repairs_paise)}</td>
        <td>{rupees(m.wages_paise)}</td><td className={m.profit_paise < 0 ? 'bad-text' : 'good-text'}><strong>{m.profit_paise < 0 ? 'Loss ' : ''}{rupees(Math.abs(m.profit_paise))}</strong></td></tr>)}</tbody></table>
    <h2>Repair bills</h2>
    {data.maintenanceBills.length === 0 ? <p className="app-muted">No repair bills in this period.</p> :
      <table className="data-table"><tbody>{data.maintenanceBills.map(b => <tr key={b.id}><td><strong>{b.machine_id}</strong></td><td>{b.issue}</td>
        <td>{b.bill_details}</td><td>{rupees(b.cost_paise)}</td><td>{b.bill_photo && <a href={'/api/maintenance-bills/' + b.id} target="_blank" rel="noreferrer">Bill photo</a>}</td></tr>)}</tbody></table>}
    <h2>In the fields</h2>
    <CropMonth/>
    <div className="admin-two">
      <section><h2>Owed by village</h2><DataTable columns={['village', 'farmers', 'owed_paise']} rows={data.owedByVillage} emptyText="Nobody owes anything."/></section>
      <section><h2>Subsidy claims (40%)</h2>
        {data.subsidy.length === 0 ? <p className="app-muted">No claims.</p> : <table className="data-table"><tbody>
          {data.subsidy.map(c => <tr key={c.machine_id}><td><strong>{c.machine_id}</strong></td><td>{rupees(c.subsidy_paise)} of {rupees(c.purchase_paise)}</td>
            <td>{c.subsidy_status.toLowerCase()}</td>
            <td>{NEXT[c.subsidy_status] && <button type="button" className="text-button"
              onClick={() => moveClaim(c.machine_id, NEXT[c.subsidy_status]).then(() => setTick(x => x + 1)).catch(e => setError(e.message))}>
              Mark {NEXT[c.subsidy_status].toLowerCase()}</button>}</td></tr>)}
        </tbody></table>}</section>
      <section><h2>SMS sent</h2><DataTable columns={['reason', 'status', 'messages']} rows={data.sms} emptyText="No SMS in this period."/></section>
    </div>
  </section>;
}

/** Plain answers for the owner: what earns most, what earns per unit, what sits idle, what costs most to keep running. */
function Insights({ machines }) {
  const byType = {};
  machines.forEach(m => { const t = byType[m.type] ||= { type: m.type, units: 0, net: 0, busy: 0, repairs: 0 };
    t.units++; t.net += m.net_paise; t.busy += m.busy_percent; t.repairs += m.maintenance_paise || 0; });
  const types = Object.values(byType).map(t => ({ ...t, perUnit: t.net / t.units, busy: t.busy / t.units }));
  if (types.length === 0) return null;
  const top = (list, key) => [...list].sort((a, b) => b[key] - a[key])[0];
  const best = top(types, 'net'), perUnit = top(types, 'perUnit'), busiest = top(types, 'busy');
  const idle = [...machines].sort((a, b) => a.busy_percent - b.busy_percent || a.net_paise - b.net_paise).slice(0, 3);
  const costly = top(types, 'repairs');
  return <ul className="insights">
    <li><strong>Best product:</strong> {best.type} made {rupees(best.net)} profit ({rupees(best.perUnit)} per unit).</li>
    {perUnit.type !== best.type && <li><strong>Best per machine:</strong> {perUnit.type}, {rupees(perUnit.perUnit)} each. Buy more of these first.</li>}
    <li><strong>Busiest:</strong> {busiest.type}, booked {Math.round(busiest.busy)}% of days.</li>
    <li><strong>Sitting idle:</strong> {idle.map(m => `${m.machine_id} (${m.busy_percent}%)`).join(', ')}. Offer these to sarpanch groups or move them to busier villages.</li>
    {costly.repairs > 0 && <li><strong>Costliest to keep running:</strong> {costly.type}, {rupees(costly.repairs)} in repairs.</li>}
  </ul>;
}
