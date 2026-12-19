import { useState } from 'react';
import { operatorApi, clock, CONDITION } from '../api';
import { useLoad } from '../../shared/useLoad';
import { dayLabel, rupees } from '../../shared/format';
import { Empty, ErrorNote, Loading } from '../../shared/Status';

const STATUS = { SCHEDULED: ['Not started', 'muted'], STARTED: ['Working', 'warn'], DONE: ['Done', 'good'] };

function mapLink(query) {
  return 'https://www.google.com/maps/search/?api=1&query=' + encodeURIComponent(query);
}

function JobCard({ job, onChange, navigate }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const m = job.machine || {};
  const [label, tone] = STATUS[job.status] || [job.status, 'muted'];

  async function act(run) {
    setBusy(true); setError(null);
    try { await run(job.id); onChange(); } catch (e) { setError(e); } finally { setBusy(false); }
  }

  return <article className="job-card">
    <header className="job-head">
      {job.photoUrl && <img src={job.photoUrl} alt=""/>}
      <div>
        <p className="job-time">{clock(job.startsAt)} – {clock(job.endsAt)}</p>
        <h2>{job.machineId} · {job.type} <span className="app-muted">· {job.task}</span></h2>
      </div>
      <span className={'tag ' + tone}>{label}</span>
    </header>
    {m.inMaintenance && <div className="alert" role="alert">This unit has an open repair. Call the yard before you start.</div>}
    <div className="job-grid">
      <section>
        <h3>Farmer</h3>
        <p><strong>{job.farmerName || 'Walk-in farmer'}</strong></p>
        {job.farmerPhone && <a className="job-link" href={`tel:+91${job.farmerPhone}`}>Call {job.farmerPhone}</a>}
      </section>
      <section>
        <h3>Where</h3>
        <p><strong>{job.village || 'Ask the farmer'}</strong></p>
        {job.fieldNote ? <p>{job.fieldNote}</p> : <p className="app-muted small">Field not noted. Call the farmer for the exact plot.</p>}
        {job.mapQuery && <a className="job-link" href={mapLink(job.mapQuery)} target="_blank" rel="noreferrer">Open in Maps ↗</a>}
      </section>
      <section>
        <h3>Machine</h3>
        <dl className="job-specs">
          <div><dt>Registration</dt><dd>{m.registrationNumber || '—'}</dd></div>
          <div><dt>Model</dt><dd>{[m.manufacturer, m.model].filter(Boolean).join(' ') || '—'}</dd></div>
          <div><dt>Fuel</dt><dd>{m.fuelType ? m.fuelType.toLowerCase() : '—'}</dd></div>
          <div><dt>Condition</dt><dd>{CONDITION[m.condition] || '—'}</dd></div>
          {m.engineHours != null && <div><dt>Engine hours</dt><dd>{m.engineHours}</dd></div>}
          {m.nextServiceDue && <div><dt>Next service</dt><dd>{dayLabel(m.nextServiceDue)}</dd></div>}
          {m.specs && <div><dt>Specs</dt><dd>{m.specs}</dd></div>}
        </dl>
      </section>
    </div>
    <footer className="job-foot">
      <span className="job-pay">You earn {rupees(job.payPaise)}</span>
      <ErrorNote error={error}/>
      <div className="check-actions">
        <button type="button" className="button secondary" onClick={() => navigate(`/operator/report?machine=${job.machineId}`)}>Report a problem</button>
        {job.canStart && <button type="button" className="button primary" disabled={busy} onClick={() => act(operatorApi.start)}>{busy ? 'Starting…' : 'Start job'}</button>}
        {job.canFinish && <button type="button" className="button primary" disabled={busy} onClick={() => act(operatorApi.finish)}>{busy ? 'Saving…' : 'Finish job'}</button>}
      </div>
    </footer>
  </article>;
}

export function TodayPage({ navigate }) {
  const { data, error, reload } = useLoad(operatorApi.home, 60000);
  if (!data) return error ? <ErrorNote error={error} onRetry={reload}/> : <Loading/>;

  if (!data.profileComplete) return <Empty title="Finish your profile to get jobs.">
    <p>Tell us which machines you can drive and your phone number.</p>
    <button type="button" className="button primary" onClick={() => navigate('/operator/profile')}>Open profile</button>
  </Empty>;

  return <>
    <ErrorNote error={error} onRetry={reload}/>
    <div className="section-title">
      <h1>Today</h1>
      <span className="count-pill">{data.todayJobs.length}</span>
      <p className="app-muted">{new Date(data.today + 'T00:00').toLocaleDateString('en-IN', { weekday: 'long', day: 'numeric', month: 'long' })}</p>
    </div>
    {data.leaveToday.map(l => <div key={l.id} className="alert info" role="status">
      You are on leave {l.wholeDay ? 'all day' : `from ${clock(l.from)} to ${clock(l.to)}`} today.
    </div>)}
    {data.todayJobs.length === 0 ? <Empty title="No jobs today.">New jobs appear here as farmers book machines.</Empty>
      : data.todayJobs.map(j => <JobCard key={j.id} job={j} onChange={reload} navigate={navigate}/>)}

    <div className="section-title spaced">
      <h2>Next 7 days</h2>
      <span className="count-pill">{data.upcoming.length}</span>
    </div>
    {data.upcoming.length === 0 ? <p className="app-muted">Nothing scheduled yet.</p> :
      <ul className="row-list">
        {data.upcoming.map(j => <li key={j.id} className="row-card static">
          {j.photoUrl && <img src={j.photoUrl} alt=""/>}
          <div className="row-main">
            <strong>{dayLabel(j.day)} · {clock(j.startsAt)} – {clock(j.endsAt)}</strong>
            <span>{j.machineId} · {j.type} · {j.task}</span>
            <span className="app-muted small">{j.farmerName}{j.village ? ` · ${j.village}` : ''}{j.farmerPhone ? ` · ${j.farmerPhone}` : ''}</span>
          </div>
          <span className="job-pay small">{rupees(j.payPaise)}</span>
        </li>)}
      </ul>}
  </>;
}
