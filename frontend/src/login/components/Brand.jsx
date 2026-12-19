import { RoleIcon } from './RolePicker';

export function Brand({ admin }) {
  return <aside className="brand-panel">
    <a className="wordmark" href="/" aria-label="Dharti360 home">
      <span className="mark"><RoleIcon name="farmer" size={27}/></span>
      <span>Dharti<span className="wordmark-accent">360</span></span>
    </a>
    <div className="brand-content">
      <span className="eyebrow">{admin ? 'Administration' : 'Agricultural equipment rental'}</span>
      <h2>{admin ? 'Manage access with confidence.' : 'The right equipment. The right time.'}</h2>
      <p>{admin ? 'Manage the people who keep Dharti360 running.' : 'Connect farmers, village leaders and equipment operators in one place.'}</p>
      {!admin && <div className="brand-roles"><span>Farmers</span><span>Sarpanches</span><span>Operators</span></div>}
    </div>
    <div className="brand-footer">Dharti360 <span>•</span> Built for rural communities</div>
  </aside>;
}
