export const languageOptions = [
  { value: 'hi', label: 'Hindi' },
  { value: 'en', label: 'English' },
  { value: 'ml', label: 'Malayalam' },
  { value: 'other', label: 'Other' },
];

export function FarmerFields({ values = {} }) {
  return <fieldset className="farmer-fields">
    <legend>Farmer details</legend>
    <label className="field">Mobile number
      <input name="phone" required type="tel" inputMode="tel" autoComplete="tel" maxLength={16}
        placeholder="10-digit mobile number" defaultValue={values.phone || ''}/>
    </label>
    <label className="field">Village / locality
      <input name="village" required maxLength={100} placeholder="Your village" defaultValue={values.village || ''}/>
    </label>
    <label className="field">Total farm area (acres)
      <input name="farmAreaAcres" type="number" required min="0.01" step="0.01" max="9999999999.99"
        inputMode="decimal" placeholder="e.g. 2.5" defaultValue={values.farmAreaAcres ?? ''}/>
    </label>
    <div className="farmer-field-grid">
      <label className="field">District
        <input name="district" required maxLength={100} placeholder="District" defaultValue={values.district || ''}/>
      </label>
      <label className="field">State
        <input name="state" required maxLength={100} placeholder="State" defaultValue={values.state || ''}/>
      </label>
      <label className="field">PIN code <small>(optional)</small>
        <input name="postalCode" inputMode="numeric" autoComplete="postal-code" maxLength={6}
          pattern="[1-9][0-9]{5}" placeholder="6-digit PIN" defaultValue={values.postalCode || ''}/>
      </label>
      <label className="field">Preferred language
        <select name="preferredLanguage" required defaultValue={values.preferredLanguage || ''}>
          <option value="">Choose language</option>
          {languageOptions.map(language => <option key={language.value} value={language.value}>{language.label}</option>)}
        </select>
      </label>
    </div>
  </fieldset>;
}

export function readFarmerFields(form) {
  const fields = new FormData(form);
  return Object.fromEntries(['phone', 'village', 'district', 'state', 'postalCode', 'preferredLanguage', 'farmAreaAcres']
    .map(field => [field, String(fields.get(field) || '').trim()]));
}
