import { useEffect, useState } from 'react';
import { staffApi } from '../api';

/** Records (on a phone) or picks a walk-around clip and uploads it to the video inspection API. */
export function VideoStep({ machine, phase, value, onUploaded }) {
  const [preview, setPreview] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => () => { if (preview) URL.revokeObjectURL(preview); }, [preview]);

  async function choose(event) {
    const file = event.target.files?.[0];
    event.target.value = '';
    if (!file) return;
    setError(''); setBusy(true);
    setPreview(URL.createObjectURL(file));
    try {
      const saved = await staffApi.uploadVideo({ machine, phase, file });
      onUploaded(saved.id);
    } catch (failure) {
      onUploaded(null);
      setError(failure.message);
    } finally { setBusy(false); }
  }

  const label = phase === 'RETURN' ? 'Video of the machine as it comes back' : 'Video of the machine before it leaves';
  return <div className="check-step">
    <div className="check-step-head">
      <span className={'check-dot' + (value ? ' done' : '')}>{value ? '✓' : '2'}</span>
      <div><strong>{label}</strong><p>Walk around once: tyres, body, blades, lights. Up to 50 MB.</p></div>
    </div>
    {preview && <video className="clip-preview" src={preview} controls muted playsInline/>}
    {busy && <p className="staff-muted" role="status">Uploading…</p>}
    {value && !busy && <p className="check-ok" role="status">Video saved.</p>}
    {error && <p className="check-bad" role="alert">{error}</p>}
    <label className="button secondary file-button">
      {value ? 'Replace video' : 'Record or upload video'}
      <input type="file" accept="video/mp4,video/webm,video/quicktime" capture="environment" onChange={choose} disabled={busy}/>
    </label>
  </div>;
}
