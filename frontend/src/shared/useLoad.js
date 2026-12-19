import { useCallback, useEffect, useState } from 'react';

/** Loads data on mount, again on reload(), and every refreshMs if given. */
export function useLoad(loader, refreshMs = 0) {
  const [data, setData] = useState(null);
  const [error, setError] = useState(null);
  const reload = useCallback(() => loader().then(result => { setData(result); setError(null); }, setError), [loader]);
  useEffect(() => {
    reload();
    if (!refreshMs) return undefined;
    const timer = setInterval(reload, refreshMs);
    return () => clearInterval(timer);
  }, [reload, refreshMs]);
  return { data, error, reload };
}
