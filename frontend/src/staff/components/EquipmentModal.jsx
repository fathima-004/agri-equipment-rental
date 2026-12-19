import { useState } from 'react';
import { Modal } from '../../shared/Modal';
import { UnitQr } from './UnitQr';
import { rupees } from '../../shared/format';

const STATE = { FREE: 'Free', OUT: 'Out', BOOKED_TODAY: 'Booked today', MAINTENANCE: 'Maintenance' };

export function EquipmentModal({ item, onClose, navigate }) {
  const [unit, setUnit] = useState(item.units.find(u => u.state === 'FREE')?.id || item.units[0]?.id);
  const none = item.free === 0;
  const pay = plan => navigate(`/staff/payments?type=${encodeURIComponent(item.type)}&plan=${plan}`
    + (unit ? `&unit=${encodeURIComponent(unit)}` : ''));
  return <Modal title={item.type} onClose={onClose} wide footer={<>
    {none && <span className="app-muted">No unit is free right now.</span>}
    <button type="button" className="button secondary" disabled={none} onClick={() => pay('emi')}>Pay in EMI</button>
    <button type="button" className="button primary" disabled={none} onClick={() => pay('full')}>Pay in full</button>
  </>}>
    <div className="equipment-detail">
      <img className="equipment-hero" src={item.photoUrl} alt=""/>
      <div>
        <p className="equipment-hi" lang="hi">{item.nameHi}</p>
        <p>{item.description}</p>
        <dl className="facts">
          <div><dt>Specs</dt><dd>{item.specs}</dd></div>
          <div><dt>Rate</dt><dd>{rupees(item.ratePaisePerHour)} / hour</dd></div>
          <div><dt>Deposit</dt><dd>{rupees(item.depositPaise)}</dd></div>
          <div><dt>Free now</dt><dd><strong>{item.free}</strong> of {item.total}</dd></div>
        </dl>
      </div>
    </div>
    <h3 className="modal-section">Units</h3>
    <div className="unit-chips" role="radiogroup" aria-label="Choose a unit">
      {item.units.map(u => <button key={u.id} type="button" role="radio" aria-checked={unit === u.id}
        className={`unit-chip ${u.state.toLowerCase()}${unit === u.id ? ' selected' : ''}`} onClick={() => setUnit(u.id)}>
        <strong>{u.id}</strong><span>{STATE[u.state]}</span>
      </button>)}
    </div>
    {unit && <div className="qr-row">
      <UnitQr unit={unit}/>
      <p className="app-muted">The sticker on {unit}. Staff scan it at handover and return.</p>
    </div>}
  </Modal>;
}
