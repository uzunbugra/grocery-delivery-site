import assert from 'node:assert/strict';
import test from 'node:test';
import { jsonResponse, loadFrontendHarness } from './support/dom-harness.mjs';

test('shows the customer after sign-in and restores the form after sign-out', async () => {
  const { doc, GroceryApp } = await loadFrontendHarness();
  const requests = [];
  const app = GroceryApp.createGroceryApp({
    document: doc,
    fetchImpl: async (path, options) => {
      requests.push({ path, ...options });
      if (options.method === 'GET') return jsonResponse({}, 401);
      if (options.method === 'POST') return jsonResponse({ username: 'demo-ada' });
      return { status: 204, ok: true };
    }
  });
  const form = doc.getElementById('session-form');
  const signOut = doc.getElementById('session-sign-out');
  const password = doc.getElementById('session-password');
  const status = doc.getElementById('session-status');

  await app.loadSession();
  assert.equal(form.hidden, false);
  doc.getElementById('session-username').value = 'demo-ada';
  password.value = 'demo-ada-only';
  form.dispatchEvent({ type: 'submit', bubbles: true, preventDefault() {} });
  await new Promise((resolve) => setTimeout(resolve, 0));

  assert.equal(requests[1].path, '/api/session');
  assert.equal(requests[1].credentials, 'same-origin');
  assert.deepEqual(JSON.parse(requests[1].body), { username: 'demo-ada', password: 'demo-ada-only' });
  assert.equal(password.value, '');
  assert.equal(form.hidden, true);
  assert.equal(signOut.hidden, false);
  assert.match(status.textContent, /Signed in as demo-ada/);

  signOut.click();
  await new Promise((resolve) => setTimeout(resolve, 0));
  // Sign-in also reloads My orders (#61), so find the sign-out request by method.
  assert.ok(requests.some((r) => r.path === '/api/session' && r.method === 'DELETE'));
  assert.equal(form.hidden, false);
  assert.equal(signOut.hidden, true);
});
