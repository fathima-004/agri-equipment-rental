import { useCallback, useState } from 'react';
import { staffApi } from '../api';
import { useLoad } from '../../shared/useLoad';
import { dayLabel, rupees, when } from '../../shared/format';
import { Empty, ErrorNote, Loading } from '../../shared/Status';
import { METHOD, PAYMENT_STATUS } from '../../shared/payments';

const ITEM_STATE = { PAID: ['Paid, not collected', 'good'], OUT: ['Out now', 'warn'], RETURNED: ['Returned', 'muted'] };

/** Transaction history (every payment) and item history (every rental of every unit). */
export function HistoryPage() {
  const load = useCallback(() => Promise.all([staffApi.transactions(), staffApi.history()]), []);
  const { data, error, reload } = useLoad(load, 60000);
  const [tab, setTab] = useState('transactions');
  if (!data) return error ? <ErrorNote error={error} onRetry={reload}/> : <Loading/>;
  const [transactions, items] = data;
  const collected = transactions.filter(t => t.status === 'SUCCEEDED').reduce((s, t) => s + t.amountPaise, 0);
  const due = transactions.filter(t => ['SCHEDULED', 'PENDING'].includes(t.status)).reduce((s, t) => s + t.amountPaise, 0);

  return <>
    <ErrorNote error={error} onRetry={reload}/>
    <div className="section-title">
      <h1>History</h1>
      <p className="app-muted">Collected {rupees(collected)} · EMI and pending still due {rupees(due)}</p>
    </div>
    <div className="segmented" role="tablist">
      <button type="button" role="tab" aria-selected={tab === 'transactions'} onClick={() => setTab('transactions')}>Transactions ({transactions.length})</button>
      <button type="button" role="tab" aria-selected={tab === 'items'} onClick={() => setTab('items')}>Items ({items.length})</button>
    </div>
    {tab === 'transactions' ? (transactions.length === 0 ? <Empty title="No payments yet."/> :
      <div className="table-wrap"><table className="data-table">
        <thead><tr><th>When</th><th>Farmer</th><th>Machine</th><th>Part</th><th>Amount</th><th>How</th><th>Status</th><th>Reference</th></tr></thead>
        <tbody>{transactions.map(t => <tr key={t.paymentId}>
          <td>{t.paidAt ? when(t.paidAt) : `due ${dayLabel(t.dueDate)}`}</td>
          <td>{t.farmerName}</td>
          <td>{t.machineId} · {dayLabel(t.rentalDay)}</td>
          <td>{t.instalments > 1 ? `${t.instalmentNo}/${t.instalments}` : 'Full'}</td>
          <td className="num">{rupees(t.amountPaise)}</td>
          <td>{t.provider === 'COUNTER' ? METHOD[t.method] : t.provider ? `${t.provider === 'SANDBOX' ? 'Online (test)' : t.provider}${t.method ? ' · ' + (METHOD[t.method] || t.method) : ''}` : '-'}</td>
          <td><span className={'tag ' + (PAYMENT_STATUS[t.status]?.tone || '')}>{PAYMENT_STATUS[t.status]?.label || t.status}</span></td>
          <td className="mono small">{t.reference || t.providerPaymentId || ''}</td>
        </tr>)}</tbody>
      </table></div>)
      : (items.length === 0 ? <Empty title="Nothing rented yet."/> :
      <div className="table-wrap"><table className="data-table">
        <thead><tr><th>Unit</th><th>Farmer</th><th>Day</th><th>Taken</th><th>Due</th><th>Returned</th><th>State</th><th>Problem</th></tr></thead>
        <tbody>{items.map(i => <tr key={i.key}>
          <td>{i.machineId} · {i.machineType}</td>
          <td>{i.farmerName}</td>
          <td>{dayLabel(i.rentalDay)}</td>
          <td>{i.startedAt ? when(i.startedAt) : '-'}</td>
          <td>{i.dueAt ? when(i.dueAt) : '-'}</td>
          <td>{i.returnedAt ? when(i.returnedAt) : '-'}</td>
          <td><span className={'tag ' + ITEM_STATE[i.state][1]}>{ITEM_STATE[i.state][0]}</span></td>
          <td>{i.issue || ''}</td>
        </tr>)}</tbody>
      </table></div>)}
  </>;
}
