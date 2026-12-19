import { ContactFields, readContactFields } from '../profile/components/ContactFields';

export function SarpanchFields({ values = {} }) {
  return <fieldset className="farmer-fields">
    <legend>Sarpanch details</legend>
    <ContactFields values={values.contact || {}}/>
    <label className="field">Gram panchayat name
      <input required name="gramPanchayatName" maxLength={100} placeholder="Enter your gram panchayat"
        defaultValue={values.gramPanchayatName || ''}/>
    </label>
  </fieldset>;
}

export function readSarpanchFields(form) {
  const data = new FormData(form);
  return { contact: readContactFields(data), gramPanchayatName: String(data.get('gramPanchayatName') || '').trim() };
}
