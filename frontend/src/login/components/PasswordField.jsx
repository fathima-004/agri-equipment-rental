import { useState } from 'react';

function Eye({ visible }) {
  return <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.7" aria-hidden="true"><path d="M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12Z"/><circle cx="12" cy="12" r="3"/>{visible && <path d="m3 3 18 18"/>}</svg>;
}

export function PasswordField({ value, onChange, register }) {
  const [visible, setVisible] = useState(false);
  return <label className="field">
    Password
    <span className="password-wrap">
      <input required type={visible ? 'text' : 'password'} autoComplete={register ? 'new-password' : 'current-password'}
        minLength={register ? 8 : undefined} value={value} onChange={onChange}
        placeholder={register ? 'At least 8 characters' : 'Enter your password'}/>
      <button className="eye-button" aria-label={visible ? 'Hide password' : 'Show password'} type="button"
        onClick={() => setVisible(!visible)}><Eye visible={visible}/></button>
    </span>
  </label>;
}
