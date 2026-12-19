import { GoogleButton } from './GoogleButton';
import { roles, RoleIcon } from './RolePicker';
import { FarmerFields } from '../../farmer/components/FarmerFields';
import '../../farmer/farmer-profile.css';
import { SarpanchFields } from '../../sarpanch/SarpanchFields';
import { OperatorFields } from '../../operator/OperatorFields';
import '../../profile/role-profile.css';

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
        {role === 'FARMER' && <FarmerFields/>}
        {role === 'SARPANCH' && <SarpanchFields/>}
        {role === 'OPERATOR' && <OperatorFields/>}
        <button className="primary-button" disabled={busy}>{busy ? 'Please wait…' : 'Create account'}<span aria-hidden="true">→</span></button>
      </form>
      <div className="form-footer"><button type="button" className="text-button" onClick={onSignOut}>Use another account</button></div>
    </> : <>
      <GoogleButton onClick={onGoogle}/>
      {!googleEnabled && <p className="config-note" role="status">Google sign-in is awaiting configuration.</p>}
    </>}
  </>;
}
