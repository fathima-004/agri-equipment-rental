export function PaymentsPage({ navigate }) {
  const query = new URLSearchParams(location.search);
  const plan = query.get('plan') === 'emi' ? 'EMI' : 'Full payment';
  return <section className="staff-empty large">
    <strong>Payments</strong>
    <p>{query.get('type') || 'Machine'}{query.get('unit') ? ` (${query.get('unit')})` : ''} · {plan}</p>
    <p className="staff-muted">The payments page is being built next.</p>
    <button type="button" className="button secondary" onClick={() => navigate('/staff')}>Back to home</button>
  </section>;
}
