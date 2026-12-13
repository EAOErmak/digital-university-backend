let accessToken;
const element = id => document.getElementById(id);
async function call(path, method = 'GET', body) {
  const headers = { 'X-Correlation-Id': crypto.randomUUID() };
  if (accessToken) headers.Authorization = `Bearer ${accessToken}`;
  if (body) headers['Content-Type'] = 'application/json';
  const response = await fetch(path, { method, headers, body: body ? JSON.stringify(body) : undefined });
  const data = await response.json();
  return { status: response.status, data };
}
function show(response) {
  // Never render an authentication response or its bearer token.
  const { code, message, correlationId, status, id } = response.data;
  element('result').textContent = JSON.stringify({ httpStatus: response.status, status, id, code, message, correlationId }, null, 2);
}
function failed() { element('result').textContent = 'Network request failed'; }
element('login').addEventListener('submit', async event => {
  event.preventDefault(); accessToken = undefined; element('identity').textContent = 'Signed out';
  try {
    const response = await call('/api/v1/auth/login', 'POST', { username: element('username').value, password: element('password').value });
    element('password').value = '';
    if (response.status !== 200) { show(response); return; }
    accessToken = response.data.accessToken;
    const me = await call('/api/me');
    if (me.status !== 200) { accessToken = undefined; show(me); return; }
    element('identity').textContent = `${me.data.username}: ${me.data.authorities.join(', ')}. Session lifetime: ${response.data.expiresIn / 60} minutes.`;
    element('result').textContent = 'HTTP 200 — signed in';
  } catch { accessToken = undefined; failed(); }
});
element('logout').addEventListener('click', async () => {
  accessToken = undefined; element('identity').textContent = 'Signed out';
  try { show(await call('/api/me')); } catch { failed(); }
});
element('create').addEventListener('submit', async event => {
  event.preventDefault();
  try {
    const response = await call('/api/v1/enrollments', 'POST', { userId: Number(element('userId').value), courseId: Number(element('courseId').value) });
    if (response.status === 201) element('enrollmentId').value = response.data.id;
    show(response);
  } catch { failed(); }
});
for (const action of ['read', 'start']) element(action).addEventListener('click', async () => {
  const id = element('enrollmentId').value.trim();
  if (!id) { element('result').textContent = 'Enter an enrollment UUID'; return; }
  try { show(await call(`/api/v1/enrollments/${encodeURIComponent(id)}${action === 'start' ? '/start' : ''}`, action === 'start' ? 'POST' : 'GET')); }
  catch { failed(); }
});
