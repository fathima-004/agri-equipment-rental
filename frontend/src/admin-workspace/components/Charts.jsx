import { useState } from 'react';
import { rupees } from '../../shared/format';

const C1 = '#257de0', C2 = '#f47230';
const short = p => { const r = Math.abs(p) / 100; return (p < 0 ? '−' : '') + '₹' + (r >= 100000 ? (r / 100000).toFixed(1) + 'L' : r >= 1000 ? Math.round(r / 1000) + 'k' : Math.round(r)); };

/** Income against running cost (diesel + repairs + wages), month by month. One axis, two series, hover for numbers. */
export function MonthChart({ months }) {
  const [hover, setHover] = useState(null);
  if (!months.length) return null;
  const rows = months.map(m => ({ label: new Date(m.month + '-01').toLocaleString('en-IN', { month: 'short' }), income: m.income_paise,
    cost: m.diesel_paise + m.repairs_paise + m.wages_paise, profit: m.profit_paise }));
  const max = Math.max(1, ...rows.flatMap(r => [r.income, r.cost]));
  const W = 640, H = 220, pad = { l: 44, b: 26, t: 10 }, plotH = H - pad.b - pad.t, slot = (W - pad.l) / rows.length, bw = Math.min(22, slot / 3);
  const y = v => pad.t + plotH - v / max * plotH;
  const ticks = [0, .5, 1].map(f => f * max);
  return <figure className="chart">
    <div className="chart-legend"><span><i style={{ background: C1 }}/>Income</span><span><i style={{ background: C2 }}/>Running cost (diesel, repairs, wages)</span></div>
    <div className="chart-wrap">
      <svg viewBox={`0 0 ${W} ${H}`} role="img" aria-label="Income and running cost by month">
        {ticks.map(t => <g key={t}><line x1={pad.l} x2={W} y1={y(t)} y2={y(t)} className="grid"/><text x={pad.l - 6} y={y(t) + 4} className="tick" textAnchor="end">{short(t)}</text></g>)}
        {rows.map((r, i) => { const x = pad.l + i * slot + slot / 2; return <g key={r.label} onMouseEnter={() => setHover(i)} onMouseLeave={() => setHover(null)}>
          <rect x={pad.l + i * slot} y={pad.t} width={slot} height={plotH} fill="transparent"/>
          <path d={bar(x - bw - 1, y(r.income), bw, pad.t + plotH)} fill={C1}/>
          <path d={bar(x + 1, y(r.cost), bw, pad.t + plotH)} fill={C2}/>
          <text x={x} y={H - 8} className="tick" textAnchor="middle">{r.label}</text></g>; })}
      </svg>
      {hover !== null && <div className="chart-tip" style={{ left: `${(pad.l + hover * slot + slot / 2) / W * 100}%` }}>
        <strong>{rows[hover].label}</strong><span>Income {rupees(rows[hover].income)}</span><span>Cost {rupees(rows[hover].cost)}</span>
        <span>{rows[hover].profit < 0 ? 'Loss' : 'Profit'} {rupees(Math.abs(rows[hover].profit))}</span></div>}
    </div>
  </figure>;
}

/** Profit per machine type, best first. One series, so no legend; the value is written at the end of each bar. */
export function TypeChart({ machines }) {
  const by = {};
  machines.forEach(m => { by[m.type] = (by[m.type] || 0) + m.net_paise; });
  const rows = Object.entries(by).sort((a, b) => b[1] - a[1]);
  const max = Math.max(1, ...rows.map(r => Math.abs(r[1])));
  return <figure className="chart"><figcaption>Profit by machine type</figcaption>
    <ul className="hbars">{rows.map(([type, v]) => <li key={type} title={`${type}: ${rupees(v)}`}>
      <span className="hbar-label">{type}</span>
      <span className="hbar-track"><span className={'hbar' + (v < 0 ? ' neg' : '')} style={{ width: Math.max(1, Math.abs(v) / max * 100) + '%' }}/></span>
      <span className="hbar-value">{v < 0 ? 'Loss ' : ''}{short(Math.abs(v))}</span></li>)}</ul>
  </figure>;
}

/** A bar with 4px rounded top, flat on the baseline. */
function bar(x, top, w, base) {
  const h = Math.max(0, base - top), r = Math.min(4, h, w / 2);
  return `M${x},${base} V${top + r} Q${x},${top} ${x + r},${top} H${x + w - r} Q${x + w},${top} ${x + w},${top + r} V${base} Z`;
}
