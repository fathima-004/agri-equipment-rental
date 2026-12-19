async function read(response) {
  const body = await response.json().catch(() => ({}));
  if (!response.ok) throw new Error(body.message || 'Unable to load profile details.');
  return body;
}

export async function getRoleProfile(role) {
  return read(await fetch('/api/' + role.toLowerCase() + '/profile'));
}

export async function updateRoleProfile(role, profile) {
  const csrf = await read(await fetch('/api/login/csrf'));
  return read(await fetch('/api/' + role.toLowerCase() + '/profile', {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json', [csrf.header]: csrf.token },
    body: JSON.stringify(profile),
  }));
}
