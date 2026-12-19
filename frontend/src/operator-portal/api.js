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

const base = '/api/operator/portal';
const get = path => fetch(base + path, { credentials: 'same-origin' }).then(read);

async function post(path, body) {
  const csrf = await fetch('/api/login/csrf', { credentials: 'same-origin' }).then(read);
  return read(await fetch(base + path, {
    method: 'POST', credentials: 'same-origin',
    headers: { 'Content-Type': 'application/json', [csrf.header]: csrf.token },
    body: JSON.stringify(body || {}),
  }));
}

export const operatorApi = {
  home: () => get('/home'),
  start: id => post(`/jobs/${id}/start`),
  finish: id => post(`/jobs/${id}/finish`),
  leaves: () => get('/leaves'),
  applyLeave: leave => post('/leaves', leave),
  cancelLeave: id => post(`/leaves/${id}/cancel`),
  earnings: () => get('/earnings'),
  vehicles: () => get('/vehicles'),
  complaints: () => get('/complaints'),
  complain: complaint => post('/complaints', complaint),
};

/** "08:00:00" -> "8:00 am" */
export function clock(t) {
  if (!t) return '';
  const [h, m] = t.split(':').map(Number);
  return `${h % 12 || 12}:${String(m).padStart(2, '0')} ${h < 12 ? 'am' : 'pm'}`;
}

export const CATEGORY = {
  ENGINE: 'Engine', BRAKES_TYRES: 'Brakes or tyres', HYDRAULICS: 'Hydraulics', ELECTRICAL: 'Lights or electrical',
  FUEL_LEAK: 'Fuel or oil leak', ACCIDENT: 'Accident or damage', OTHER: 'Other',
};

export const CONDITION = { UNKNOWN: 'Not checked yet', EXCELLENT: 'Excellent', GOOD: 'Good', FAIR: 'Fair', POOR: 'Poor', UNSAFE: 'Unsafe' };
