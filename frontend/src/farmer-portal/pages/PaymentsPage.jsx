import { useCallback, useEffect, useState } from 'react';
import { paymentsApi, loadRazorpay } from '../../shared/payments';
import { dayLabel, duration, rupees } from '../../shared/format';
import { ErrorNote, Loading } from '../../shared/Status';

/** Checkout for one instalment. Paid is shown only after the server has verified the provider's signature. */
export function PaymentsPage({ navigate }) {
  const paymentId = new URLSearchParams(location.search).get('payment');
  const [view, setView] = useState(null);
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);
  const [now, setNow] = useState(Date.now());

  const refresh = useCallback(async () => {
    let current = await paymentsApi.get(paymentId);
    if (!['SUCCEEDED', 'EXPIRED'].includes(current.status) && !current.providerOrderId) current = await paymentsApi.checkout(paymentId);
    setView(current);
  }, [paymentId]);

  useEffect(() => {
    if (!paymentId) return;
    refresh().catch(setError);
    const tick = setInterval(() => setNow(Date.now()), 1000);
    return () => clearInterval(tick);
  }, [paymentId, refresh]);

  if (!paymentId) return <ErrorNote error={new Error('No payment chosen.')}/>;
  if (!view) return error ? <ErrorNote error={error} onRetry={() => refresh().catch(setError)}/> : <Loading label="Opening payment…"/>;

  const left = view.holdExpiresAt ? (new Date(view.holdExpiresAt) - now) / 60000 : null;
  const part = view.instalments > 1 ? `Part ${view.instalmentNo} of ${view.instalments} (EMI)` : 'Pay in full';
  const done = view.status === 'SUCCEEDED';
  const expired = view.status === 'EXPIRED' || (left !== null && left <= 0 && !done);

  async function act(run) {
    setBusy(true); setError(null);
    try { setView(await run()); } catch (e) { setError(e); await refresh().catch(() => {}); }
    finally { setBusy(false); }
  }

  async function payWithRazorpay() {
    const Razorpay = await loadRazorpay();
    await new Promise((resolve, reject) => {
      const checkout = new Razorpay({
        key: view.params.key, order_id: view.params.orderId, amount: view.params.amount, currency: view.params.currency,
        name: view.params.name, description: view.params.description,
        handler: response => paymentsApi.confirm(paymentId, response).then(setView).then(resolve, reject),
        modal: { ondismiss: () => resolve() },
      });
      checkout.on('payment.failed', response => reject(new Error(response.error?.description || 'Payment failed.')));
      checkout.open();
    });
  }

  return <section className="checkout">
    <div className="checkout-card">
      <p className="app-muted">{view.machineType} {view.machineId} · {dayLabel(view.rentalDay)}</p>
      <p className="checkout-amount">{rupees(view.amountPaise)}</p>
      <p className="app-muted">{part}</p>

      {done ? <div className="checkout-done" role="status">
        <span className="check-dot done" aria-hidden="true">✓</span>
        <div><strong>Paid</strong><p>Collect {view.machineId} from the Dharti yard {dayLabel(view.rentalDay).toLowerCase()}. Show this booking at the counter.</p></div>
      </div> : expired ? <div className="alert" role="alert">
        The 15-minute hold ran out and the machine was released. Book again from Home.
      </div> : <>
        {left !== null && <p className={'hold-timer' + (left < 3 ? ' urgent' : '')}>Machine held for {duration(left)} more</p>}
        {view.lastError && <div className="alert" role="alert">Last try failed: {view.lastError}. You can try again.</div>}
        {view.provider === 'SANDBOX' && <div className="sandbox-box">
          <strong>Test payment provider</strong>
          <p className="app-muted small">{view.params?.note || 'No real money moves.'} The server checks a signed confirmation, like with a real provider.</p>
          <div className="check-actions">
            <button type="button" className="button primary" disabled={busy} onClick={() => act(() => paymentsApi.sandbox(paymentId, 'success'))}>
              {busy ? 'Paying…' : `Pay ${rupees(view.amountPaise)} with UPI`}</button>
            <button type="button" className="button secondary" disabled={busy} onClick={() => act(() => paymentsApi.sandbox(paymentId, 'failure'))}>Simulate a declined payment</button>
          </div>
        </div>}
        {view.provider === 'RAZORPAY' && <button type="button" className="button primary" disabled={busy}
          onClick={() => act(async () => { await payWithRazorpay(); return paymentsApi.get(paymentId); })}>Pay {rupees(view.amountPaise)}</button>}
        {!view.providerOrderId && <button type="button" className="button secondary" onClick={() => act(() => paymentsApi.checkout(paymentId))}>Try opening payment again</button>}
      </>}
      <ErrorNote error={error}/>
      <div className="check-actions checkout-links">
        <button type="button" className="text-button" onClick={() => navigate('/farmer/bookings')}>My bookings</button>
        <button type="button" className="text-button" onClick={() => navigate('/farmer')}>Home</button>
      </div>
    </div>
  </section>;
}
