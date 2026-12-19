import { adminApi } from '../api';
import { useLoad } from '../../shared/useLoad';
import { DataTable } from '../components/DataTable';
import { ErrorNote, Loading } from '../../shared/Status';

export function LogPage() {
  const { data, error, reload } = useLoad(adminApi.log);
  if (!data) return error ? <ErrorNote error={error} onRetry={reload}/> : <Loading/>;
  const rows = data.map(a => ({ happened_at: a.happenedAt, admin: a.actorName, action: a.action, target: a.target,
    before: a.beforeValue, after: a.afterValue, note: a.note }));
  return <>
    <div className="section-title"><h1>Admin log</h1><p className="app-muted">Every admin change, newest first. It can't be edited or deleted.</p></div>
    <DataTable columns={['happened_at', 'admin', 'action', 'target', 'before', 'after', 'note']} rows={rows} emptyText="No admin changes yet."/>
  </>;
}
