export function GoogleButton({ enabled, onUnavailable }) {
  return <button type="button" className="google-button" onClick={() => enabled ? location.assign('/oauth2/authorization/google') : onUnavailable()}>
    <svg width="20" height="20" viewBox="0 0 48 48" aria-hidden="true">
      <path fill="#4285F4" d="M43.6 24.5c0-1.4-.1-2.8-.4-4.2H24v8h11a9.4 9.4 0 0 1-4.1 6.2v5.2h6.7c3.9-3.6 6-8.9 6-15.2Z"/>
      <path fill="#34A853" d="M24 44c5.5 0 10.1-1.8 13.5-4.9l-6.7-5.2c-1.9 1.3-4.2 2-6.8 2-5.3 0-9.8-3.6-11.4-8.4H5.7v5.3A20 20 0 0 0 24 44Z"/>
      <path fill="#FBBC05" d="M12.6 27.5a12 12 0 0 1 0-7.1v-5.3H5.7a20 20 0 0 0 0 17.7l6.9-5.3Z"/>
      <path fill="#EA4335" d="M24 12c3 0 5.7 1 7.9 3.1l5.8-5.8A19.3 19.3 0 0 0 24 4 20 20 0 0 0 5.7 15.1l6.9 5.3C14.2 15.6 18.7 12 24 12Z"/>
    </svg>
    Continue with Google
  </button>;
}
