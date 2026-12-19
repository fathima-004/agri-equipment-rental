import { useCallback, useState } from 'react';
import { adminApi } from '../api';
import { DataTable } from '../components/DataTable';
import { OwnerPanel } from '../components/OwnerPanel';
import { useQuery } from '../components/useQuery';
import { rupees } from '../../shared/format';
import { ErrorNote, Loading } from '../../shared/Status';

const iso = d => d.toLocaleDateString('en-CA', { timeZone: 'Asia/Kolkata' });
const shift = days => { const d = new Date(); d.setDate(d.getDate() + days); return iso(d); };

function Bars({ rows }) {
  if (!rows.length) return <p className="app-muted">No money collected in this period.</p>;
  const max = Math.max(...rows.map(r => Number(r.paise)));
  return <div className="admin-bars" role="img" aria-label="Money collected per day">
    {rows.map(r => <div key={r.paid_day} className="admin-bar" title={`${r.paid_day}: ${rupees(r.paise)}`}>
      <span style={{ height: `${Math.max(4, Number(r.paise) / max * 100)}%` }}/>
      <small>{String(r.paid_day).slice(5)}</small>
    </div>)}
  </div>;
}

function Insight({ type, range, onClose }) {
  const loader = useCallback(params => adminApi.insight(type, params), [type]);
  const { data, error } = useQuery(loader, range);
  return <section className="admin-insight">
    <header><h2>{type}: insight</h2><button type="button" className="text-button" onClick={onClose}>Close</button></header>
    <ErrorNote error={error}/>
    {!data ? <Loading/> : <>
      <div className="stat-row">
        <div className="stat"><span>Utilisation</span><strong>{data.utilisation}%</strong></div>
        <div className="stat"><span>Order value</span><strong>{rupees(data.valuePaise)}</strong></div>
        <div className="stat"><span>Per unit</span><strong>{rupees(data.valuePerUnitPaise)}</strong></div>
        <div className="stat"><span>Average order</span><strong>{rupees(data.avgOrderPaise)}</strong></div>
        <div className="stat"><span>Complaints</span><strong>{data.complaints}</strong></div>
      </div>
      <h3>By unit</h3>
      <DataTable columns={['machine_id', 'booked_days', 'value_paise', 'repairs']} rows={data.byUnit}/>
      <h3>By month</h3>
      <DataTable columns={['y', 'mo', 'orders', 'value_paise']} rows={data.byMonth} emptyText="No paid orders in this period."/>
      <h3>Repairs and reports</h3>
      <DataTable columns={['machine_id', 'issue', 'priority', 'source', 'status', 'reported_at']} rows={data.issues} emptyText="No repairs logged."/>
    </>}
  </section>;
}

export function ReportsPage() {
  const [range, setRange] = useState({ from: shift(-29), to: shift(30) });
  const [type, setType] = useState(null);
  const { data, error } = useQuery(adminApi.report, range);
  return <>
    <div className="section-title">
      <h1>Business report</h1>
      <p className="app-muted">Orders by rental day, money by the day it was paid.</p>
    </div>
    <form className="admin-filters" onSubmit={e => e.preventDefault()}>
      <label>From<input type="date" value={range.from} onChange={e => setRange({ ...range, from: e.target.value })}/></label>
      <label>To<input type="date" value={range.to} onChange={e => setRange({ ...range, to: e.target.value })}/></label>
      <button type="button" className="text-button" onClick={() => setRange({ from: shift(0), to: shift(0) })}>Today</button>
      <button type="button" className="text-button" onClick={() => setRange({ from: shift(-6), to: shift(0) })}>This week</button>
      <button type="button" className="text-button" onClick={() => { const d = new Date(); setRange({ from: shift(1 - d.getDate()), to: shift(0) }); }}>This month</button>
      <button type="button" className="text-button" onClick={() => setRange({ from: shift(-364), to: shift(0) })}>Last 12 months</button>
      <button type="button" className="text-button" onClick={() => setRange({ from: shift(-29), to: shift(0) })}>Last 30 days</button>
      <button type="button" className="text-button" onClick={() => setRange({ from: shift(-89), to: shift(30) })}>Season view</button>
    </form>
    <ErrorNote error={error}/>
    {!data ? <Loading/> : <>
      <div className="stat-row">
        <div className="stat"><span>Collected</span><strong>{rupees(data.collectedPaise)}</strong></div>
        <div className="stat"><span>Booked value</span><strong>{rupees(data.bookedValuePaise)}</strong></div>
        <div className="stat"><span>EMI still due</span><strong>{rupees(data.emiDuePaise)}</strong></div>
        <div className="stat"><span>EMI overdue</span><strong className={data.emiOverduePaise > 0 ? 'bad-text' : undefined}>{rupees(data.emiOverduePaise)}</strong></div>
        <div className="stat"><span>Checkout success</span><strong>{data.checkoutConversion == null ? '—' : data.checkoutConversion + '%'}</strong></div>
        <div className="stat"><span>Open repairs · complaints</span><strong>{data.openMaintenance} · {data.complaints}</strong></div>
      </div>
      <OwnerPanel range={range}/>
      <h2>Money collected per day</h2>
      <Bars rows={data.collectedByDay}/>

      <h2>Products</h2>
      <p className="app-muted small">Utilisation = booked unit-days ÷ (units × days in the period). Open a product for its insight.</p>
      <div className="table-wrap"><table className="data-table">
        <thead><tr><th>Product</th><th>Units</th><th>Out now</th><th>In repair</th><th>Booked days</th><th>Utilisation</th>
          <th className="num">Order value</th><th className="num">Collected</th><th>Complaints</th><th></th></tr></thead>
        <tbody>{data.products.map(p => <tr key={p.type}>
          <td><strong>{p.type}</strong></td><td>{p.units}</td><td>{p.outNow}</td><td>{p.inMaintenance}</td><td>{p.bookedDays}</td>
          <td><span className="admin-meter"><span style={{ width: Math.min(100, p.utilisation) + '%' }}/></span> {p.utilisation}%</td>
          <td className="num">{rupees(p.valuePaise)}</td><td className="num">{rupees(p.collectedPaise)}</td><td>{p.complaints}</td>
          <td><button type="button" className="text-button" onClick={() => setType(p.type)}>Insight</button></td>
        </tr>)}</tbody>
      </table></div>
      {type && <Insight type={type} range={range} onClose={() => setType(null)}/>}

      <div className="admin-two">
        <section><h2>Orders by status</h2><DataTable columns={['status', 'orders', 'value_paise']} rows={data.ordersByStatus}/></section>
        <section><h2>Paid by</h2><DataTable columns={['provider', 'method', 'payments', 'paise']} rows={data.collectedByMethod}/></section>
        <section><h2>Channel and plan</h2><DataTable columns={['channel', 'plan', 'orders', 'value_paise']} rows={data.byChannel}/></section>
        <section><h2>Top farmers</h2><DataTable columns={['farmer_id', 'farmer_name', 'village', 'orders', 'value_paise']} rows={data.topFarmers}/></section>
      </div>
      <h2>Refunds due</h2>
      <DataTable columns={['order_id', 'farmer_name', 'machine_id', 'rental_day', 'paid_paise']} rows={data.refundDue} emptyText="No refunds due."/>
    </>}
  </>;
}
