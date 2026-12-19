import { farmerApi } from '../api';
import { useLoad } from '../../shared/useLoad';
import { dayLabel, rupees, when } from '../../shared/format';
import { Empty, ErrorNote, Loading } from '../../shared/Status';
import { METHOD, PAYMENT_STATUS } from '../../shared/payments';

export function TransactionsPage({ navigate }) {
  const { data, error, reload } = useLoad(farmerApi.transactions);
  if (!data) return error ? <ErrorNote error={error} onRetry={reload}/> : <Loading/>;
  const paid = data.filter(t => t.status === 'SUCCEEDED').reduce((s, t) => s + t.amountPaise, 0);
  const due = data.filter(t => ['SCHEDULED', 'PENDING'].includes(t.status)).reduce((s, t) => s + t.amountPaise, 0);
  return <>
    <ErrorNote error={error} onRetry={reload}/>
    <div className="section-title">
      <h1>Payments</h1>
      <span className="count-pill">{data.length}</span>
      <p className="app-muted">Paid {rupees(paid)}{due ? ` · still due ${rupees(due)}` : ''}</p>
    </div>
    {data.length === 0 ? <Empty title="No payments yet."/> :
      <ul className="row-list">
        {data.map(t => {
          const status = PAYMENT_STATUS[t.status] || { label: t.status, tone: 'muted' };
          const payable = ['SCHEDULED', 'PENDING'].includes(t.status);
          return <li key={t.paymentId} className="row-card static">
            <div className="row-main">
              <strong>{rupees(t.amountPaise)} · {t.machineType} {t.machineId}</strong>
              <span className="app-muted small">
                {t.instalments > 1 ? `EMI part ${t.instalmentNo} of ${t.instalments}` : 'Full payment'} · rental {dayLabel(t.rentalDay)}
                {t.paidAt ? ` · paid ${when(t.paidAt)} by ${METHOD[t.method] || t.method || 'online'}` : ` · due ${dayLabel(t.dueDate)}`}
              </span>
              {t.providerPaymentId && <span className="app-muted small mono">Ref {t.providerPaymentId}</span>}
            </div>
            <span className={'tag ' + status.tone}>{status.label}</span>
            {payable && <button type="button" className="button secondary" onClick={() => navigate(`/farmer/payments?payment=${t.paymentId}`)}>Pay now</button>}
          </li>;
        })}
      </ul>}
  </>;
}
