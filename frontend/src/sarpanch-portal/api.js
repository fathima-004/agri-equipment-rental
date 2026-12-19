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

const base = '/api/sarpanch/portal';
const get = path => fetch(base + path, { credentials: 'same-origin' }).then(read);

async function send(method, path, body, headers = {}) {
  const csrf = await fetch('/api/login/csrf', { credentials: 'same-origin' }).then(read);
  return read(await fetch(base + path, {
    method, credentials: 'same-origin',
    headers: { 'Content-Type': 'application/json', [csrf.header]: csrf.token, ...headers },
    body: body === undefined ? undefined : JSON.stringify(body),
  }));
}

export const sarpanchApi = {
  home: () => get('/home'),
  search: q => get('/search?q=' + encodeURIComponent(q)),
  addExisting: farmerId => send('POST', '/members', { farmerId }),
  addNew: farmer => send('POST', '/members/new', farmer),
  remove: farmerId => send('DELETE', '/members/' + encodeURIComponent(farmerId)),
  availability: day => get('/availability?day=' + day),
  groups: () => get('/groups'),
  /** One key per tap of Book: a retry returns the same group booking, never a second one. */
  book: (request, key) => send('POST', '/groups', request, { 'Idempotency-Key': key }),
  checkout: groupId => send('POST', `/groups/${groupId}/checkout`),
};
