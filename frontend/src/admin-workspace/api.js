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

function qs(params = {}) {
  const q = new URLSearchParams();
  Object.entries(params).forEach(([k, v]) => { if (v !== undefined && v !== null && String(v).trim() !== '') q.set(k, v); });
  const s = q.toString();
  return s ? '?' + s : '';
}

const get = (path, params) => fetch('/api/admin' + path + qs(params), { credentials: 'same-origin' }).then(read);

async function send(method, path, body) {
  const csrf = await fetch('/api/login/csrf', { credentials: 'same-origin' }).then(read);
  return read(await fetch('/api/admin' + path, {
    method, credentials: 'same-origin',
    headers: { 'Content-Type': 'application/json', [csrf.header]: csrf.token },
    body: body === undefined ? undefined : JSON.stringify(body),
  }));
}

export const adminApi = {
  report: params => get('/reports', params),
  insight: (type, params) => get('/insights/' + encodeURIComponent(type), params),
  orders: params => get('/orders', params),
  transactions: params => get('/transactions', params),
  tables: () => get('/tables'),
  table: (name, params) => get('/tables/' + name, params),
  equipment: () => get('/equipment'),
  createEquipment: body => send('POST', '/equipment', body),
  addUnits: (type, count) => send('POST', `/equipment/${encodeURIComponent(type)}/units`, { count }),
  reprice: (type, body) => send('POST', `/equipment/${encodeURIComponent(type)}/price`, body),
  users: params => get('/users', params),
  invite: body => send('POST', '/users', body),
  revoke: email => send('DELETE', '/invitations/' + encodeURIComponent(email)),
  remove: id => send('DELETE', '/users/' + id),
  ban: (id, reason) => send('POST', `/users/${id}/ban`, { reason }),
  unban: id => send('POST', `/users/${id}/unban`),
  log: () => get('/log'),
};

export const ORDER_STATUSES = ['AWAITING_PAYMENT', 'PAID', 'IN_USE', 'COMPLETED', 'EXPIRED', 'REFUND_DUE'];
export const PAYMENT_STATUSES = ['SCHEDULED', 'PENDING', 'SUCCEEDED', 'EXPIRED'];
