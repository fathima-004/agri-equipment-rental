export function Loading({ label = 'Loading…' }) {
  return <p className="staff-muted" role="status">{label}</p>;
}

export function ErrorNote({ error, onRetry }) {
  if (!error) return null;
  return <div className="alert" role="alert">
    {error.message || String(error)}
    {onRetry && <button type="button" className="text-button" onClick={onRetry}>Try again</button>}
  </div>;
}

export function Empty({ title, children }) {
  return <div className="staff-empty"><strong>{title}</strong>{children && <p>{children}</p>}</div>;
}
