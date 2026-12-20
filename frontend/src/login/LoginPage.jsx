import { useEffect, useState } from 'react';
import { auth } from './api';
import { Brand } from './components/Brand';
import { GoogleButton } from './components/GoogleButton';
import { RolePicker, roles } from './components/RolePicker';
import { AdminPortal } from './components/AdminPortal';
import { RoleSignup } from './components/RoleSignup';
import { RoleHome } from '../views/RoleHome';
import { StaffApp } from '../staff/StaffApp';
import { FarmerApp } from '../farmer-portal/FarmerApp';
import { OperatorApp } from '../operator-portal/OperatorApp';
import { AdminApp } from '../admin-workspace/AdminApp';
import { SarpanchApp } from '../sarpanch-portal/SarpanchApp';
import { readFarmerFields } from '../farmer/components/FarmerFields';
import { readSarpanchFields } from '../sarpanch/SarpanchFields';
import { readOperatorFields } from '../operator/OperatorFields';

const protectedHomes = new Set(['/farmer', '/sarpanch', '/operator', '/staff', '/admin']);

// Role workspaces have sub-pages (e.g. /staff/bookings, /admin/orders). /admin/login stays the admin sign-in page.
function underHome(home) {
  return location.pathname === home || (location.pathname.startsWith(home + '/') && location.pathname !== '/admin/login');
}

const GOOGLE_ERRORS = {
  unregistered: 'This Google account is not registered with Dharti360. To create an account, choose Farmer, Sarpanch or Operator under "New to Dharti360?".',
  suspended: 'This account has been suspended. Contact the Dharti office.',
  denied: 'This account cannot sign in through this portal. Contact your administrator if you need access.',
};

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
        if (current) {
          sessionStorage.removeItem('signupRole');
          if (!underHome(current.homePath)) {
            location.replace(current.homePath);
            return;
          }
          setAccount(current);
        } else if ([...protectedHomes].some(underHome)) {
          location.replace(admin ? '/admin/login' : '/');
          return;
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
          setError(GOOGLE_ERRORS[result] || 'Google sign-in could not complete. Please try again.');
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
    // A brand-new Google account may only continue from a sign-up button, never from "Sign in".
    location.assign('/api/login/google?admin=' + admin + '&intent=' + (selectedRole ? 'signup' : 'login'));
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
      const farmerProfile = role === 'FARMER' ? readFarmerFields(event.currentTarget) : null;
      const sarpanchProfile = role === 'SARPANCH' ? readSarpanchFields(event.currentTarget) : null;
      const operatorProfile = role === 'OPERATOR' ? readOperatorFields(event.currentTarget) : null;
      const registered = await auth.register({ name, role, farmerProfile, sarpanchProfile, operatorProfile });
      sessionStorage.removeItem('signupRole');
      location.replace(registered.homePath);
    } catch (failure) { setError(failure.message); }
    finally { setBusy(false); }
  }

  async function signOut() {
    setBusy(true);
    try {
      await auth.logout();
      setAccount(null); setProfile(null); setRole(null); setName(''); setError('');
      sessionStorage.removeItem('signupRole');
      location.replace(admin ? '/admin/login' : '/');
    } catch (failure) { setError(failure.message); }
    finally { setBusy(false); }
  }

  if (account && account.role === 'FARMER') {
    return <FarmerApp account={account} onSignOut={signOut} busy={busy}/>;
  }

  if (account && account.role === 'ADMIN') {
    return <AdminApp account={account} onSignOut={signOut} busy={busy}/>;
  }

  if (account && account.role === 'SARPANCH') {
    return <SarpanchApp account={account} onSignOut={signOut} busy={busy}/>;
  }

  if (account && account.role === 'OPERATOR') {
    return <OperatorApp account={account} onSignOut={signOut} busy={busy}/>;
  }

  if (account && account.role === 'STAFF') {
    return <StaffApp account={account} onSignOut={signOut} busy={busy}/>;
  }

  if (account && account.role !== 'ADMIN') {
    return <RoleHome account={account} onSignOut={signOut} busy={busy} error={error}/>;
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
          <AdminPortal account={account} onSignOut={signOut} busy={busy}/> : role && !admin ? (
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
            <h1>{admin ? 'Owner / admin sign in' : 'Sign in to Dharti360'}</h1>
            <p className="intro">{admin ? 'Use the Google account the owner set up as admin.' : 'Pick who you are. Everyone signs in with Google.'}</p>
            {admin ? <GoogleButton onClick={() => beginGoogle()}/> : <div className="signin-grid">
              <button type="button" className="signin-tile" onClick={() => beginGoogle()}>
                <span className="signin-emoji" aria-hidden="true">🌾</span><strong>Farmer, sarpanch or operator</strong>
                <small>Already signed up? Sign in here.</small></button>
              <button type="button" className="signin-tile staff" onClick={() => beginGoogle()}>
                <span className="signin-emoji" aria-hidden="true">🏢</span><strong>Office staff</strong>
                <small>Sign in only. The admin adds you; use the Gmail they added.</small></button>
              <a className="signin-tile admin" href="/admin/login">
                <span className="signin-emoji" aria-hidden="true">📊</span><strong>Owner / admin</strong>
                <small>Reports, prices, people.</small></a>
            </div>}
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
