import { useState } from 'react';
import { auth } from '../api';

const initial = { name: '', email: '', role: 'STAFF' };

export function AdminPortal({ account, onSignOut, busy }) {
  const [form, setForm] = useState(initial);
  const [saving, setSaving] = useState(false);
  const [message, setMessage] = useState('');
  const [error, setError] = useState('');
  const update = key => event => setForm(old => ({ ...old, [key]: event.target.value }));

  async function provision(event) {
    event.preventDefault();
    setSaving(true); setError(''); setMessage('');
    try {
      const created = await auth.provision(form);
      setMessage(created.name + ' was invited as ' + created.role.toLowerCase() + '.');
      setForm(initial);
    } catch (failure) { setError(failure.message); }
    finally { setSaving(false); }
  }

  return <>
    <h1>Admin portal</h1>
    <p className="intro">Signed in as {account.name}.</p>
    <h2 className="admin-heading">Invite a staff or admin account</h2>
    {message && <p className="notice" role="status">{message}</p>}
    {error && <p className="alert" role="alert">{error}</p>}
    <form onSubmit={provision}>
      <label className="field">Full name<input required value={form.name} onChange={update('name')}/></label>
      <label className="field">Email address<input type="email" required value={form.email} onChange={update('email')}/></label>
      <label className="field">Role<select value={form.role} onChange={update('role')}><option value="STAFF">Staff</option><option value="ADMIN">Admin</option></select></label>
      <small>Invite using a Gmail or Google Workspace email.</small>
      <button className="primary-button" disabled={saving}>Create invitation</button>
    </form>
    <div className="form-footer"><button className="text-button" type="button" disabled={busy} onClick={onSignOut}>Sign out</button></div>
  </>;
}
