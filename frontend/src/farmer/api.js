async function read(response) {
  const body = await response.json().catch(() => ({}));
  if (!response.ok) throw new Error(body.message || 'Unable to load farmer details.');
  return body;
}

export async function getFarmerProfile() {
  return read(await fetch('/api/farmer/profile'));
}

export async function updateFarmerProfile(profile) {
  const csrf = await read(await fetch('/api/login/csrf'));
  return read(await fetch('/api/farmer/profile', {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json', [csrf.header]: csrf.token },
    body: JSON.stringify(profile),
  }));
}
