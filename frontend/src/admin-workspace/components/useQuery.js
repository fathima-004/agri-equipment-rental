import { useEffect, useState } from 'react';

/** Re-runs loader(params) whenever params change (debounced while typing). */
export function useQuery(loader, params) {
  const [state, setState] = useState({ data: null, error: null, loading: true });
  const key = JSON.stringify(params);
  useEffect(() => {
    let live = true;
    setState(s => ({ ...s, loading: true }));
    const timer = setTimeout(() => loader(JSON.parse(key))
      .then(data => live && setState({ data, error: null, loading: false }),
        error => live && setState(s => ({ ...s, error, loading: false }))), 250);
    return () => { live = false; clearTimeout(timer); };
  }, [key, loader]);
  return state;
}
