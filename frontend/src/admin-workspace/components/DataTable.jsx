import { rupees, when } from '../../shared/format';

const label = key => key.replace(/_paise$/, '').replace(/_/g, ' ');

export function cell(key, value) {
  if (value === null || value === undefined || value === '') return <span className="app-muted">—</span>;
  if (typeof value === 'boolean') return value ? 'Yes' : 'No';
  if (key.endsWith('_paise') || key === 'paise') return rupees(value);
  if (key.endsWith('_at')) return when(value);
  if (typeof value === 'object') return JSON.stringify(value);
  return String(value);
}

/** Read-only grid. Money columns (…_paise) show in rupees, timestamps (…_at) in local time. */
export function DataTable({ columns, rows, emptyText = 'Nothing matches these filters.' }) {
  if (!rows.length) return <p className="app-muted admin-empty">{emptyText}</p>;
  return <div className="table-wrap"><table className="data-table">
    <thead><tr>{columns.map(c => <th key={c} className={c.endsWith('_paise') ? 'num' : undefined}>{label(c)}</th>)}</tr></thead>
    <tbody>{rows.map((r, i) => <tr key={i}>
      {columns.map(c => <td key={c} className={c.endsWith('_paise') ? 'num' : undefined}>{cell(c, r[c])}</td>)}
    </tr>)}</tbody>
  </table></div>;
}

export function Pager({ total, limit, offset, onPage }) {
  if (total <= limit) return <p className="app-muted small">{total} row{total === 1 ? '' : 's'}</p>;
  return <div className="admin-pager">
    <span className="app-muted small">{offset + 1}–{Math.min(total, offset + limit)} of {total}</span>
    <button type="button" className="button secondary" disabled={offset === 0} onClick={() => onPage(Math.max(0, offset - limit))}>Previous</button>
    <button type="button" className="button secondary" disabled={offset + limit >= total} onClick={() => onPage(offset + limit)}>Next</button>
  </div>;
}
