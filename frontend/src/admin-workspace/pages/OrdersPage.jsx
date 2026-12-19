import { useEffect, useState } from 'react';
import { adminApi, ORDER_STATUSES } from '../api';
import { DataTable, Pager } from '../components/DataTable';
import { Filters } from '../components/Filters';
import { useQuery } from '../components/useQuery';
import { rupees } from '../../shared/format';
import { ErrorNote, Loading } from '../../shared/Status';

const LIMIT = 50;
const COLUMNS = ['order_id', 'created_at', 'rental_day', 'farmer_id', 'farmer_name', 'village', 'machine_type', 'machine_id',
  'plan', 'channel', 'status', 'total_paise', 'paid_paise'];

export function useTypes() {
  const [types, setTypes] = useState([]);
  useEffect(() => { adminApi.equipment().then(list => setTypes(list.map(t => [t.type, t.type])), () => {}); }, []);
  return types;
}

export function OrdersPage() {
  const types = useTypes();
  const [filters, setFilters] = useState({});
  const [offset, setOffset] = useState(0);
  const { data, error } = useQuery(adminApi.orders, { ...filters, limit: LIMIT, offset });
  const fields = [
    { key: 'farmer', label: 'Farmer name', type: 'text', placeholder: 'e.g. Ramesh' },
    { key: 'farmerId', label: 'Farmer ID', type: 'text', placeholder: 'e.g. 1001' },
    { key: 'village', label: 'Village', type: 'text' },
    { key: 'type', label: 'Product', type: 'select', options: types },
    { key: 'machine', label: 'Unit', type: 'text', placeholder: 'e.g. T3' },
    { key: 'status', label: 'Status', type: 'select', options: ORDER_STATUSES.map(s => [s, s.replace('_', ' ').toLowerCase()]) },
    { key: 'plan', label: 'Plan', type: 'select', options: [['FULL', 'Full'], ['EMI', 'EMI']] },
    { key: 'channel', label: 'Channel', type: 'select', options: [['APP', 'App'], ['COUNTER', 'Counter']] },
    { key: 'from', label: 'Rental day from', type: 'date' },
    { key: 'to', label: 'to', type: 'date' },
  ];
  return <>
    <div className="section-title">
      <h1>Orders</h1>
      <p className="app-muted">Every order by everyone. Combine any filters. Orders can't be edited or deleted.</p>
    </div>
    <Filters fields={fields} value={filters} onChange={f => { setFilters(f); setOffset(0); }}/>
    <ErrorNote error={error}/>
    {!data ? <Loading/> : <>
      <div className="stat-row">
        <div className="stat"><span>Orders</span><strong>{data.summary.orders}</strong></div>
        <div className="stat"><span>Order value</span><strong>{rupees(data.summary.value_paise)}</strong></div>
        <div className="stat"><span>Paid so far</span><strong>{rupees(data.summary.paid_paise)}</strong></div>
      </div>
      <DataTable columns={COLUMNS} rows={data.rows}/>
      <Pager total={data.total} limit={LIMIT} offset={offset} onPage={setOffset}/>
    </>}
  </>;
}
