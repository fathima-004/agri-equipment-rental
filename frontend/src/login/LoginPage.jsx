import { useEffect, useState } from 'react';
import { auth } from './api';
import { Brand } from './components/Brand';
import { GoogleButton } from './components/GoogleButton';
import { RolePicker, roles } from './components/RolePicker';
import { AdminPortal } from './components/AdminPortal';
import { RoleSignup } from './components/RoleSignup';

const labels = { FARMER: 'Farmer', SARPANCH: 'Sarpanch', OPERATOR: 'Operator', STAFF: 'Staff', ADMIN: 'Admin' };

function roleFromPath() {
  const slug = location.pathname.match(/^\/signup\/([^/]+)\/?$/)?.[1];
  return roles.find(item => item.value.toLowerCase() === slug)?.value || null;
}

function signupPath(role) {
  return role ? '/signup/' + role.toLowerCase() : '/';
}

export default function LoginPage() {
  const admin = location.pathname.startsWith('/admin');
  const [account, setAccount] = useState(null);
  const [role, setRole] = useState(roleFromPath);
  const [profile, setProfile] = useState(null);
  const [name, setName] = useState('');
  const [googleEnabled, setGoogleEnabled] = useState(false);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    const onPopState = () => { setRole(roleFromPath()); setError(''); };
    window.addEventListener('popstate', onPopState);
    return () => window.removeEventListener('popstate', onPopState);
  }, []);

  useEffect(() => {
    let active = true;
    async function initialize() {
      const result = new URLSearchParams(location.search).get('google');
      try {
        const [options, current] = await Promise.all([
          auth.options(), auth.me().catch(e => {
            if (e.status === 401) return null;
            throw e;
          }),
        ]);
        if (!active) return;
        setGoogleEnabled(options.googleEnabled);
        if (current && (current.role === 'ADMIN') === admin) {
          setAccount(current);
          sessionStorage.removeItem('signupRole');
        } else if (!admin && (!result || result === 'choose-role')) {
          const pending = await auth.googleProfile().catch(error => { if (error.status === 401) return null; throw error; });
          if (!active || !pending) return;
          setProfile(pending);
          setName(pending.name || '');
          const stored = sessionStorage.getItem('signupRole');
          if (roles.some(item => item.value === stored)) {
            setRole(stored);
            history.replaceState({}, '', signupPath(stored));
          }
          sessionStorage.removeItem('signupRole');
        } else if (result) {
          setError(result === 'denied' ? 'This account cannot sign in through this portal. Contact your administrator if you need access.' : 'Google sign-in could not complete. Please try again.');
        }
      } catch { if (active) setError('Could not connect to the authentication server.'); }
      finally {
        if (active) {
          setLoading(false);
          if (result) history.replaceState({}, '', location.pathname);
        }
      }
    }
    initialize();
    return () => { active = false; };
  }, [admin]);

  function beginGoogle(selectedRole = null) {
    setError('');
    if (!googleEnabled) {
      setError('Google sign-in is not configured yet.');
      return;
    }
    if (selectedRole) sessionStorage.setItem('signupRole', selectedRole);
    else sessionStorage.removeItem('signupRole');
    location.assign('/api/login/google?admin=' + admin);
  }

  function chooseRole(value) {
    setRole(value);
    setError('');
    if (value) sessionStorage.setItem('signupRole', value);
    else sessionStorage.removeItem('signupRole');
    history.pushState({}, '', signupPath(value));
  }
  async function register(event) {
    event.preventDefault();
    setBusy(true); setError('');
    try {
      setAccount(await auth.register({ name, role }));
      sessionStorage.removeItem('signupRole');
      setProfile(null);
      setRole(null);
      history.replaceState({}, '', '/');
    } catch (failure) { setError(failure.message); }
    finally { setBusy(false); }
  }

  async function signOut() {
    setBusy(true);
    try {
      await auth.logout();
      setAccount(null); setProfile(null); setRole(null); setName(''); setError('');
      sessionStorage.removeItem('signupRole');
      if (!admin) history.replaceState({}, '', '/');
    } catch (failure) { setError(failure.message); }
    finally { setBusy(false); }
  }

  return <main className="login-layout">
    <Brand admin={admin}/>
    <section className="login-main">
      <header className="login-top">
        <span>{admin ? 'Admin portal' : 'Account access'}</span>
        <a href={admin ? '/' : '/admin/login'}>{admin ? 'Return to sign in' : 'Admin portal'} <span aria-hidden="true">↗</span></a>
      </header>
      <div className="login-card">
        {error && <div role="alert" className="alert">{error}</div>}
        {loading ? <p role="status">Connecting…</p> : account && admin ?
          <AdminPortal account={account} onSignOut={signOut} busy={busy}/> : account ? (
          <div className="signed-in">
            <span className="success-icon" aria-hidden="true">✓</span>
            <h1>Welcome, {account.name}.</h1>
            <p>You are signed in as {labels[account.role]}.</p>
            <div className="account-email">{account.email}</div>
            {account.role === 'FARMER' && <p className="verification-status">Identity verification pending</p>}
            <button className="primary-button" type="button" disabled={busy} onClick={signOut}>Sign out</button>
          </div>
        ) : role && !admin ? (
          <RoleSignup role={role} profile={profile} name={name} onNameChange={event => setName(event.target.value)}
            onBack={() => chooseRole(null)} onGoogle={() => beginGoogle(role)} onRegister={register}
            onSignOut={signOut} busy={busy} googleEnabled={googleEnabled}/>
        ) : profile ? (
          <>
            <h1>Choose your role</h1>
            <p className="intro">How will you use Dharti360?</p>
            <div className="google-profile">{profile.email}</div>
            <RolePicker selected={role} onSelect={chooseRole}/>
            <div className="form-footer"><button type="button" className="text-button" onClick={signOut}>Use another account</button></div>
          </>        ) : (
          <>
            <h1>{admin ? 'Admin sign in' : 'Welcome back'}</h1>
            <p className="intro">{admin ? 'Use your authorized Google account.' : 'Sign in securely with your Google account.'}</p>
            <GoogleButton onClick={() => beginGoogle()}/>
            {!googleEnabled && <p className="config-note">Google sign-in is awaiting configuration.</p>}
            {!admin && <div className="signup-section">
              <div className="section-heading"><strong>New to Dharti360?</strong><span>Sign up as</span></div>
              <RolePicker selected={role} onSelect={chooseRole}/>
            </div>}
          </>
        )}
      </div>
      <footer className="login-footer">© {new Date().getFullYear()} Dharti360</footer>
    </section>
  </main>;
}
