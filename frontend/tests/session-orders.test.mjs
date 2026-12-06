// #61: My orders follows the customer session (SR-14, #55).
// Sign-out clears the list and any pending cancellation; sign-in loads the new customer's orders;
// a response that belongs to an earlier session never overwrites the current state.
import assert from 'node:assert/strict';
import test from 'node:test';
import { createDeferred, jsonResponse, loadFrontendHarness } from './support/dom-harness.mjs';

function order(reference, overrides = {}) {
  return {
    reference,
    status: 'PLACED',
    createdAt: '2026-12-09T16:30:00+03:00',
    items: [{ productId: 'P01', name: 'Apples', quantity: 2, unitPriceMinor: 4250, lineTotalMinor: 8500 }],
    totalMinor: 8500,
    currency: 'TRY',
    slot: { slotId: 'S-20261209-18', start: '2026-12-09T18:00:00+03:00', end: '2026-12-09T19:00:00+03:00' },
    deliveryWindowEnded: false,
    cancellableUntil: '2026-12-09T17:00:00+03:00',
    canCancel: true,
    ...overrides
  };
}

const ordersResponse = (orders) => jsonResponse({ orders });
const settle = () => new Promise((resolve) => setTimeout(resolve, 0));

// `routes` maps "METHOD url" to a function returning a response (or a promise of one).
async function bootApp(routes) {
  const { doc, GroceryApp } = await loadFrontendHarness();
  const calls = [];
  const app = GroceryApp.createGroceryApp({
    document: doc,
    fetchImpl: async (url, init = {}) => {
      const key = `${init.method || 'GET'} ${url}`;
      calls.push(key);
      if (routes[key]) return routes[key]();
      return jsonResponse({ currency: 'TRY', products: [] });
    }
  });
  return { doc, app, calls };
}

const region = (doc) => doc.getElementById('orders-region');
const card = (doc, reference) => region(doc).querySelector(`[data-reference="${reference}"]`);
const action = (doc, name) => region(doc).querySelector(`[data-action="${name}"]`);
const count = (calls, key) => calls.filter((c) => c === key).length;

async function signIn(doc, username) {
  doc.getElementById('session-username').value = username;
  doc.getElementById('session-password').value = `${username}-only`;
  doc.getElementById('session-form').dispatchEvent({ type: 'submit', bubbles: true, preventDefault() {} });
  await settle();
  await settle();
}

async function signOut(doc) {
  doc.getElementById('session-sign-out').click();
  await settle();
  await settle();
}

test('sign-out clears a rendered order and its pending cancel confirmation', async () => {
  const { doc, app } = await bootApp({
    'GET /api/session': () => jsonResponse({ username: 'demo-ada' }),
    'GET /api/orders': () => ordersResponse([order('ORD-000001')]),
    'DELETE /api/session': () => ({ status: 204, ok: true })
  });
  await app.loadSession();
  await app.loadOrders();
  assert.ok(card(doc, 'ORD-000001') !== null, 'the order is shown while signed in');
  action(doc, 'cancel-order').click();
  assert.ok(action(doc, 'confirm-cancel') !== null, 'the cancel confirmation is open');

  await signOut(doc);

  assert.equal(card(doc, 'ORD-000001') === null, true, 'the previous customer\'s order is gone');
  assert.equal(action(doc, 'confirm-cancel') === null, true, 'no cancellation UI is left');
  assert.match(region(doc).textContent, /Sign in to see your orders/);
});

test('sign-in loads the orders of the customer who signed in', async () => {
  let signedIn = false;
  const { doc, app, calls } = await bootApp({
    'GET /api/session': () => jsonResponse({}, 401),
    'POST /api/session': () => {
      signedIn = true;
      return jsonResponse({ username: 'demo-bora' });
    },
    'GET /api/orders': () => (signedIn ? ordersResponse([order('ORD-000002')]) : jsonResponse({}, 401))
  });
  await app.loadSession();
  await app.loadOrders();
  assert.match(region(doc).textContent, /Sign in to see your orders/);
  const before = count(calls, 'GET /api/orders');

  await signIn(doc, 'demo-bora');

  assert.equal(count(calls, 'GET /api/orders'), before + 1, 'orders are reloaded for the new session');
  assert.ok(card(doc, 'ORD-000002') !== null, 'the new customer\'s order is shown');
});

test('an orders response from before sign-out cannot bring the old list back', async () => {
  const late = createDeferred();
  const { doc, app } = await bootApp({
    'GET /api/session': () => jsonResponse({ username: 'demo-ada' }),
    'GET /api/orders': () => late.promise,
    'DELETE /api/session': () => ({ status: 204, ok: true })
  });
  await app.loadSession();
  const loading = app.loadOrders();

  await signOut(doc);
  late.resolve(ordersResponse([order('ORD-000001')]));
  await loading;
  await settle();

  assert.equal(card(doc, 'ORD-000001') === null, true, 'the late list from the old session is ignored');
  assert.match(region(doc).textContent, /Sign in to see your orders/);
  assert.equal(region(doc).getAttribute('aria-busy'), null, 'the list is not left busy');
});

test('a cancellation answered after sign-out does not show the old order again', async () => {
  const cancel = createDeferred();
  const { doc, app } = await bootApp({
    'GET /api/session': () => jsonResponse({ username: 'demo-ada' }),
    'GET /api/orders': () => ordersResponse([order('ORD-000001')]),
    'POST /api/orders/ORD-000001/cancel': () => cancel.promise,
    'DELETE /api/session': () => ({ status: 204, ok: true })
  });
  await app.loadSession();
  await app.loadOrders();
  action(doc, 'cancel-order').click();
  action(doc, 'confirm-cancel').click();
  await settle();

  await signOut(doc);
  cancel.resolve(jsonResponse(order('ORD-000001', { status: 'CANCELLED', canCancel: false })));
  await settle();
  await settle();

  assert.equal(card(doc, 'ORD-000001') === null, true);
  assert.equal(doc.getElementById('orders-error').hidden, true, 'no message about the old order');
  assert.doesNotMatch(doc.getElementById('live-status').textContent, /ORD-000001/);
});

test('switching customers replaces the list instead of mixing orders', async () => {
  let user = 'demo-ada';
  const { doc, app } = await bootApp({
    'GET /api/session': () => jsonResponse({ username: user }),
    'DELETE /api/session': () => {
      user = null;
      return { status: 204, ok: true };
    },
    'POST /api/session': () => {
      user = 'demo-bora';
      return jsonResponse({ username: user });
    },
    'GET /api/orders': () => ordersResponse(user === 'demo-ada' ? [order('ORD-000001')] : [order('ORD-000002')])
  });
  await app.loadSession();
  await app.loadOrders();
  assert.ok(card(doc, 'ORD-000001') !== null);

  await signOut(doc);
  await signIn(doc, 'demo-bora');

  assert.equal(card(doc, 'ORD-000001') === null, true, 'Ada\'s order is not shown to Bora');
  assert.ok(card(doc, 'ORD-000002') !== null);
});
