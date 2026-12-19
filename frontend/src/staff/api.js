async function read(response) {
  if (response.status === 204) return null;
  const body = await response.json().catch(() => ({}));
  if (!response.ok) {
    const error = new Error(body.message || 'Request failed. Try again.');
    error.status = response.status;
    throw error;
  }
  return body;
}

const get = path => fetch(path, { credentials: 'same-origin' }).then(read);

async function csrf() {
  return get('/api/login/csrf');
}

async function send(path, body = {}) {
  const token = await csrf();
  return read(await fetch(path, {
    method: 'POST',
    credentials: 'same-origin',
    headers: { 'Content-Type': 'application/json', [token.header]: token.token },
    body: JSON.stringify(body),
  }));
}

export const staffApi = {
  home: () => get('/api/staff/home'),
  bookings: () => get('/api/staff/bookings'),
  handOver: (id, body) => send(`/api/staff/bookings/${id}/handover`, body),
  returnUnit: (id, body) => send(`/api/staff/rentals/${id}/return`, body),
  maintenance: () => get('/api/staff/maintenance'),
  maintenanceDone: id => send(`/api/staff/maintenance/${id}/done`),
  complaints: () => get('/api/call/complaints'),
  callbacks: all => get('/api/call/callbacks' + (all ? '?all=true' : '')),
  callbackDone: (id, note) => send(`/api/call/callbacks/${id}/done`, { note }),
  farmers: () => get('/api/temp/farmers'),
  counterPayment: (bookingId, body) => send(`/api/staff/bookings/${bookingId}/counter-payment`, body),
  walkIn: body => send('/api/staff/walk-in', body),
  transactions: () => get('/api/staff/transactions'),
  history: () => get('/api/staff/history'),
  /** Stores an inspection clip (existing video API) and returns its record, whose id the handover/return needs. */
  async uploadVideo({ machine, phase, file }) {
    const token = await csrf();
    const form = new FormData();
    form.append('machine', machine);
    form.append('step', 'walkaround');
    form.append('phase', phase);
    form.append('clip', file);
    return read(await fetch('/api/video/inspections', {
      method: 'POST', credentials: 'same-origin', headers: { [token.header]: token.token }, body: form,
    }));
  },
};
