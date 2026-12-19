import { useEffect, useState } from 'react';
import { Modal } from '../../shared/Modal';
import { rupees, dayLabel } from '../../shared/format';
import { farmerApi } from '../api';

/** Machine details, a 14-day picker with free units per day, then pay in full or EMI (which holds a unit). */
export function MachineModal({ machine, profileComplete, onClose, onBooked, navigate }) {
  const [days, setDays] = useState(null);
  const [day, setDay] = useState(null);
  const [busy, setBusy] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    let active = true;
    farmerApi.availability(machine.type).then(list => {
      if (!active) return;
      setDays(list);
      setDay(list.find(d => d.free > 0)?.day || null);
    }, failure => active && setError(failure.message));
    return () => { active = false; };
  }, [machine.type]);

  async function pay(plan) {
    setBusy(plan); setError('');
    try {
      const booked = await farmerApi.book(machine.type, day, plan);
      onBooked();
      navigate(`/farmer/payments?booking=${booked.bookingId}&plan=${plan.toLowerCase()}`
        + `&amount=${booked.amountPaise}&unit=${booked.machineId}&type=${encodeURIComponent(booked.type)}&day=${booked.day}`);
    } catch (failure) {
      setError(failure.message);
      // Someone may have taken the last unit: refresh the counts.
      farmerApi.availability(machine.type).then(setDays, () => {});
    } finally { setBusy(null); }
  }

  const chosen = days?.find(d => d.day === day);
  const canPay = profileComplete && chosen?.free > 0 && !busy;

  return <Modal title={machine.type} onClose={onClose} wide footer={<>
    {!profileComplete && <span className="app-muted">Complete your profile to book.</span>}
    <button type="button" className="button secondary" disabled={!canPay} onClick={() => pay('EMI')}>{busy === 'EMI' ? 'Holding…' : 'Pay via EMI'}</button>
    <button type="button" className="button primary" disabled={!canPay} onClick={() => pay('FULL')}>{busy === 'FULL' ? 'Holding…' : 'Pay in full'}</button>
  </>}>
    <div className="equipment-detail">
      <img className="equipment-hero" src={machine.photoUrl} alt=""/>
      <div>
        <p className="equipment-hi" lang="hi">{machine.nameHi}</p>
        <p>{machine.description}</p>
        <dl className="facts">
          <div><dt>Specs</dt><dd>{machine.specs}</dd></div>
          <div><dt>Price</dt><dd><strong>{rupees(machine.dayPricePaise)}</strong> a day <span className="app-muted">(8 h × {rupees(machine.ratePaisePerHour)})</span></dd></div>
          <div><dt>Deposit</dt><dd>{rupees(machine.depositPaise)}, returned with the machine</dd></div>
          <div><dt>Operator</dt><dd>{machine.requiresOperator ? 'Comes with a trained operator' : 'Fits your tractor, no operator'}</dd></div>
        </dl>
      </div>
    </div>
    <h3 className="modal-section">Pick a day</h3>
    {!days ? <p className="app-muted" role="status">Checking free days…</p> :
      <div className="day-picker" role="radiogroup" aria-label="Day">
        {days.map(d => <button key={d.day} type="button" role="radio" aria-checked={day === d.day} disabled={d.free === 0}
          className={'day-chip' + (day === d.day ? ' selected' : '') + (d.free === 0 ? ' full' : '')} onClick={() => setDay(d.day)}>
          <strong>{dayLabel(d.day)}</strong><span>{d.free === 0 ? 'Full' : `${d.free} free`}</span>
        </button>)}
      </div>}
    {chosen && chosen.free > 0 && <p className="app-muted hold-note">Choosing how to pay holds one {machine.type.toLowerCase()} for you on {dayLabel(chosen.day).toLowerCase()}.</p>}
    {error && <div className="alert" role="alert">{error}</div>}
  </Modal>;
}
