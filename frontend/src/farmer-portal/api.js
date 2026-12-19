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

const base = '/api/farmer/portal';
const get = path => fetch(base + path, { credentials: 'same-origin' }).then(read);

async function post(path, body, headers = {}) {
  const csrf = await fetch('/api/login/csrf', { credentials: 'same-origin' }).then(read);
  return read(await fetch(base + path, {
    method: 'POST',
    credentials: 'same-origin',
    headers: { 'Content-Type': 'application/json', [csrf.header]: csrf.token, ...headers },
    body: JSON.stringify(body),
  }));
}

export const farmerApi = {
  home: () => get('/home'),
  availability: (type, days = 14) => get(`/availability?type=${encodeURIComponent(type)}&days=${days}`),
  /** idempotencyKey: one per tap of Pay. Retrying with the same key returns the same order, never a second hold. */
  book: (type, day, plan, idempotencyKey) => post('/bookings', { type, day, plan }, { 'Idempotency-Key': idempotencyKey }),
  history: () => get('/history'),
  transactions: () => get('/transactions'),
  complaints: () => get('/complaints'),
  complain: complaint => post('/complaints', complaint),
};
