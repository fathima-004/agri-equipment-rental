import { useState } from 'react';
import { Modal } from '../../shared/Modal';
import { QrScanner } from './QrScanner';
import { InspectionStep } from '../../inspection/InspectionStep';
import { staffApi } from '../api';
import { duration, rupees, when } from '../../shared/format';

export function RentalModal({ rental, onClose, onReturned }) {
  const [returning, setReturning] = useState(false);
  const [qr, setQr] = useState('');
  const [videoId, setVideoId] = useState(null);
  const [problem, setProblem] = useState(false);
  const [issue, setIssue] = useState('');
  const [damage, setDamage] = useState('');
  const [settled, setSettled] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const scanned = qr.trim().toUpperCase().replace(/^DHARTI:/, '');
  const ready = scanned === rental.machineId.toUpperCase() && videoId && (!problem || issue.trim());
  const usedHours = Math.max(0, (Date.now() - new Date(rental.startedAt).getTime()) / 36e5);

  async function confirm() {
    setBusy(true); setError('');
    try {
      setSettled(await staffApi.returnUnit(rental.id, { qr, videoId, issue: problem ? issue.trim() : null, damagePaise: problem && damage ? Math.round(Number(damage) * 100) : null }));
    } catch (failure) { setError(failure.message); }
    finally { setBusy(false); }
  }

  if (settled) return <Modal title={`${rental.machineId} returned`} onClose={onReturned} footer={<button type="button" className="button primary" onClick={onReturned}>Done</button>}>
    <table className="settlement"><tbody>
      <tr><td>Late</td><td>{settled.lateDays} day{settled.lateDays === 1 ? '' : 's'} · {rupees(settled.latePaise)}</td></tr>
      <tr><td>Damage</td><td>{rupees(settled.damagePaise)}</td></tr>
      <tr><td>Deposit held</td><td>{rupees(settled.depositPaise)}</td></tr>
      <tr className="total"><td>Refund to farmer</td><td>{rupees(settled.refundPaise)}</td></tr>
      {settled.duePaise > 0 && <tr className="total text-bad"><td>Still due</td><td>{rupees(settled.duePaise)}</td></tr>}
    </tbody></table>
    <p className="app-muted small">The farmer gets this by SMS.</p>
  </Modal>;

  return <Modal title={`${rental.machineId} · ${rental.type}`} onClose={onClose} wide footer={returning ? <>
    <button type="button" className="button secondary" onClick={() => setReturning(false)} disabled={busy}>Back</button>
    <button type="button" className="button primary" onClick={confirm} disabled={!ready || busy}>{busy ? 'Saving…' : 'Confirm return'}</button>
  </> : <button type="button" className="button primary" onClick={() => setReturning(true)}>Return</button>}>
    {!returning ? <div className="equipment-detail">
      <img className="equipment-hero" src={rental.photoUrl} alt=""/>
      <div>
        <dl className="facts">
          <div><dt>Farmer</dt><dd>{rental.farmerName}</dd></div>
          <div><dt>Phone</dt><dd><a href={'tel:+91' + rental.farmerPhone}>{rental.farmerPhone}</a></dd></div>
          {rental.village && <div><dt>Village</dt><dd>{rental.village}</dd></div>}
          <div><dt>Out since</dt><dd>{when(rental.startedAt)}</dd></div>
          <div><dt>Due back</dt><dd>{when(rental.dueAt)}</dd></div>
          <div><dt>{rental.overdue ? 'Overdue by' : 'Time left'}</dt>
            <dd className={rental.overdue ? 'text-bad' : ''}>{duration(rental.minutesLeft)}</dd></div>
          <div><dt>Running bill</dt><dd>{rupees(usedHours * rental.ratePaisePerHour)} <span className="app-muted">({usedHours.toFixed(1)} h × {rupees(rental.ratePaisePerHour)})</span></dd></div>
        </dl>
        <div className="progress large" aria-label={`${rental.progress}% of rental time used`}>
          <span className={rental.overdue ? 'over' : ''} style={{ width: rental.progress + '%' }}/>
        </div>
      </div>
    </div> : <div className="check-flow">
      <p className="app-muted">Check {rental.machineId} in. Both steps are needed.</p>
      <QrScanner expected={rental.machineId} value={qr} onScan={setQr}/>
      <InspectionStep machine={rental.machineId} sample={rental.photoUrl} phase="RETURN" since={rental.startedAt} value={videoId} onUploaded={setVideoId}
        onDamage={(count, text) => { if (count) { setProblem(true); setIssue(old => old.trim() ? old : text); } }}/>
      <label className="problem-toggle">
        <input type="checkbox" checked={problem} onChange={event => setProblem(event.target.checked)}/>
        Found a problem? It goes to Maintenance and the unit is not rented until fixed.
      </label>
      {problem && <textarea className="issue-input" maxLength={200} rows={2} value={issue}
        onChange={event => setIssue(event.target.value)} placeholder="e.g. Rear left tyre cut, hydraulic leak" aria-label="Problem found"/>}
      {problem && <label className="hours-field">Repair cost to take from the deposit (₹)
        <input type="number" min="0" step="10" value={damage} onChange={event => setDamage(event.target.value)} placeholder="e.g. 250"/></label>}
      {error && <div className="alert" role="alert">{error}</div>}
    </div>}
  </Modal>;
}
