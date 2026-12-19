import './role-home.css';
import { FarmerProfile } from '../farmer/FarmerProfile';
import { RoleProfileCard } from '../profile/RoleProfileCard';

const copy = {
  FARMER: { title: 'Farmer workspace', description: 'Manage your equipment rental activity here.' },
  SARPANCH: { title: 'Sarpanch workspace', description: 'Coordinate equipment requirements for your village here.' },
  OPERATOR: { title: 'Operator workspace', description: 'View your assigned equipment jobs here.' },
  STAFF: { title: 'Staff workspace', description: 'Manage rental operations here.' },
};

export function RoleHome({ account, onSignOut, busy, error }) {
  const workspace = copy[account.role];
  return <main className="role-home">
    <header className="workspace-top">
      <a href={account.homePath} className="workspace-brand">Dharti<span>360</span></a>
      <button type="button" className="workspace-signout" onClick={onSignOut} disabled={busy}>Sign out</button>
    </header>
    <section className="workspace-content">
      <span className="workspace-role">{workspace.title}</span>
      <h1>Welcome, {account.name}.</h1>
      <p>{workspace.description}</p>
      {error && <div className="alert" role="alert">{error}</div>}
      <article className="workspace-account">
        <h2>Your account</h2>
        <dl>
          <div><dt>Google email</dt><dd>{account.email}</dd></div>
          <div><dt>Role</dt><dd>{workspace.title.replace(' workspace', '')}</dd></div>
        </dl>
      </article>
      {account.role === 'FARMER' && <FarmerProfile/>}
      {['SARPANCH', 'OPERATOR'].includes(account.role) && <RoleProfileCard role={account.role}/>}
      <p className="workspace-note">Your role-specific features will appear here as they are developed.</p>
    </section>
  </main>;
}
