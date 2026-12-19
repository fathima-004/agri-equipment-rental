import { useState } from 'react';
import { staffApi } from '../api';
import { useLoad } from '../../shared/useLoad';
import { duration, time } from '../../shared/format';
import { rupees } from '../../shared/format';
import { EquipmentModal } from '../components/EquipmentModal';
import { RentalModal } from '../components/RentalModal';
import { Empty, ErrorNote, Loading } from '../../shared/Status';
import { CropMonth, DriversFree, RainGauge } from '../../shared/FieldTools';

export function HomePage({ navigate }) {
  const { data, error, reload } = useLoad(staffApi.home, 60000);
  const [rental, setRental] = useState(null);
  const [item, setItem] = useState(null);

  if (!data) return error ? <ErrorNote error={error} onRetry={reload}/> : <Loading/>;
  const freeTotal = data.inventory.reduce((sum, i) => sum + i.free, 0);

  return <>
    <ErrorNote error={error} onRetry={reload}/>
    <RainGauge canRecord/>
    <CropMonth/>
    <section aria-labelledby="out-title">
      <div className="section-title">
        <h1 id="out-title">Out in the field</h1>
        <span className="count-pill">{data.rentedOut.length}</span>
        <p className="app-muted">Closest to finishing first. Tap one to check it back in.</p>
      </div>
      {data.rentedOut.length === 0 ? <Empty title="Nothing is out right now."/> :
        <ul className="rental-list">
          {data.rentedOut.map(r => <li key={r.id}>
            <button type="button" className={'rental-card' + (r.overdue ? ' overdue' : '')} onClick={() => setRental(r)}>
              <img src={r.photoUrl} alt=""/>
              <div className="rental-main">
                <div className="rental-top">
                  <strong>{r.machineId} · {r.type}</strong>
                  <span className={r.overdue ? 'tag bad' : r.progress >= 75 ? 'tag warn' : 'tag'}>
                    {r.overdue ? `Overdue ${duration(r.minutesLeft)}` : `${duration(r.minutesLeft)} left`}
                  </span>
                </div>
                <span className="app-muted">{r.farmerName}{r.village ? ' · ' + r.village : ''} · due {time(r.dueAt)}</span>
                <div className="progress" aria-label={`${r.progress}% of rental time used`}>
                  <span className={r.overdue ? 'over' : ''} style={{ width: r.progress + '%' }}/>
                </div>
              </div>
            </button>
          </li>)}
        </ul>}
    </section>

    <section aria-labelledby="inv-title" className="inventory-section">
      <div className="section-title">
        <h2 id="inv-title">Inventory</h2>
        <span className="count-pill teal">{freeTotal} free</span>
        <p className="app-muted">Tap a machine to see units and take payment.</p>
      </div>
      <DriversFree/>
      <ul className="inventory-grid">
        {data.inventory.map(i => <li key={i.type}>
          <button type="button" className="inventory-card" onClick={() => setItem(i)}>
            <img src={i.photoUrl} alt=""/>
            <div className="inventory-text">
              <strong>{i.type}</strong>
              <span lang="hi" className="app-muted">{i.nameHi}</span>
              <span className="rate">{rupees(i.ratePaisePerHour)}/h</span>
              <span className="app-muted small">{i.out} out · {i.bookedToday} booked today · {i.maintenance} in repair</span>
            </div>
            <span className={'free-badge' + (i.free === 0 ? ' none' : '')}>{i.free}<small>/{i.total} free</small></span>
          </button>
        </li>)}
      </ul>
    </section>

    {rental && <RentalModal rental={rental} onClose={() => setRental(null)} onReturned={() => { setRental(null); reload(); }}/>}
    {item && <EquipmentModal item={item} onClose={() => setItem(null)} navigate={navigate}/>}
  </>;
}
