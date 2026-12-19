import { useEffect, useState } from 'react';
import { auth } from './api';
import { Brand } from './components/Brand';
import { GoogleButton } from './components/GoogleButton';
import { RolePicker, roles } from './components/RolePicker';
import { PasswordField } from './components/PasswordField';
import { AdminPortal } from './components/AdminPortal';

const blank = { name: '', email: '', password: '' };
const labels = { FARMER: 'Farmer', SARPANCH: 'Sarpanch', OPERATOR: 'Operator', STAFF: 'Staff', ADMIN: 'Admin' };

export default function LoginPage() {
  const admin = location.pathname.startsWith('/admin');
  const [account, setAccount] = useState(null);
  const [mode, setMode] = useState('login');
  const [role, setRole] = useState(null);
  const [fields, setFields] = useState(blank);
  const [google, setGoogle] = useState(false);
  const [googleEnabled, setGoogleEnabled] = useState(false);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [loading, setLoading] = useState(true);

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
        if (current && (current.role === 'ADMIN') === admin) setAccount(current);
        else if (result === 'choose-role') {
          const profile = await auth.googleProfile();
          if (!active) return;
          setGoogle(true);
          setFields({ ...blank, name: profile.name || '', email: profile.email });
          setMode('choose');
        } else if (result) {
          setError(result === 'exists' ? 'This email already has an account. Sign in with your password.' : 'Google sign-in could not complete. Please try again.');
        }
      } catch {
        if (active) setError('Could not connect to the authentication server.');
      } finally {
        if (active) { setLoading(false); if (result) history.replaceState({}, '', location.pathname); }
      }
    }
    initialize();
    return () => { active = false; };
  }, [admin]);

  const update = field => event => setFields(previous => ({ ...previous, [field]: event.target.value }));
  const reset = () => {
    setMode('login'); setRole(null); setGoogle(false); setFields(blank); setError('');
  };
  const chooseRole = value => {
    setRole(value); setMode('register'); setError('');
  };
  async function submit(event) {
    event.preventDefault();
    setError(''); setBusy(true);
    try {
      const result = mode === 'register'
        ? await auth.register({ ...fields, role, google })
        : await auth.login({ email: fields.email, password: fields.password, adminPortal: admin });
      setAccount(result);
      setFields(blank);
    } catch (failure) {
      setError(failure.message || 'Something went wrong.');
    } finally { setBusy(false); }
  }

  async function signOut() {
    setBusy(true);
    try { await auth.logout(); setAccount(null); reset(); }
    catch (failure) { setError(failure.message); }
    finally { setBusy(false); }
  }

  const roleName = roles.find(item => item.value === role)?.name;
  return <main className="login-layout">
    <Brand admin={admin}/>
    <section className="login-main">
      <header className="login-top">
        <span>{admin ? 'Admin portal' : 'Account access'}</span>
        <a href={admin ? '/' : '/admin/login'}>{admin ? 'Return to sign in' : 'Admin portal'} <span aria-hidden="true">↗</span></a>
      </header>
      <div className="login-card">
        {error && <div role="alert" className="alert">{error}</div>}
        {loading ? <p role="status">Connecting…</p> : account && admin ? <AdminPortal account={account} onSignOut={signOut} busy={busy}/> : account ? (
          <div className="signed-in">
            <span className="success-icon" aria-hidden="true">✓</span>
            <h1>Welcome, {account.name}.</h1>
            <p>You are signed in as {labels[account.role]}.</p>
            <div className="account-email">{account.email}</div>
            <button className="primary-button" type="button" disabled={busy} onClick={signOut}>Sign out</button>
          </div>
        ) : mode === 'choose' ? (
          <>
            <button type="button" className="back-button" onClick={reset}>← Back to sign in</button>
            <h1>Choose your role</h1>
            <p className="intro">How will you use Dharti360?</p>
            {google && <p className="google-profile">Continue as {fields.email}</p>}
            <RolePicker selected={role} onSelect={chooseRole}/>
          </>
        ) : (
          <>
            {mode === 'register' && <button type="button" className="back-button" onClick={() => {setMode('choose');setError('');}}>← Choose another role</button>}
            <h1>{mode === 'register' ? 'Create your account' : admin ? 'Admin sign in' : 'Welcome back'}</h1>
            <p className="intro">{mode === 'register' ? 'Register as a ' + roleName.toLowerCase() : 'Sign in to access your Dharti360 account.'}</p>
            {mode === 'login' && !admin && <>
              <GoogleButton enabled={googleEnabled} onUnavailable={() => setError('Google sign-in is not configured yet. You can sign in with email and password.')}/>
              <div className="divider"><span>or use email</span></div>
            </>}
            <form onSubmit={submit}>
              {mode === 'register' && <label className="field">Full name<input required maxLength={100} autoComplete="name" placeholder="Enter your full name" value={fields.name} onChange={update('name')}/></label>}
              <label className="field">Email address<input readOnly={google} required type="email" maxLength={254} autoComplete="email" placeholder="you@example.com" value={fields.email} onChange={update('email')}/></label>
              {!google && <PasswordField value={fields.password} onChange={update('password')} register={mode === 'register'}/>}
              <button className="primary-button" disabled={busy} type="submit">{busy ? 'Please wait…' : mode === 'register' ? 'Create account' : 'Sign in'}<span aria-hidden="true">→</span></button>
            </form>
            {!admin && mode === 'login' && <div className="signup-section">
              <div className="section-heading"><strong>New to Dharti360?</strong><span>Create an account as</span></div>
              <RolePicker selected={role} onSelect={chooseRole}/>
            </div>}
            {mode === 'register' && <div className="form-footer">Already registered? <button className="text-button" onClick={reset}>Sign in</button></div>}
          </>
        )}
      </div>
      <footer className="login-footer">© {new Date().getFullYear()} Dharti360</footer>
    </section>
  </main>;
}
