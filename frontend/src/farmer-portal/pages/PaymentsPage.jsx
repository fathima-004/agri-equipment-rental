import { dayLabel, rupees } from '../../shared/format';

export function PaymentsPage({ navigate }) {
  const q = new URLSearchParams(location.search);
  const emi = q.get('plan') === 'emi';
  const amount = Number(q.get('amount') || 0);
  return <section className="app-empty large">
    <strong>Payment</strong>
    <p>{q.get('type')} {q.get('unit') && `(${q.get('unit')})`} · {q.get('day') && dayLabel(q.get('day'))}</p>
    <p className="pay-amount">{rupees(amount)} · {emi ? 'EMI' : 'Pay in full'}</p>
    <p className="app-muted">Your machine is held (booking #{q.get('booking')}). The payment page is being built next.</p>
    <button type="button" className="button secondary" onClick={() => navigate('/farmer')}>Back to home</button>
  </section>;
}
