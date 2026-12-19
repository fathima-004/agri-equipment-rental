import { useEffect, useState } from 'react';
import { getRoleProfile, updateRoleProfile } from './api';
import { languageOptions } from './components/ContactFields';
import { SarpanchFields, readSarpanchFields } from '../sarpanch/SarpanchFields';
import { OperatorFields, readOperatorFields, equipmentOptions } from '../operator/OperatorFields';
import './role-profile.css';
import '../farmer/farmer-profile.css';

const config = {
  SARPANCH: { title: 'Sarpanch', id: 'sarpanchId', Fields: SarpanchFields, read: readSarpanchFields,
    details: profile => [['Gram panchayat', profile.gramPanchayatName]] },
  OPERATOR: { title: 'Operator', id: 'operatorId', Fields: OperatorFields, read: readOperatorFields,
    details: profile => [
      ['Equipment skills', profile.equipmentTypes.map(type => equipmentOptions.find(item => item.value === type)?.label).join(', ')],
      ['Years of experience', profile.yearsExperience],
    ] },
};

function ContactSummary({ contact }) {
  const rows = [
    ['Mobile number', contact.phone], ['Village / locality', contact.village],
    ['District', contact.district], ['State', contact.state], ['PIN code', contact.postalCode],
    ['Preferred language', languageOptions.find(item => item.value === contact.preferredLanguage)?.label],
  ];
  return rows.map(([label, value]) => <div key={label}><dt>{label}</dt><dd>{value}</dd></div>);
}

export function RoleProfileCard({ role }) {
  const { title, id, Fields, read, details } = config[role];
  const [profile, setProfile] = useState(null);
  const [editing, setEditing] = useState(false);
  const [error, setError] = useState('');
  const [saved, setSaved] = useState(false);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    let active = true;
    getRoleProfile(role).then(data => {
      if (active) {
        setProfile(data);
        setEditing(!data.complete);
      }
    }).catch(failure => { if (active) setError(failure.message); });
    return () => { active = false; };
  }, [role]);

  async function save(event) {
    event.preventDefault();
    const input = read(event.currentTarget);
    setBusy(true); setError(''); setSaved(false);
    try {
      setProfile(await updateRoleProfile(role, input));
      setEditing(false); setSaved(true);
    } catch (failure) { setError(failure.message); }
    finally { setBusy(false); }
  }

  return <article className="workspace-account farmer-profile">
    <div className="profile-header">
      <h2>{title} profile</h2>
      {profile && <span className="farmer-id">ID {profile[id]}</span>}
    </div>
    {error && <p role="alert" className="alert">{error}</p>}
    {saved && <p role="status" className="notice">Profile details saved.</p>}
    {!profile && !error && <p role="status">Loading profile…</p>}
    {profile && (editing ? <form onSubmit={save}>
      {!profile.complete && <p className="profile-hint">Complete the required details for your {title.toLowerCase()} profile.</p>}
      <Fields values={profile}/>
      <div className="profile-actions">
        <button className="primary-button" disabled={busy}>{busy ? 'Saving…' : 'Save details'}</button>
        {profile.complete && <button type="button" className="text-button" onClick={() => setEditing(false)}>Cancel</button>}
      </div>
    </form> : <>
      <dl>
        <ContactSummary contact={profile.contact}/>
        {details(profile).map(([label, value]) => <div key={label}><dt>{label}</dt><dd>{value}</dd></div>)}
      </dl>
      <button type="button" className="text-button profile-edit" onClick={() => {setSaved(false); setEditing(true);}}>Edit details</button>
    </>)}
  </article>;
}
