import { useState } from 'react';
import { farmerApi } from '../api';
import { useLoad } from '../../shared/useLoad';
import { dayLabel, duration, rupees, time } from '../../shared/format';
import { Empty, ErrorNote, Loading } from '../../shared/Status';
import { MachineModal } from '../components/MachineModal';
import { BOOKING_STATUS } from '../status';

export function HomePage({ navigate }) {
  const { data, error, reload } = useLoad(farmerApi.home, 60000);
  const [machine, setMachine] = useState(null);
  if (!data) return error ? <ErrorNote error={error} onRetry={reload}/> : <Loading/>;
  const mine = [...data.withMe, ...data.upcoming];

  return <>
    <ErrorNote error={error} onRetry={reload}/>
    {!data.profileComplete && <div className="alert info" role="status">
      Add your phone and village before booking.
      <button type="button" className="text-button" onClick={() => navigate('/farmer/profile')}>Complete profile</button>
    </div>}
    <section aria-labelledby="mine-title">
      <div className="section-title">
        <h1 id="mine-title">My machines</h1>
        <span className="count-pill">{mine.length}</span>
        <p className="app-muted">What you have now and what you have booked.</p>
      </div>
      {mine.length === 0 ? <Empty title="You have not rented anything yet.">Pick a machine below to book it.</Empty> :
        <ul className="rental-list">
          {data.withMe.map(m => <li key={'r' + m.rentalId} className={'rental-card static' + (m.overdue ? ' overdue' : '')}>
            <img src={m.photoUrl} alt=""/>
            <div className="rental-main">
              <div className="rental-top">
                <strong>{m.machineId} · {m.type}</strong>
                <span className={m.overdue ? 'tag bad' : 'tag warn'}>{m.overdue ? 'Return now' : 'With you'}</span>
              </div>
              <span className="app-muted">Return by {time(m.dueAt)}{m.overdue ? '' : ` · ${duration((new Date(m.dueAt) - Date.now()) / 60000)} left`}</span>
              <div className="progress" aria-label={`${m.progress}% of rental time used`}><span className={m.overdue ? 'over' : ''} style={{ width: m.progress + '%' }}/></div>
            </div>
          </li>)}
          {data.upcoming.map(m => <li key={'b' + m.bookingId} className="rental-card static upcoming">
            <img src={m.photoUrl} alt=""/>
            <div className="rental-main">
              <div className="rental-top">
                <strong>{m.machineId} · {m.type}</strong>
                <span className="tag">{BOOKING_STATUS[m.status]?.label || m.status}</span>
              </div>
              <span className="app-muted">Collect {dayLabel(m.day).toLowerCase()} from the Dharti yard</span>
            </div>
          </li>)}
        </ul>}
    </section>

    <section aria-labelledby="machines-title" className="inventory-section">
      <div className="section-title">
        <h2 id="machines-title">Machines you can book</h2>
        <p className="app-muted">Tap one to see the price and free days.</p>
      </div>
      <ul className="inventory-grid">
        {data.machines.map(m => <li key={m.type}>
          <button type="button" className="inventory-card" onClick={() => setMachine(m)}>
            <img src={m.photoUrl} alt=""/>
            <div className="inventory-text">
              <strong>{m.type}</strong>
              <span lang="hi" className="app-muted">{m.nameHi}</span>
              <span className="rate">{rupees(m.dayPricePaise)}/day</span>
              <span className="app-muted small">{m.requiresOperator ? 'With operator' : 'Attach to your tractor'}</span>
            </div>
            <span className={'free-badge' + (m.freeToday === 0 ? ' none' : '')}>{m.freeToday}<small> free today</small></span>
          </button>
        </li>)}
      </ul>
    </section>
    {machine && <MachineModal machine={machine} profileComplete={data.profileComplete} navigate={navigate}
      onClose={() => setMachine(null)} onBooked={() => setMachine(null)}/>}
  </>;
}
