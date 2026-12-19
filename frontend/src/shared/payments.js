/** Checkout API shared by the farmer and staff views. The server prices everything; the browser never sends an amount. */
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

async function post(path, body) {
  const csrf = await fetch('/api/login/csrf', { credentials: 'same-origin' }).then(read);
  return read(await fetch(path, {
    method: 'POST', credentials: 'same-origin',
    headers: { 'Content-Type': 'application/json', [csrf.header]: csrf.token },
    body: JSON.stringify(body || {}),
  }));
}

export const paymentsApi = {
  get: id => fetch(`/api/payments/${id}`, { credentials: 'same-origin' }).then(read),
  checkout: id => post(`/api/payments/${id}/checkout`),
  confirm: (id, params) => post(`/api/payments/${id}/confirm`, params),
  sandbox: (id, outcome) => post(`/api/payments/sandbox/${id}`, { outcome }),
};

/** Loads Razorpay Standard Checkout once, only when the server says the provider is Razorpay. */
export function loadRazorpay() {
  if (window.Razorpay) return Promise.resolve(window.Razorpay);
  return new Promise((resolve, reject) => {
    const script = document.createElement('script');
    script.src = 'https://checkout.razorpay.com/v1/checkout.js';
    script.onload = () => resolve(window.Razorpay);
    script.onerror = () => reject(new Error('Could not load the payment page. Check the internet connection.'));
    document.head.appendChild(script);
  });
}

export const ORDER_STATUS = {
  AWAITING_PAYMENT: { label: 'Waiting for payment', tone: 'warn' },
  PAID: { label: 'Paid · collect on the day', tone: 'good' },
  IN_USE: { label: 'With you', tone: 'warn' },
  COMPLETED: { label: 'Returned', tone: 'good' },
  EXPIRED: { label: 'Not paid in time', tone: 'muted' },
  REFUND_DUE: { label: 'Refund due', tone: 'bad' },
};

export const PAYMENT_STATUS = {
  SCHEDULED: { label: 'Due later', tone: 'muted' },
  PENDING: { label: 'Not paid yet', tone: 'warn' },
  SUCCEEDED: { label: 'Paid', tone: 'good' },
  EXPIRED: { label: 'Expired', tone: 'muted' },
};

export const METHOD = {
  CASH: 'Cash at counter', UPI_QR: 'UPI at counter', CARD_POS: 'Card at counter',
  upi: 'UPI', card: 'Card', netbanking: 'Net banking', online: 'Online',
};
