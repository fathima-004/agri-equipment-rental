import { useState } from 'react';
import { staffApi } from '../api';
import { useLoad } from '../../shared/useLoad';
import { dayLabel } from '../../shared/format';
import { BookingModal } from '../components/BookingModal';
import { Empty, ErrorNote, Loading } from '../../shared/Status';

export function BookingsPage() {
  const { data, error, reload } = useLoad(staffApi.bookings, 60000);
  const [booking, setBooking] = useState(null);
  if (!data) return error ? <ErrorNote error={error} onRetry={reload}/> : <Loading/>;

  const days = [];
  for (const b of data) {
    if (days.at(-1)?.day !== b.day) days.push({ day: b.day, items: [] });
    days.at(-1).items.push(b);
  }

  return <>
    <ErrorNote error={error} onRetry={reload}/>
    <div className="section-title">
      <h1>Bookings to collect</h1>
      <span className="count-pill">{data.length}</span>
      <p className="app-muted">Booked but not picked up yet. Tap one when the farmer arrives.</p>
    </div>
    {days.length === 0 ? <Empty title="No bookings waiting.">New phone and counter bookings show up here.</Empty> :
      days.map(group => <section key={group.day} className="day-group">
        <h2>{dayLabel(group.day)} <span className="app-muted">({group.items.length})</span></h2>
        <ul className="row-list">
          {group.items.map(b => <li key={b.id}>
            <button type="button" className="row-card" onClick={() => setBooking(b)}>
              {b.photoUrl && <img src={b.photoUrl} alt=""/>}
              <div className="row-main">
                <strong>{b.machineId} · {b.type}</strong>
                <span className="app-muted">{b.farmerName}{b.village ? ' · ' + b.village : ''}{b.farmerPhone ? ' · ' + b.farmerPhone : ''}</span>
              </div>
              {b.source === 'CALL' && <span className="tag">Phone</span>}
              {b.source === 'APP' && <span className="tag">App</span>}
              {b.paymentState === 'PAID' ? <span className="tag good">Paid</span>
                : b.paymentState === 'AWAITING_ONLINE' ? <span className="tag warn">Paying online</span>
                : <span className="tag bad">Unpaid</span>}
              {b.blockedReason ? <span className="tag muted">{dayLabel(b.day) === 'Today' ? 'Waiting for unit' : 'Later'}</span>
                : <span className="tag good">Ready to collect</span>}
            </button>
          </li>)}
        </ul>
      </section>)}
    {booking && <BookingModal booking={booking} onClose={() => setBooking(null)} onHandedOver={() => { setBooking(null); reload(); }} onPaid={reload}/>}
  </>;
}
