import { ContactFields, readContactFields } from '../../profile/components/ContactFields';
export { languageOptions } from '../../profile/components/ContactFields';

export function FarmerFields({ values = {} }) {
  return <fieldset className="farmer-fields">
    <legend>Farmer details</legend>
    <ContactFields values={values}/>
    <label className="field">Total farm area (acres)
      <input name="farmAreaAcres" type="number" required min="0.01" step="0.01" max="9999999999.99"
        inputMode="decimal" placeholder="e.g. 2.5" defaultValue={values.farmAreaAcres ?? ''}/>
    </label>
  </fieldset>;
}

export function readFarmerFields(form) {
  const fields = new FormData(form);
  return { ...readContactFields(fields), farmAreaAcres: String(fields.get('farmAreaAcres') || '').trim() };
}
