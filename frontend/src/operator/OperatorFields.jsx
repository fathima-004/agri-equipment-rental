import { ContactFields, readContactFields } from '../profile/components/ContactFields';

export const equipmentOptions = [
  { value: 'TRACTOR', label: 'Tractor' },
  { value: 'SEED_DRILL', label: 'Seed drill' },
  { value: 'HARVESTER', label: 'Harvester' },
  { value: 'STRAW_REAPER', label: 'Straw reaper' },
  { value: 'SPRAYER', label: 'Sprayer' },
  { value: 'ROTAVATOR', label: 'Rotavator' },
  { value: 'OTHER', label: 'Other' },
];

export function OperatorFields({ values = {} }) {
  return <fieldset className="farmer-fields">
    <legend>Operator details</legend>
    <ContactFields values={values.contact || {}}/>
    <fieldset className="equipment-options">
      <legend>Equipment you can operate</legend>
      <p className="profile-hint">Select at least one equipment type.</p>
      <div className="equipment-grid">
        {equipmentOptions.map(equipment => <label key={equipment.value}>
          <input type="checkbox" name="equipmentTypes" value={equipment.value}
            defaultChecked={values.equipmentTypes?.includes(equipment.value) || false}/>
          <span>{equipment.label}</span>
        </label>)}
      </div>
    </fieldset>
    <label className="field">Years of experience
      <input name="yearsExperience" required type="number" inputMode="numeric" min="0" max="80" step="1"
        placeholder="e.g. 5" defaultValue={values.yearsExperience ?? ''}/>
    </label>
  </fieldset>;
}

export function readOperatorFields(form) {
  const data = new FormData(form);
  const experience = String(data.get('yearsExperience') || '');
  return { contact: readContactFields(data), equipmentTypes: data.getAll('equipmentTypes'),
    yearsExperience: experience === '' ? null : Number(experience) };
}
