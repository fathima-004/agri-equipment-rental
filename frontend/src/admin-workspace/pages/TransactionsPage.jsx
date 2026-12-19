import { useState } from 'react';
import { adminApi, PAYMENT_STATUSES } from '../api';
import { DataTable, Pager } from '../components/DataTable';
import { Filters } from '../components/Filters';
import { useQuery } from '../components/useQuery';
import { useTypes } from './OrdersPage';
import { rupees } from '../../shared/format';
import { ErrorNote, Loading } from '../../shared/Status';

const LIMIT = 50;
const COLUMNS = ['on_day', 'paid_at', 'order_id', 'farmer_name', 'machine_type', 'machine_id', 'instalment_no', 'instalments',
  'amount_paise', 'status', 'provider', 'method', 'provider_payment_id', 'reference', 'due_date'];

export function TransactionsPage() {
  const types = useTypes();
  const [filters, setFilters] = useState({});
  const [offset, setOffset] = useState(0);
  const { data, error } = useQuery(adminApi.transactions, { ...filters, limit: LIMIT, offset });
  const fields = [
    { key: 'farmer', label: 'Farmer name', type: 'text' },
    { key: 'farmerId', label: 'Farmer ID', type: 'text' },
    { key: 'type', label: 'Product', type: 'select', options: types },
    { key: 'machine', label: 'Unit', type: 'text' },
    { key: 'order', label: 'Order #', type: 'text' },
    { key: 'status', label: 'Status', type: 'select', options: PAYMENT_STATUSES.map(s => [s, s.toLowerCase()]) },
    { key: 'provider', label: 'Provider', type: 'select', options: [['COUNTER', 'Counter'], ['SANDBOX', 'Online (test)'], ['RAZORPAY', 'Razorpay']] },
    { key: 'method', label: 'Method', type: 'select', options: [['CASH', 'Cash'], ['UPI_QR', 'UPI QR'], ['CARD_POS', 'Card machine'], ['upi', 'UPI online'], ['card', 'Card online']] },
    { key: 'from', label: 'From', type: 'date' },
    { key: 'to', label: 'To', type: 'date' },
  ];
  return <>
    <div className="section-title">
      <h1>Transactions</h1>
      <p className="app-muted">Every payment and EMI instalment. Read-only: a payment can't be removed or edited once placed.</p>
    </div>
    <Filters fields={fields} value={filters} onChange={f => { setFilters(f); setOffset(0); }}/>
    <ErrorNote error={error}/>
    {!data ? <Loading/> : <>
      <div className="stat-row">
        <div className="stat"><span>Rows</span><strong>{data.summary.payments}</strong></div>
        <div className="stat"><span>Collected</span><strong>{rupees(data.summary.collected_paise)}</strong></div>
        <div className="stat"><span>Still due</span><strong>{rupees(data.summary.due_paise)}</strong></div>
      </div>
      <DataTable columns={COLUMNS} rows={data.rows}/>
      <Pager total={data.total} limit={LIMIT} offset={offset} onPage={setOffset}/>
    </>}
  </>;
}
