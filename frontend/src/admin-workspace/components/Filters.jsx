/** fields: [{ key, label, type: 'text' | 'select' | 'date', options: [[value, label]] }] */
export function Filters({ fields, value, onChange }) {
  const set = (key, v) => onChange({ ...value, [key]: v });
  const active = Object.values(value).some(v => v);
  return <form className="admin-filters" onSubmit={e => e.preventDefault()}>
    {fields.map(f => <label key={f.key}>{f.label}
      {f.type === 'select'
        ? <select value={value[f.key] || ''} onChange={e => set(f.key, e.target.value)}>
            <option value="">All</option>
            {f.options.map(([v, l]) => <option key={v} value={v}>{l}</option>)}
          </select>
        : <input type={f.type === 'date' ? 'date' : 'text'} value={value[f.key] || ''} placeholder={f.placeholder}
            onChange={e => set(f.key, e.target.value)}/>}
    </label>)}
    {active && <button type="button" className="text-button" onClick={() => onChange({})}>Clear filters</button>}
  </form>;
}
