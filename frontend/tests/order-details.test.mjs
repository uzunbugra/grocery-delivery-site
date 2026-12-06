// GDS-12: "My orders" with order details and cancellation.
// Contract: docs/ORDERS_API.md (#46). Rules: FB-01, FB-02, RF-02 and SR-10/SR-11 in docs/SRS.md.
import assert from 'node:assert/strict';
import test from 'node:test';
import { createDeferred, jsonResponse, loadFrontendHarness } from './support/dom-harness.mjs';

const ORDERS_URL = '/api/orders';

function order(overrides = {}) {
  return {
    reference: 'ORD-000001',
    status: 'PLACED',
    createdAt: '2026-12-09T16:30:00+03:00',
    items: [
      { productId: 'P01', name: 'Apples', quantity: 2, unitPriceMinor: 4250, lineTotalMinor: 8500 },
      { productId: 'P02', name: 'Milk', quantity: 1, unitPriceMinor: 3000, lineTotalMinor: 3000 }
    ],
    totalMinor: 11500,
    currency: 'TRY',
    slot: {
      slotId: 'S-20261209-18',
      start: '2026-12-09T18:00:00+03:00',
      end: '2026-12-09T19:00:00+03:00'
    },
    deliveryWindowEnded: false,
    cancellableUntil: '2026-12-09T17:00:00+03:00',
    canCancel: true,
    ...overrides
  };
}

const ordersResponse = (orders) => jsonResponse({ orders });

// `routes` maps "METHOD url" to a function returning a response (or a promise of one).
async function bootApp(routes) {
  const { doc, GroceryApp } = await loadFrontendHarness();
  const calls = [];
  const app = GroceryApp.createGroceryApp({
    document: doc,
    fetchImpl: async (url, init = {}) => {
      const key = `${init.method || 'GET'} ${url}`;
      calls.push({ key, init });
      if (routes[key]) return routes[key]();
      return jsonResponse({ currency: 'TRY', products: [] });
    }
  });
  return { doc, app, calls };
}

const region = (doc) => doc.getElementById('orders-region');
const ordersError = (doc) => doc.getElementById('orders-error');
const card = (doc, reference) => region(doc).querySelector(`[data-reference="${reference}"]`);
const cancelButton = (doc, reference) => card(doc, reference).querySelector('[data-action="cancel-order"]');
const settle = () => new Promise((resolve) => setTimeout(resolve, 0));
const keyCount = (calls, key) => calls.filter((c) => c.key === key).length;

test('My orders lists each order with its items, total, slot and cancellation deadline', async () => {
  const { doc, app, calls } = await bootApp({ [`GET ${ORDERS_URL}`]: () => ordersResponse([order()]) });

  await app.loadOrders();

  const request = calls.find((c) => c.key === `GET ${ORDERS_URL}`);
  assert.ok(request, 'GET /api/orders is called');
  assert.equal(request.init.cache, 'no-store');
  assert.equal(request.init.credentials, 'same-origin', 'the session cookie is sent');
  assert.match(doc.getElementById('orders-section').textContent, /My orders/);

  const text = card(doc, 'ORD-000001').textContent;
  assert.match(text, /ORD-000001/);
  assert.match(text, /Placed/);
  assert.match(text, /Wednesday 9 December, 18:00.19:00/);
  assert.match(text, /Apples × 2/);
  assert.match(text, /85\.00 TRY/);
  assert.match(text, /Milk × 1/);
  assert.match(text, /115\.00 TRY/);
  assert.match(text, /Cancel by Wednesday 9 December, 17:00/);

  const cancel = cancelButton(doc, 'ORD-000001');
  assert.ok(cancel, 'a placed order before the cutoff can be cancelled');
  assert.equal(cancel.getAttribute('aria-label'), 'Cancel order ORD-000001');
});

test('a cancelled order stays in the list as Cancelled, without a cancel button (FB-02)', async () => {
  const { doc, app } = await bootApp({
    [`GET ${ORDERS_URL}`]: () => ordersResponse([order({ status: 'CANCELLED', canCancel: false })])
  });
  await app.loadOrders();

  const text = card(doc, 'ORD-000001').textContent;
  assert.match(text, /Cancelled/);
  assert.doesNotMatch(text, /Placed/);
  assert.equal(cancelButton(doc, 'ORD-000001'), null);
});

test('after its window a placed order says Delivery window ended, never Completed (FB-01)', async () => {
  const { doc, app } = await bootApp({
    [`GET ${ORDERS_URL}`]: () => ordersResponse([order({ deliveryWindowEnded: true, canCancel: false })])
  });
  await app.loadOrders();

  const text = card(doc, 'ORD-000001').textContent;
  assert.match(text, /Placed/);
  assert.match(text, /Delivery window ended/);
  assert.doesNotMatch(text, /Completed|Delivered/i);
  assert.equal(cancelButton(doc, 'ORD-000001'), null);
});

test('after the cutoff a placed order cannot be cancelled online and says to call the store (RF-02)', async () => {
  const { doc, app } = await bootApp({
    [`GET ${ORDERS_URL}`]: () => ordersResponse([order({ canCancel: false })])
  });
  await app.loadOrders();

  const text = card(doc, 'ORD-000001').textContent;
  assert.equal(cancelButton(doc, 'ORD-000001'), null);
  assert.match(text, /Online cancellation closed at 17:00/);
  assert.match(text, /call the store/i);
});

test('no orders, a missing session and a failed load each say so', async () => {
  let answer = ordersResponse([]);
  const { doc, app, calls } = await bootApp({ [`GET ${ORDERS_URL}`]: () => answer });

  await app.loadOrders();
  assert.match(region(doc).textContent, /You have no orders yet/);

  answer = jsonResponse({ code: 'AUTH_REQUIRED', message: 'Sign in.' }, 401);
  await app.loadOrders();
  assert.match(region(doc).textContent, /Sign in to see your orders/);

  for (const failure of [jsonResponse({ code: 'X' }, 500), jsonResponse({ orders: 'nope' })]) {
    answer = failure;
    await app.loadOrders();
    assert.match(region(doc).textContent, /could not load your orders/i);
  }
  answer = ordersResponse([order()]);
  region(doc).querySelector('[data-action="retry-orders"]').click();
  await settle();
  assert.equal(keyCount(calls, `GET ${ORDERS_URL}`), 5);
  assert.ok(card(doc, 'ORD-000001'));
});

test('cancelling asks for confirmation first; Keep order sends nothing', async () => {
  const { doc, app, calls } = await bootApp({ [`GET ${ORDERS_URL}`]: () => ordersResponse([order()]) });
  await app.loadOrders();

  cancelButton(doc, 'ORD-000001').click();
  assert.equal(doc.activeElement?.getAttribute('data-action'), 'confirm-cancel', 'focus moves to the confirmation');
  const confirmText = card(doc, 'ORD-000001').textContent;
  assert.match(confirmText, /Cancel order ORD-000001\?/);
  assert.match(confirmText, /cannot be undone/i);
  card(doc, 'ORD-000001').querySelector('[data-action="keep-order"]').click();

  assert.ok(cancelButton(doc, 'ORD-000001'), 'back to the order');
  assert.equal(doc.activeElement, cancelButton(doc, 'ORD-000001'));
  assert.equal(calls.filter((c) => c.init.method === 'POST').length, 0);
});

test('a confirmed cancellation posts once, disables the buttons while pending and shows Cancelled', async () => {
  const deferred = createDeferred();
  const cancelUrl = `POST ${ORDERS_URL}/ORD-000001/cancel`;
  const { doc, app, calls } = await bootApp({
    [`GET ${ORDERS_URL}`]: () => ordersResponse([order()]),
    [cancelUrl]: () => deferred.promise
  });
  await app.loadOrders();

  cancelButton(doc, 'ORD-000001').click();
  const confirm = card(doc, 'ORD-000001').querySelector('[data-action="confirm-cancel"]');
  confirm.click();
  confirm.click();
  assert.equal(keyCount(calls, cancelUrl), 1, 'a double click sends one request');
  assert.equal(confirm.disabled, true);
  assert.equal(card(doc, 'ORD-000001').querySelector('[data-action="keep-order"]').disabled, true);

  deferred.resolve(jsonResponse(order({ status: 'CANCELLED', canCancel: false })));
  await settle();

  const text = card(doc, 'ORD-000001').textContent;
  assert.match(text, /Cancelled/);
  assert.equal(cancelButton(doc, 'ORD-000001'), null);
  assert.match(doc.getElementById('live-status').textContent, /Order ORD-000001 was cancelled/);
  assert.equal(doc.activeElement, card(doc, 'ORD-000001').querySelector('h3'), 'focus stays on the order');
});

test('a cancellation after the cutoff shows the server message and refreshes the order', async () => {
  let list = ordersResponse([order()]);
  const { doc, app, calls } = await bootApp({
    [`GET ${ORDERS_URL}`]: () => list,
    [`POST ${ORDERS_URL}/ORD-000001/cancel`]: () => jsonResponse({
      code: 'CANCELLATION_NOT_ALLOWED',
      message: 'Online cancellation has closed. Please call the store.'
    }, 409)
  });
  await app.loadOrders();
  list = ordersResponse([order({ canCancel: false })]);

  cancelButton(doc, 'ORD-000001').click();
  card(doc, 'ORD-000001').querySelector('[data-action="confirm-cancel"]').click();
  await settle();

  assert.equal(ordersError(doc).hidden, false);
  assert.equal(ordersError(doc).getAttribute('role'), 'alert');
  assert.match(ordersError(doc).textContent, /Online cancellation has closed\. Please call the store\./);
  assert.equal(keyCount(calls, `GET ${ORDERS_URL}`), 2, 'the order is refreshed');
  assert.match(card(doc, 'ORD-000001').textContent, /Placed/);
  assert.equal(cancelButton(doc, 'ORD-000001'), null);
});

test('a 404 on cancel rechecks the session: expired asks to sign in, otherwise order not found', async () => {
  let list = ordersResponse([order()]);
  const { doc, app } = await bootApp({
    [`GET ${ORDERS_URL}`]: () => list,
    [`POST ${ORDERS_URL}/ORD-000001/cancel`]: () => jsonResponse({ code: 'ORDER_NOT_FOUND', message: 'Order not found.' }, 404)
  });

  await app.loadOrders();
  list = jsonResponse({ code: 'AUTH_REQUIRED', message: 'Sign in.' }, 401);
  cancelButton(doc, 'ORD-000001').click();
  card(doc, 'ORD-000001').querySelector('[data-action="confirm-cancel"]').click();
  await settle();
  assert.match(region(doc).textContent, /Sign in to see your orders/);
  assert.match(ordersError(doc).textContent, /signed out|sign in again/i);

  list = ordersResponse([order()]);
  await app.loadOrders();
  cancelButton(doc, 'ORD-000001').click();
  card(doc, 'ORD-000001').querySelector('[data-action="confirm-cancel"]').click();
  await settle();
  assert.match(ordersError(doc).textContent, /could not find order ORD-000001/i);
  assert.match(card(doc, 'ORD-000001').textContent, /Placed/, 'the status is not changed on a 404');
});

test('a lost cancel response keeps the status, says the outcome is unknown and refreshes', async () => {
  const { doc, app, calls } = await bootApp({
    [`GET ${ORDERS_URL}`]: () => ordersResponse([order()]),
    [`POST ${ORDERS_URL}/ORD-000001/cancel`]: () => Promise.reject(new Error('offline'))
  });
  await app.loadOrders();

  cancelButton(doc, 'ORD-000001').click();
  card(doc, 'ORD-000001').querySelector('[data-action="confirm-cancel"]').click();
  await settle();

  assert.match(ordersError(doc).textContent, /could not confirm the cancellation/i);
  assert.match(ordersError(doc).textContent, /check the status below/i);
  assert.equal(keyCount(calls, `GET ${ORDERS_URL}`), 2);
  assert.ok(cancelButton(doc, 'ORD-000001'), 'trying again is safe: a repeat cancellation returns 200');
});

// #51: report a cancellation only when a response or a refresh confirms it.
test('a 200 without a cancelled order in the body is confirmed only by the refreshed list', async () => {
  let list = ordersResponse([order()]);
  const { doc, app, calls } = await bootApp({
    [`GET ${ORDERS_URL}`]: () => list,
    [`POST ${ORDERS_URL}/ORD-000001/cancel`]: () => jsonResponse({})
  });
  await app.loadOrders();

  cancelButton(doc, 'ORD-000001').click();
  card(doc, 'ORD-000001').querySelector('[data-action="confirm-cancel"]').click();
  await settle();

  assert.equal(keyCount(calls, `GET ${ORDERS_URL}`), 2, 'the list is refreshed to find the outcome');
  assert.match(card(doc, 'ORD-000001').textContent, /Placed/);
  assert.doesNotMatch(doc.getElementById('live-status').textContent, /was cancelled/);
  assert.match(ordersError(doc).textContent, /could not confirm the cancellation of order ORD-000001/i);
});

test('a 200 without a usable body is confirmed when the refreshed list shows the order cancelled', async () => {
  let list = ordersResponse([order()]);
  const { doc, app } = await bootApp({
    [`GET ${ORDERS_URL}`]: () => list,
    [`POST ${ORDERS_URL}/ORD-000001/cancel`]: () => jsonResponse({})
  });
  await app.loadOrders();
  list = ordersResponse([order({ status: 'CANCELLED', canCancel: false })]);

  cancelButton(doc, 'ORD-000001').click();
  card(doc, 'ORD-000001').querySelector('[data-action="confirm-cancel"]').click();
  await settle();

  assert.match(card(doc, 'ORD-000001').textContent, /Cancelled/);
  assert.match(doc.getElementById('live-status').textContent, /Order ORD-000001 was cancelled/);
  assert.equal(ordersError(doc).hidden, true);
});

test('a 404 whose session recheck fails says the check failed and offers a retry', async () => {
  let list = ordersResponse([order()]);
  const { doc, app } = await bootApp({
    [`GET ${ORDERS_URL}`]: () => list,
    [`POST ${ORDERS_URL}/ORD-000001/cancel`]: () => jsonResponse({ code: 'ORDER_NOT_FOUND', message: 'Order not found.' }, 404)
  });
  await app.loadOrders();
  list = jsonResponse({ code: 'UNAVAILABLE' }, 503);

  cancelButton(doc, 'ORD-000001').click();
  card(doc, 'ORD-000001').querySelector('[data-action="confirm-cancel"]').click();
  await settle();

  const message = ordersError(doc).textContent;
  assert.doesNotMatch(message, /could not find order/i, 'no result is implied');
  assert.doesNotMatch(message, /signed out/i);
  assert.match(message, /could not check order ORD-000001/i);
  assert.ok(region(doc).querySelector('[data-action="retry-orders"]'), 'a retry is offered');
});
