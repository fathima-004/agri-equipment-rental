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

async function post(path, body) {
  const csrf = await fetch('/api/login/csrf', { credentials: 'same-origin' }).then(read);
  return read(await fetch(base + path, {
    method: 'POST',
    credentials: 'same-origin',
    headers: { 'Content-Type': 'application/json', [csrf.header]: csrf.token },
    body: JSON.stringify(body),
  }));
}

export const farmerApi = {
  home: () => get('/home'),
  availability: (type, days = 14) => get(`/availability?type=${encodeURIComponent(type)}&days=${days}`),
  book: (type, day, plan) => post('/bookings', { type, day, plan }),
  history: () => get('/history'),
  complaints: () => get('/complaints'),
  complain: complaint => post('/complaints', complaint),
};
