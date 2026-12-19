import { useEffect, useState } from 'react';
import { DataTable } from './DataTable';
import { rupees } from '../../shared/format';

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
      <div className="stat"><span>Net</span><strong>{rupees(total('net_paise'))}</strong></div>
      <div className="stat"><span>Owed to us</span><strong className={owed > 0 ? 'bad-text' : undefined}>{rupees(owed)}</strong></div>
    </div>
    <p className="app-muted small">Income = orders + job bills from the operator's record + late and damage charges. Diesel at {rupees(data.dieselPaisePerLitre)}/L. Busy = booked days in the period. No GST on farm machine hire.
      {' '}<button type="button" className="text-button" onClick={share}>Copy summary to share</button></p>
    <DataTable columns={['machine_id', 'type', 'income_paise', 'diesel_litres', 'diesel_cost_paise', 'net_paise', 'busy_days', 'busy_percent', 'engine_hours']} rows={data.machines}/>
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
