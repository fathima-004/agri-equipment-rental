import { operatorApi } from '../api';
import { useLoad } from '../../shared/useLoad';
import { dayLabel, rupees } from '../../shared/format';
import { Empty, ErrorNote, Loading } from '../../shared/Status';

function state(row) {
  if (row.status === 'DONE') return row.payoutStatus === 'PAID' ? ['Paid to you', 'good'] : ['To be paid', 'warn'];
  return row.status === 'STARTED' ? ['Working', 'warn'] : ['Upcoming', 'muted'];
}

export function EarningsPage() {
  const { data, error, reload } = useLoad(operatorApi.earnings);
  if (!data) return error ? <ErrorNote error={error} onRetry={reload}/> : <Loading/>;
  const month = new Date().toLocaleDateString('en-IN', { month: 'long' });
  return <>
    <div className="section-title">
      <h1>Earnings</h1>
      <p className="app-muted">{data.jobsDone} jobs done · {rupees(data.earnedTotalPaise)} earned in all</p>
    </div>
    <div className="stat-row">
      <div className="stat"><span>Earned in {month}</span><strong>{rupees(data.earnedThisMonthPaise)}</strong></div>
      <div className="stat"><span>To be paid to you</span><strong>{rupees(data.toBePaidPaise)}</strong></div>
      <div className="stat"><span>Already paid</span><strong>{rupees(data.paidOutPaise)}</strong></div>
      <div className="stat"><span>From upcoming jobs</span><strong>{rupees(data.upcomingPaise)}</strong></div>
    </div>
    {data.jobs.length === 0 ? <Empty title="No jobs yet."/> :
      <div className="table-wrap"><table className="data-table">
        <thead><tr><th>Day</th><th>Machine</th><th>Farmer</th><th>Work</th><th>Hours</th><th className="num">Amount</th><th>Status</th></tr></thead>
        <tbody>{data.jobs.map(r => {
          const [label, tone] = state(r);
          return <tr key={r.jobId}>
            <td>{dayLabel(r.day)}</td>
            <td>{r.machineId} · {r.type}</td>
            <td>{r.farmerName || '—'}{r.village ? ` · ${r.village}` : ''}</td>
            <td>{r.task}</td>
            <td>{r.hours}</td>
            <td className="num">{rupees(r.payPaise)}</td>
            <td><span className={'tag ' + tone}>{label}</span></td>
          </tr>;
        })}</tbody>
      </table></div>}
  </>;
}
