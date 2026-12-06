// Checkout follows the customer session (SR-14, SR-15), like My orders does in #61.
// Sign-out removes the delivery contact and the confirmation, and a late placement answer cannot restore them.
import assert from 'node:assert/strict';
import test from 'node:test';
import { createDeferred, jsonResponse, loadFrontendHarness } from './support/dom-harness.mjs';

const ADDRESS = 'Demo Sokak 10';
const PHONE = '0000000000';
const SLOT = { slotId: 'S-20261209-18', start: '2026-12-09T18:00:00+03:00', end: '2026-12-09T19:00:00+03:00' };
const ORDER = {
  reference: 'ORD-000001',
  status: 'PLACED',
  createdAt: '2026-12-09T15:00:00+03:00',
  items: [{ productId: 'P01', name: 'Apples', quantity: 1, unitPriceMinor: 4250, lineTotalMinor: 4250 }],
  totalMinor: 4250,
  currency: 'TRY',
  slot: SLOT,
  deliveryWindowEnded: false,
  cancellableUntil: '2026-12-09T17:00:00+03:00',
  canCancel: true
};

const settle = () => new Promise((resolve) => setTimeout(resolve, 0));

async function bootReadyCheckout(overrides = {}) {
  const { doc, GroceryApp } = await loadFrontendHarness();
  const routes = {
    'GET /api/products': () => jsonResponse({
      currency: 'TRY',
      products: [{ productId: 'P01', name: 'Apples', unitPriceMinor: 4250, currency: 'TRY', inStock: true }]
    }),
    'GET /api/slots': () => jsonResponse({ timeZone: 'Europe/Istanbul', slots: [{ ...SLOT, available: true }] }),
    'GET /api/orders': () => jsonResponse({ orders: [] }),
    'GET /api/session': () => jsonResponse({ username: 'demo-ada' }),
    'POST /api/orders': () => jsonResponse(ORDER, 201),
    'DELETE /api/session': () => ({ status: 204, ok: true }),
    ...overrides
  };
  const app = GroceryApp.createGroceryApp({
    document: doc,
    now: () => Date.parse('2026-12-09T15:00:00+03:00'),
    setTimer: () => 1,
    clearTimer: () => {},
    fetchImpl: async (url, init = {}) => routes[`${init.method || 'GET'} ${url}`](init)
  });
  await app.loadSession();
  await app.loadCatalogue();
  await app.loadSlots();
  app.addProduct('P01');
  app.selectSlot(SLOT.slotId);
  doc.getElementById('delivery-address').value = ADDRESS;
  doc.getElementById('delivery-phone').value = PHONE;
  return { doc, app };
}

async function signOut(doc) {
  doc.getElementById('session-sign-out').click();
  await settle();
  await settle();
}

async function submitSignIn(doc, username) {
  doc.getElementById('session-username').value = username;
  doc.getElementById('session-password').value = 'test';
  doc.getElementById('session-form').dispatchEvent({ type: 'submit', bubbles: true, preventDefault() {} });
  await settle();
  await settle();
}

function assertNoContactLeft(doc) {
  const confirmation = doc.getElementById('checkout-confirmation');
  assert.equal(confirmation.hidden, true, 'the confirmation is hidden');
  assert.equal(confirmation.textContent, '', 'the confirmation is empty');
  assert.equal(doc.getElementById('delivery-address').value, '', 'the address is cleared');
  assert.equal(doc.getElementById('delivery-phone').value, '', 'the phone is cleared');
}

test('sign-out clears the order confirmation and the delivery contact', async () => {
  const { doc, app } = await bootReadyCheckout();
  await app.placeOrder();
  assert.match(doc.getElementById('checkout-confirmation').textContent, /Demo Sokak 10/);

  await signOut(doc);

  assertNoContactLeft(doc);
});

for (const [name, answer] of [
  ['201', () => jsonResponse(ORDER, 201)],
  ['422', () => jsonResponse({
    code: 'INSUFFICIENT_STOCK',
    message: 'Review the order details and try again.',
    details: [{ code: 'INSUFFICIENT_STOCK', message: 'Reduce the apples.', productId: 'P01' }]
  }, 422)],
  ['503', () => jsonResponse({}, 503)]
]) {
  test(`a ${name} placement answer after sign-out does not change checkout`, async () => {
    const late = createDeferred();
    const { doc, app } = await bootReadyCheckout({ 'POST /api/orders': () => late.promise });
    const placing = app.placeOrder();

    await signOut(doc);
    late.resolve(answer());
    await placing;
    await settle();

    assertNoContactLeft(doc);
    assert.equal(doc.getElementById('checkout-error').hidden, true, 'no message from the previous session');
    assert.equal(doc.getElementById('checkout-section').getAttribute('aria-busy'), null, 'checkout is not left busy');
  });
}

test('details typed before signing in are kept through a failed and a successful sign-in', async () => {
  let accept = false;
  const { doc } = await bootReadyCheckout({
    'GET /api/session': () => jsonResponse({}, 401),
    'POST /api/session': () => (accept ? jsonResponse({ username: 'demo-ada' }) : jsonResponse({}, 401))
  });

  await submitSignIn(doc, 'demo-ada');
  accept = true;
  await submitSignIn(doc, 'demo-ada');

  assert.equal(doc.getElementById('delivery-address').value, ADDRESS);
  assert.equal(doc.getElementById('delivery-phone').value, PHONE);
});
