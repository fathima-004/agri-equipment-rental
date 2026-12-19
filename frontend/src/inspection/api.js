/** Calls to the video inspection API (/api/video/inspections) used by the staff inspection step. */

async function read(response) {
  if (response.status === 204) return null;
  const body = await response.json().catch(() => ({}));
  if (!response.ok) throw new Error(body.message || 'Request failed. Try again.');
  return body;
}

const csrf = () => fetch('/api/login/csrf', { credentials: 'same-origin' }).then(read);

export const inspectionApi = {
  /** Stores a clip; returns the inspection record (its id goes on the handover or return). */
  async upload({ machine, step, phase, clip }) {
    const token = await csrf();
    const form = new FormData();
    form.append('machine', machine);
    form.append('step', step);
    form.append('phase', phase);
    const type = (clip.type || 'video/webm').split(';')[0];
    form.append('clip', clip instanceof File ? clip : new File([clip], `${phase.toLowerCase()}.${type.endsWith('mp4') ? 'mp4' : 'webm'}`, { type }));
    return read(await fetch('/api/video/inspections', {
      method: 'POST', credentials: 'same-origin', headers: { [token.header]: token.token }, body: form,
    }));
  },

  /** The machine's latest checkout clip recorded before `before` (ISO time), or null. */
  async lastCheckout(machine, before) {
    const list = await fetch('/api/video/inspections?machine=' + encodeURIComponent(machine), { credentials: 'same-origin' }).then(read);
    const limit = before ? new Date(before).getTime() + 60_000 : Infinity;
    return list.find(v => v.phase === 'CHECKOUT' && new Date(v.recordedAt).getTime() <= limit)
      ?? list.find(v => v.phase === 'CHECKOUT') ?? null;
  },

  clip: id => fetch(`/api/video/inspections/${id}/clip`, { credentials: 'same-origin' })
    .then(r => { if (!r.ok) throw new Error('Could not load the checkout video.'); return r.blob(); }),

  /** Saves the compare result on the return clip: changeScore 0–1 and the boxes with staff decisions. */
  async saveComparison(id, changeScore, boxes) {
    const token = await csrf();
    return read(await fetch(`/api/video/inspections/${id}`, {
      method: 'PATCH', credentials: 'same-origin',
      headers: { 'Content-Type': 'application/json', [token.header]: token.token },
      body: JSON.stringify({ changeScore, boxes: JSON.stringify(boxes).slice(0, 4000) }),
    }));
  },
};
