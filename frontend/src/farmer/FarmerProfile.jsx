import { useEffect, useState } from 'react';
import { getFarmerProfile, updateFarmerProfile } from './api';
import { FarmerFields, readFarmerFields, languageOptions } from './components/FarmerFields';
import './farmer-profile.css';

export function FarmerProfile() {
  const [profile, setProfile] = useState(null);
  const [editing, setEditing] = useState(false);
  const [error, setError] = useState('');
  const [saved, setSaved] = useState(false);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    let active = true;
    getFarmerProfile().then(data => {
      if (active) {
        setProfile(data);
        setEditing(!data.complete);
      }
    }).catch(failure => { if (active) setError(failure.message); });
    return () => { active = false; };
  }, []);

  async function save(event) {
    event.preventDefault();
    const details = readFarmerFields(event.currentTarget);
    setBusy(true);
    setError('');
    setSaved(false);
    try {
      setProfile(await updateFarmerProfile(details));
      setEditing(false);
      setSaved(true);
    } catch (failure) {
      setError(failure.message);
    } finally {
      setBusy(false);
    }
  }

  return <article className="workspace-account farmer-profile">
    <div className="profile-header">
      <h2>Farmer profile</h2>
      {profile && <span className="farmer-id">ID {profile.farmerId}</span>}
    </div>
    {error && <p className="alert" role="alert">{error}</p>}
    {saved && <p className="notice" role="status">Farmer details saved.</p>}
    {!profile && !error && <p role="status">Loading farmer details…</p>}
    {profile && (editing ? <form onSubmit={save}>
      {!profile.complete && <p className="profile-hint">Complete your contact and location details to prepare for equipment rentals.</p>}
      <FarmerFields values={profile}/>
      <div className="profile-actions">
        <button className="primary-button" disabled={busy}>{busy ? 'Saving…' : 'Save details'}</button>
        {profile.complete && <button className="text-button" type="button" onClick={() => setEditing(false)}>Cancel</button>}
      </div>
    </form> : <>
      <dl>
        <div><dt>Mobile number</dt><dd>{profile.phone}</dd></div>
        <div><dt>Farm area</dt><dd>{profile.farmAreaAcres} acres</dd></div>
        <div><dt>Village</dt><dd>{profile.village}</dd></div>
        <div><dt>District</dt><dd>{profile.district}</dd></div>
        <div><dt>State</dt><dd>{profile.state}</dd></div>
        <div><dt>PIN code</dt><dd>{profile.postalCode || 'Not provided'}</dd></div>
        <div><dt>Language</dt><dd>{languageOptions.find(item => item.value === profile.preferredLanguage)?.label}</dd></div>
      </dl>
      <button className="text-button profile-edit" type="button" onClick={() => { setSaved(false); setEditing(true); }}>Edit farmer details</button>
    </>)}
  </article>;
}
