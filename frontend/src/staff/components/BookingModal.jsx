import { useState } from 'react';
import { Modal } from '../../shared/Modal';
import { QrScanner } from './QrScanner';
import { InspectionStep } from '../../inspection/InspectionStep';
import { staffApi } from '../api';
import { dayLabel, rupees } from '../../shared/format';
import { CounterPayment } from './CounterPayment';
import { RainGauge } from '../../shared/FieldTools';

const SOURCE = { CALL: 'Phone call', APP: 'Farmer app', SEED: 'Counter', MISSED_CALL: 'Missed call' };

export function BookingModal({ booking, onClose, onHandedOver, onPaid }) {
  const [paid, setPaid] = useState(booking.paymentState === 'PAID');
  const [qr, setQr] = useState('');
  const [videoId, setVideoId] = useState(null);
  const [hours, setHours] = useState(8);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const seedDrill = booking.type === 'Seed drill';
  const [sowingChecked, setSowingChecked] = useState(!seedDrill);

  const scanned = qr.trim().toUpperCase().replace(/^DHARTI:/, '');
  const ready = paid && !booking.blockedReason && scanned === booking.machineId.toUpperCase() && videoId && sowingChecked;

  async function confirm() {
    setBusy(true); setError('');
    try {
      await staffApi.handOver(booking.id, { qr, videoId, hours: Number(hours) });
      onHandedOver();
    } catch (failure) { setError(failure.message); }
    finally { setBusy(false); }
  }

  return <Modal title={`Booking · ${booking.machineId} ${booking.type}`} onClose={onClose} wide footer={
    <button type="button" className="button primary" onClick={confirm} disabled={!ready || busy}>{busy ? 'Saving…' : 'Hand over'}</button>}>
    <div className="equipment-detail">
      {booking.photoUrl && <img className="equipment-hero" src={booking.photoUrl} alt=""/>}
      <dl className="facts">
        <div><dt>Farmer</dt><dd>{booking.farmerName}</dd></div>
        {booking.farmerPhone && <div><dt>Phone</dt><dd><a href={'tel:+91' + booking.farmerPhone}>{booking.farmerPhone}</a></dd></div>}
        {booking.village && <div><dt>Village</dt><dd>{booking.village}</dd></div>}
        <div><dt>Day</dt><dd>{dayLabel(booking.day)}</dd></div>
        <div><dt>Booked by</dt><dd>{SOURCE[booking.source] || booking.source}</dd></div>
        <div><dt>Status</dt><dd>{booking.status === 'CONFIRMED' ? 'Confirmed' : 'Booked'}</dd></div>
        <div><dt>Payment</dt><dd>{paid ? <span className="tag good">Paid</span>
          : booking.paymentState === 'AWAITING_ONLINE' ? <span className="tag warn">Farmer is paying in the app</span>
          : <span className="tag bad">Not paid · {rupees(booking.dayPricePaise)}</span>}</dd></div>
      </dl>
      {seedDrill && <div className="sowing-check">
        <RainGauge/>
        <label className="check-row"><input type="checkbox" checked={sowingChecked} onChange={e => setSowingChecked(e.target.checked)}/>
          Asked the farmer: the field has had enough rain (100 mm for soybean), the soil is moist, and seed and fertiliser are ready.</label>
      </div>}
    </div>
    {!paid && <CounterPayment bookingId={booking.id} pricePaise={booking.dayPricePaise} onPaid={() => { setPaid(true); onPaid?.(); }}/>}
    {!paid ? null : booking.blockedReason ? <div className="alert info" role="status">{booking.blockedReason}. Handover opens on the day, when the unit is free.</div>
      : <div className="check-flow">
        <p className="app-muted">Farmer is here to collect. Check the machine out.</p>
        <QrScanner expected={booking.machineId} value={qr} onScan={setQr}/>
        <InspectionStep machine={booking.machineId} sample={booking.photoUrl} phase="CHECKOUT" value={videoId} onUploaded={setVideoId}/>
        <label className="hours-field">Rental length
          <select value={hours} onChange={event => setHours(event.target.value)}>
            {[2, 4, 6, 8, 10, 12, 24, 48].map(h => <option key={h} value={h}>{h} hours</option>)}
          </select>
        </label>
        {error && <div className="alert" role="alert">{error}</div>}
      </div>}
  </Modal>;
}
