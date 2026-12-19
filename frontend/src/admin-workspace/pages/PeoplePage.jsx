import { useState } from 'react';
import { adminApi } from '../api';
import { Filters } from '../components/Filters';
import { useQuery } from '../components/useQuery';
import { when } from '../../shared/format';
import { ErrorNote, Loading } from '../../shared/Status';

/** Two-step button instead of a browser confirm dialog. */
function Confirm({ label, confirmLabel, onConfirm, danger }) {
  const [armed, setArmed] = useState(false);
  if (!armed) return <button type="button" className="text-button" onClick={() => setArmed(true)}>{label}</button>;
  return <span className="admin-confirm">
    <button type="button" className={'button ' + (danger ? 'danger' : 'primary')} onClick={() => { setArmed(false); onConfirm(); }}>{confirmLabel}</button>
    <button type="button" className="text-button" onClick={() => setArmed(false)}>Keep</button>
  </span>;
}

function BanForm({ user, onDone, onCancel }) {
  const [reason, setReason] = useState('');
  const [error, setError] = useState(null);
  async function save(e) {
    e.preventDefault(); setError(null);
    try { await adminApi.ban(user.id, reason); onDone(); } catch (x) { setError(x); }
  }
  return <form className="admin-inline" onSubmit={save}>
    <label>Reason<input value={reason} onChange={e => setReason(e.target.value)} required minLength={3} maxLength={200} placeholder="e.g. Repeated fake bookings"/></label>
    <button className="button danger">Suspend {user.name}</button>
    <button type="button" className="text-button" onClick={onCancel}>Cancel</button>
    <ErrorNote error={error}/>
  </form>;
}

export function PeoplePage() {
  const [filters, setFilters] = useState({});
  const [tick, setTick] = useState(0);
  const [banning, setBanning] = useState(null);
  const [failure, setFailure] = useState(null);
  const [invite, setInvite] = useState({ name: '', email: '', role: 'STAFF' });
  const [sent, setSent] = useState('');
  const { data, error } = useQuery(adminApi.users, { ...filters, tick });
  const refresh = () => setTick(t => t + 1);

  async function act(run) {
    setFailure(null);
    try { await run(); refresh(); } catch (x) { setFailure(x); }
  }

  async function sendInvite(e) {
    e.preventDefault(); setFailure(null); setSent('');
    try {
      const created = await adminApi.invite(invite);
      setSent(`${created.name} can now sign in with ${created.email} as ${created.role.toLowerCase()}.`);
      setInvite({ name: '', email: '', role: 'STAFF' }); refresh();
    } catch (x) { setFailure(x); }
  }

  const fields = [
    { key: 'q', label: 'Search', type: 'text', placeholder: 'Name, email, phone, village' },
    { key: 'role', label: 'Role', type: 'select', options: [['FARMER', 'Farmer'], ['OPERATOR', 'Operator'], ['SARPANCH', 'Sarpanch'], ['STAFF', 'Staff'], ['ADMIN', 'Admin']] },
    { key: 'status', label: 'Status', type: 'select', options: [['ACTIVE', 'Active'], ['BANNED', 'Suspended']] },
  ];

  return <>
    <div className="section-title">
      <h1>People</h1>
      <p className="app-muted">Add or remove staff and admins. Suspend anyone who misuses the service. You can't remove or suspend yourself.</p>
    </div>
    <form className="op-form admin-invite" onSubmit={sendInvite}>
      <h2>Add staff or admin</h2>
      <div className="admin-grid">
        <label>Full name<input value={invite.name} onChange={e => setInvite({ ...invite, name: e.target.value })} required maxLength={100}/></label>
        <label>Google email<input type="email" value={invite.email} onChange={e => setInvite({ ...invite, email: e.target.value })} required/></label>
        <label>Role<select value={invite.role} onChange={e => setInvite({ ...invite, role: e.target.value })}><option value="STAFF">Staff</option><option value="ADMIN">Admin</option></select></label>
      </div>
      {sent && <p className="check-ok" role="status">{sent}</p>}
      <button className="button primary">Add</button>
    </form>
    <ErrorNote error={failure}/>
    <Filters fields={fields} value={filters} onChange={setFilters}/>
    <ErrorNote error={error}/>
    {!data ? <Loading/> : <>
      <div className="table-wrap"><table className="data-table">
        <thead><tr><th>Name</th><th>Email</th><th>Role</th><th>Phone · village</th><th>Status</th><th></th></tr></thead>
        <tbody>{data.users.map(u => <tr key={u.id}>
          <td><strong>{u.name}</strong>{u.you && <span className="app-muted"> (you)</span>}</td>
          <td>{u.email}</td>
          <td>{u.role.toLowerCase()}</td>
          <td>{[u.phone, u.village].filter(Boolean).join(' · ') || <span className="app-muted">—</span>}</td>
          <td>{u.status === 'BANNED'
            ? <span className="tag bad" title={u.banReason}>Suspended {when(u.bannedAt)}</span>
            : <span className="tag good">Active</span>}
            {u.banReason && <div className="app-muted small">{u.banReason}</div>}</td>
          <td className="admin-actions">{!u.you && <>
            {banning === u.id ? <BanForm user={u} onDone={() => { setBanning(null); refresh(); }} onCancel={() => setBanning(null)}/>
              : u.status === 'BANNED'
                ? <Confirm label="Lift suspension" confirmLabel="Lift" onConfirm={() => act(() => adminApi.unban(u.id))}/>
                : <button type="button" className="text-button" onClick={() => setBanning(u.id)}>Suspend</button>}
            {['STAFF', 'ADMIN'].includes(u.role) && <Confirm label="Remove" confirmLabel={`Remove ${u.role.toLowerCase()}`} danger
              onConfirm={() => act(() => adminApi.remove(u.id))}/>}
          </>}</td>
        </tr>)}</tbody>
      </table></div>
      {data.invitations.length > 0 && <>
        <h2>Waiting to sign in for the first time</h2>
        <ul className="row-list">{data.invitations.map(i => <li key={i.email} className="row-card static">
          <div className="row-main"><strong>{i.name}</strong><span className="app-muted small">{i.email} · {i.role.toLowerCase()}</span></div>
          <Confirm label="Withdraw" confirmLabel="Withdraw invite" danger onConfirm={() => act(() => adminApi.revoke(i.email))}/>
        </li>)}</ul>
      </>}
    </>}
  </>;
}
