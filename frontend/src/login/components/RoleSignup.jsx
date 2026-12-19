import { GoogleButton } from './GoogleButton';
import { roles, RoleIcon } from './RolePicker';

export function RoleSignup({ role, profile, name, onNameChange, onBack, onGoogle, onRegister, onSignOut, busy, googleEnabled }) {
  const selected = roles.find(item => item.value === role);
  return <>
    <button type="button" className="back-button" onClick={onBack}>← Choose another role</button>
    <div className="signup-role-heading">
      <span className="role-icon"><RoleIcon name={selected.icon}/></span>
      <span>{selected.description}</span>
    </div>
    <h1>Sign up as {selected.name}</h1>
    <p className="intro">{profile ? 'Complete your Dharti360 profile.' : 'Connect your Google account to get started.'}</p>
    {profile ? <>
      <div className="google-profile">{profile.email}</div>
      <form className="registration-form" onSubmit={onRegister}>
        <label className="field">Full name<input required maxLength={100} autoComplete="name" value={name} onChange={onNameChange}/></label>
        {role === 'FARMER' && <VerificationNote/>}
        <button className="primary-button" disabled={busy}>{busy ? 'Please wait…' : 'Create account'}<span aria-hidden="true">→</span></button>
      </form>
      <div className="form-footer"><button type="button" className="text-button" onClick={onSignOut}>Use another account</button></div>
    </> : <>
      <GoogleButton onClick={onGoogle}/>
      {!googleEnabled && <p className="config-note" role="status">Google sign-in is awaiting configuration.</p>}
      {role === 'FARMER' && <VerificationNote/>}
    </>}
  </>;
}

function VerificationNote() {
  return <div className="verification-note"><strong>Identity verification</strong><p>Government document verification is pending integration. You can create your profile after Google sign-in.</p></div>;
}
