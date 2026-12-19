import { useCallback, useEffect, useState } from 'react';
import { adminApi } from '../api';
import { DataTable, Pager } from '../components/DataTable';
import { useQuery } from '../components/useQuery';
import { ErrorNote, Loading } from '../../shared/Status';

const LIMIT = 50;

/** Every major table, read-only, with a contains-filter on every column. */
export function DataPage() {
  const [tables, setTables] = useState(null);
  const [name, setName] = useState('rental_orders');
  const [filters, setFilters] = useState({});
  const [offset, setOffset] = useState(0);
  const [failure, setFailure] = useState(null);
  useEffect(() => { adminApi.tables().then(setTables, setFailure); }, []);
  const loader = useCallback(params => adminApi.table(name, params), [name]);
  const { data, error } = useQuery(loader, { ...filters, limit: LIMIT, offset });
  if (!tables) return failure ? <ErrorNote error={failure}/> : <Loading/>;
  const info = tables.find(t => t.name === name);
  const groups = [...new Set(tables.map(t => t.group))];

  return <>
    <div className="section-title">
      <h1>All data</h1>
      <p className="app-muted">Pick a table, then type in any column box to filter. Nothing here can be edited.</p>
    </div>
    <div className="admin-data">
      <nav className="admin-tables" aria-label="Tables">
        {groups.map(g => <div key={g}>
          <h3>{g}</h3>
          {tables.filter(t => t.group === g).map(t => <button key={t.name} type="button" aria-current={t.name === name ? 'true' : undefined}
            onClick={() => { setName(t.name); setFilters({}); setOffset(0); }}>{t.label}</button>)}
        </div>)}
      </nav>
      <section className="admin-data-main">
        <h2>{info.label} <span className="app-muted mono small">{info.name}</span></h2>
        <div className="admin-filters compact">
          {info.columns.map(c => <label key={c}>{c.replace(/_/g, ' ')}
            <input value={filters[c] || ''} onChange={e => { setFilters({ ...filters, [c]: e.target.value }); setOffset(0); }}/>
          </label>)}
        </div>
        <ErrorNote error={error}/>
        {!data ? <Loading/> : <>
          <DataTable columns={data.columns} rows={data.rows}/>
          <Pager total={data.total} limit={LIMIT} offset={offset} onPage={setOffset}/>
        </>}
      </section>
    </div>
  </>;
}
