const base = '/api/login';

async function read(response) {
  if (response.status === 204) return null;
  const data = await response.json().catch(() => ({}));
  if (!response.ok) {
    const error = new Error(data.message || 'Unable to complete your request. Try again.');
    error.status = response.status;
    throw error;
  }
  return data;
}

async function get(path) {
  return read(await fetch(base + path, { credentials: 'same-origin' }));
}

async function post(path, body, root = base) {
  const csrf = await get('/csrf');
  return read(await fetch(root + path, {
    method: 'POST',
    credentials: 'same-origin',
    headers: { 'Content-Type': 'application/json', [csrf.header]: csrf.token },
    body: JSON.stringify(body),
  }));
}

export const auth = {
  options: () => get('/options'),
  me: () => get('/me'),
  googleProfile: () => get('/google-profile'),
  login: credentials => post('/password', credentials),
  register: info => post('/register', info),
  logout: () => post('/logout', {}),
  provision: info => post('/accounts', info, '/api/admin'),
};
