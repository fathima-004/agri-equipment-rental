import { useState } from 'react';
import { sarpanchApi } from '../api';
import { ErrorNote } from '../../shared/Status';

function Search({ onAdded }) {
  const [q, setQ] = useState('');
  const [found, setFound] = useState(null);
  const [error, setError] = useState(null);
  async function find(e) {
    e.preventDefault(); setError(null);
    try { setFound(await sarpanchApi.search(q)); } catch (x) { setError(x); setFound(null); }
  }
  async function add(id) {
    setError(null);
    try { onAdded(await sarpanchApi.addExisting(id)); setFound(f => f.map(r => r.id === id ? { ...r, inGroup: true } : r)); }
    catch (x) { setError(x); }
  }
  return <section className="op-form">
    <h2>Add a registered farmer</h2>
    <p className="app-muted small">Search by name, village, farmer ID (e.g. 1003) or full mobile number.</p>
    <form className="sp-search" onSubmit={find}>
      <input value={q} onChange={e => setQ(e.target.value)} placeholder="e.g. Ramesh, Rampur, 1003 or 9000000003" aria-label="Search farmers"/>
      <button className="button primary">Search</button>
    </form>
    <ErrorNote error={error}/>
    {found && (found.length === 0
      ? <p className="app-muted">No registered farmer matches. Add them as a new farmer below.</p>
      : <ul className="row-list">{found.map(f => <li key={f.id} className="row-card static">
          <div className="row-main"><strong>{f.name}</strong><span className="app-muted small">ID {f.id} · {f.village} · {f.phone}</span></div>
          {f.inGroup ? <span className="tag good">In your group</span>
            : <button type="button" className="button secondary" onClick={() => add(f.id)}>Add to group</button>}
        </li>)}</ul>)}
  </section>;
}

const blank = { name: '', nameHi: '', phone: '', village: '' };

function NewFarmer({ village, onAdded }) {
  const [f, setF] = useState({ ...blank, village: village || '' });
  const [error, setError] = useState(null);
  const [done, setDone] = useState('');
  const [busy, setBusy] = useState(false);
  const set = k => e => setF({ ...f, [k]: e.target.value });
  async function save(e) {
    e.preventDefault(); setBusy(true); setError(null); setDone('');
    try {
      const members = await sarpanchApi.addNew(f);
      onAdded(members);
      const added = members[members.length - 1];
      setDone(`${added.name} added with farmer ID ${added.id}. They can also call Dharti with this ID.`);
      setF({ ...blank, village: village || '' });
    } catch (x) { setError(x); } finally { setBusy(false); }
  }
  return <form className="op-form" onSubmit={save}>
    <h2>Add a new farmer</h2>
    <p className="app-muted small">For farmers not registered yet. If the mobile number is already on file, you'll be told who it belongs to instead, so no farmer is entered twice.</p>
    <div className="admin-grid sp-grid">
      <label>Full name<input value={f.name} onChange={set('name')} required minLength={2} maxLength={100}/></label>
      <label>Name in Hindi <span className="app-muted">(optional)</span><input value={f.nameHi} onChange={set('nameHi')} maxLength={100}/></label>
      <label>Mobile number<input value={f.phone} onChange={set('phone')} required inputMode="tel" pattern="(\+91)?[6-9][0-9 -]{9,11}" placeholder="10 digits"/></label>
      <label>Village<input value={f.village} onChange={set('village')} required minLength={2} maxLength={60}/></label>
    </div>
    <ErrorNote error={error}/>
    {done && <p className="check-ok" role="status">{done}</p>}
    <button className="button primary" disabled={busy}>{busy ? 'Adding…' : 'Add farmer'}</button>
  </form>;
}

export function GroupPage({ home, setMembers, navigate }) {
  const [error, setError] = useState(null);
  async function remove(id) {
    setError(null);
    try { setMembers(await sarpanchApi.remove(id)); } catch (x) { setError(x); }
  }
  const members = home.members;
  return <>
    <div className="section-title">
      <h1>My group</h1>
      <p className="app-muted">The farmers you book machines for. {home.groupRate.discountPercent > 0 &&
        `Book ${home.groupRate.minMachines} or more machines together and every machine gets ${home.groupRate.discountPercent}% off.`}</p>
    </div>
    {!home.profileComplete && <p className="notice">Complete your profile before booking.</p>}
    {members.length === 0 ? <p className="admin-empty app-muted">No farmers yet. Search for registered farmers or add new ones below.</p>
      : <>
        <ul className="row-list">{members.map(m => <li key={m.id} className="row-card static">
          <div className="row-main">
            <strong>{m.name}{m.nameHi && m.nameHi !== m.name && <span className="app-muted"> · {m.nameHi}</span>}</strong>
            <span className="app-muted small">ID {m.id} · {m.village} · {m.phone}{m.appUser ? ' · uses the app' : ''}{m.addedByMe ? ' · added by you' : ''}</span>
          </div>
          <button type="button" className="text-button" onClick={() => remove(m.id)}>Remove</button>
        </li>)}</ul>
        <button type="button" className="button primary sp-cta" onClick={() => navigate('/sarpanch/book')}>Book machines for {members.length} farmer{members.length === 1 ? '' : 's'}</button>
      </>}
    <ErrorNote error={error}/>
    <Search onAdded={setMembers}/>
    <NewFarmer village={home.village} onAdded={setMembers}/>
  </>;
}
