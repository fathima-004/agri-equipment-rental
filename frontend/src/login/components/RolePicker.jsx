export const roles = [
  { name: 'Farmer', value: 'FARMER', icon: 'farmer', description: 'Find equipment for your farm' },
  { name: 'Sarpanch', value: 'SARPANCH', icon: 'village', description: 'Coordinate village requirements' },
  { name: 'Operator', value: 'OPERATOR', icon: 'operator', description: 'Manage your equipment jobs' },
];

export function RoleIcon({ name, size = 22 }) {
  const paths = {
    farmer: <><path d="M12 21v-9"/><path d="M12 16C7 16 3 12 3 6c6 0 9 3 9 10ZM12 13c0-5 3-8 9-8 0 5-4 8-9 8Z"/></>,
    village: <><path d="m3 11 9-8 9 8M5 10v10h14V10M9 20v-6h6v6"/><path d="M12 3V1"/></>,
    operator: <><circle cx="6" cy="18" r="3"/><circle cx="18" cy="18" r="2"/><path d="M9 18h7M3 15V9h9v6h7l2 2M9 9V5h4l3 10"/></>,
  };
  return <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">{paths[name]}</svg>;
}

export function RolePicker({ onSelect, selected }) {
  return <div className="role-grid" aria-label="Select account type">
    {roles.map(role => (
      <button key={role.value} type="button" className={'role-option' + (selected === role.value ? ' selected' : '')}
        aria-pressed={selected === role.value} onClick={() => onSelect(role.value)}>
        <span className="role-icon"><RoleIcon name={role.icon}/></span>
        <span><strong>{role.name}</strong><small>{role.description}</small></span>
        <span className="role-arrow" aria-hidden="true">→</span>
      </button>
    ))}
  </div>;
}
