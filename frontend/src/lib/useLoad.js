import { useCallback, useEffect, useState } from 'react';

/**
 * Loads data for a page. Returns { data, error, loading, reload, setData }. A newer load always wins, so quickly
 * switching pages never shows the previous page's answer.
 */
export function useLoad(load, deps) {
  const [state, setState] = useState({ data: null, error: null, loading: true });
  // eslint-disable-next-line react-hooks/exhaustive-deps
  const run = useCallback(load, deps);

  const reload = useCallback(() => {
    let current = true;
    setState((s) => ({ ...s, error: null, loading: true }));
    run()
      .then((data) => current && setState({ data, error: null, loading: false }))
      .catch((error) => current && setState((s) => ({ ...s, error, loading: false })));
    return () => {
      current = false;
    };
  }, [run]);

  useEffect(() => reload(), [reload]);

  const setData = useCallback((update) => {
    setState((s) => ({ ...s, data: typeof update === 'function' ? update(s.data) : update }));
  }, []);

  return { ...state, reload, setData };
}
