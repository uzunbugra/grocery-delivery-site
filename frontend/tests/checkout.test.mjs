// GDS-11: Checkout submission, simulated order confirmation, and stale-availability recovery.
// Contract: docs/ORDERS_API.md (#46). Rules: SR-08, SR-09, SR-13, SR-15, UI-02, Q-04, NFR-03.
import assert from 'node:assert/strict';
import test from 'node:test';
import { createDeferred, jsonResponse, loadFrontendHarness, plain } from './support/dom-harness.mjs';

const CATALOGUE_URL = '/api/products';
const SLOTS_URL = '/api/slots';
const ORDERS_URL = '/api/orders';

const SAMPLE_PRODUCTS = {
  currency: 'TRY',
  products: [
    { productId: 'P01', name: 'Apples', unitPriceMinor: 4250, currency: 'TRY', inStock: true },
    { productId: 'P02', name: 'Milk', unitPriceMinor: 1800, currency: 'TRY', inStock: true }
  ]
};

const SAMPLE_SLOTS = {
  timeZone: 'Europe/Istanbul',
  slots: [
    {
      slotId: 'S-20261209-18',
      start: '2026-12-09T18:00:00+03:00',
      end: '2026-12-09T19:00:00+03:00',
      available: true
    },
    {
      slotId: 'S-20261209-19',
      start: '2026-12-09T19:00:00+03:00',
      end: '2026-12-09T20:00:00+03:00',
      available: true
    }
  ]
};

function placedOrder(overrides = {}) {
  return {
    reference: 'ORD-000001',
    status: 'PLACED',
    createdAt: '2026-12-09T16:30:00+03:00',
    items: [
      { productId: 'P01', name: 'Apples', quantity: 2, unitPriceMinor: 4250, lineTotalMinor: 8500 }
    ],
    totalMinor: 8500,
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

async function bootCheckoutApp(routes = {}) {
  const { doc, GroceryApp } = await loadFrontendHarness();
  const calls = [];
  const app = GroceryApp.createGroceryApp({
    document: doc,
    now: () => Date.parse('2026-12-09T15:00:00+03:00'),
    setTimer: () => 1,
    clearTimer: () => {},
    fetchImpl: async (url, init = {}) => {
      const key = `${init.method || 'GET'} ${url}`;
      calls.push({ key, init });
      if (routes[key]) return routes[key](init);
      if (key === `GET ${CATALOGUE_URL}`) return jsonResponse(SAMPLE_PRODUCTS);
      if (key === `GET ${SLOTS_URL}`) return jsonResponse(SAMPLE_SLOTS);
      if (key === `GET ${ORDERS_URL}`) return jsonResponse({ orders: [] });
      return jsonResponse({}, 404);
    }
  });
  await app.loadCatalogue();
  await app.loadSlots();
  return { doc, app, calls };
}

function setContact(doc, address = 'Demo Mahallesi, Ornek Sokak 10, Istanbul', phone = '0000000000') {
  const addrInput = doc.getElementById('delivery-address');
  const phoneInput = doc.getElementById('delivery-phone');
  addrInput.value = address;
  addrInput.dispatchEvent({ type: 'input', bubbles: true });
  phoneInput.value = phone;
  phoneInput.dispatchEvent({ type: 'input', bubbles: true });
}

const keyCount = (calls, key) => calls.filter((c) => c.key === key).length;

test('valid cart, slot and delivery contact submit POST /api/orders, show simulated confirmation, clear cart and refresh orders and slots', async () => {
  let ordersList = [];
  const { doc, app, calls } = await bootCheckoutApp({
    [`POST ${ORDERS_URL}`]: () => {
      ordersList = [placedOrder()];
      return jsonResponse(placedOrder(), 201);
    },
    [`GET ${ORDERS_URL}`]: () => jsonResponse({ orders: ordersList })
  });

  app.addProduct('P01');
  app.addProduct('P01');
  app.selectSlot('S-20261209-18');
  setContact(doc, 'Demo Mahallesi 10, Istanbul', '0500000000');

  const placeBtn = doc.getElementById('place-order-btn');
  assert.equal(placeBtn.disabled, false);
  placeBtn.click();
  await new Promise((r) => setTimeout(r, 0));

  const postCall = calls.find((c) => c.key === `POST ${ORDERS_URL}`);
  assert.ok(postCall, 'must submit POST /api/orders');
  assert.equal(postCall.init.headers['Content-Type'], 'application/json');
  assert.equal(postCall.init.cache, 'no-store');
  assert.equal(postCall.init.credentials, 'same-origin');
  assert.deepEqual(JSON.parse(postCall.init.body), {
    items: [{ productId: 'P01', quantity: 2 }],
    slotId: 'S-20261209-18',
    deliveryAddress: 'Demo Mahallesi 10, Istanbul',
    deliveryPhone: '0500000000'
  });

  const confirmation = doc.getElementById('checkout-confirmation');
  assert.equal(confirmation.hidden, false);
  assert.equal(confirmation.getAttribute('data-checkout-status'), 'confirmed');
  assert.equal(doc.activeElement?.id, 'checkout-confirmation');
  assert.match(confirmation.textContent, /ORD-000001/);
  assert.match(confirmation.textContent, /Placed/);
  assert.match(confirmation.textContent, /simulated/i);
  assert.match(confirmation.textContent, /85\.00 TRY/);
  assert.match(confirmation.textContent, /Wednesday 9 December, 18:00.19:00/);
  assert.match(confirmation.textContent, /Demo Mahallesi 10, Istanbul/);
  assert.match(confirmation.textContent, /0500000000/);

  assert.deepEqual(plain(app.getCartPayload()), []);
  assert.equal(app.getSelectedSlot(), null);
  assert.ok(keyCount(calls, `GET ${ORDERS_URL}`) >= 1, 'must refresh My orders');
  assert.ok(keyCount(calls, `GET ${SLOTS_URL}`) >= 2, 'must refresh delivery slots');
  assert.match(doc.getElementById('orders-region').textContent, /ORD-000001/);
});

test('stale availability (422 stock and slot details) preserves cart, highlights every affected line, refreshes slots, and allows retry', async () => {
  let postAttempt = 0;
  let slotsRefreshCount = 0;
  const { doc, app, calls } = await bootCheckoutApp({
    [`GET ${SLOTS_URL}`]: () => {
      slotsRefreshCount += 1;
      if (slotsRefreshCount === 1) return jsonResponse(SAMPLE_SLOTS);
      return jsonResponse({
        timeZone: 'Europe/Istanbul',
        slots: [
          { ...SAMPLE_SLOTS.slots[0], available: false },
          SAMPLE_SLOTS.slots[1]
        ]
      });
    },
    [`POST ${ORDERS_URL}`]: () => {
      postAttempt += 1;
      if (postAttempt === 1) {
        return jsonResponse({
          code: 'INSUFFICIENT_STOCK',
          message: 'Review the order details and try again.',
          details: [
            { code: 'INSUFFICIENT_STOCK', message: 'Reduce or remove the apples.', productId: 'P01' },
            { code: 'SLOT_UNAVAILABLE', message: 'The 18:00–19:00 slot is full.', slotId: 'S-20261209-18' }
          ]
        }, 422);
      }
      return jsonResponse(placedOrder({
        items: [
          { productId: 'P01', name: 'Apples', quantity: 1, unitPriceMinor: 4250, lineTotalMinor: 4250 },
          { productId: 'P02', name: 'Milk', quantity: 1, unitPriceMinor: 1800, lineTotalMinor: 1800 }
        ],
        totalMinor: 6050,
        slot: SAMPLE_SLOTS.slots[1]
      }), 201);
    }
  });

  app.addProduct('P01');
  app.addProduct('P01');
  app.addProduct('P02');
  app.selectSlot('S-20261209-18');
  setContact(doc, 'Demo Cadde 5', '05551112233');

  doc.getElementById('place-order-btn').click();
  await new Promise((r) => setTimeout(r, 0));

  // Cart & delivery contact are kept intact
  assert.deepEqual(plain(app.getCartPayload()), [
    { productId: 'P01', quantity: 2 },
    { productId: 'P02', quantity: 1 }
  ]);
  assert.equal(doc.getElementById('delivery-address').value, 'Demo Cadde 5');
  assert.equal(doc.getElementById('delivery-phone').value, '05551112233');

  // Affected line is highlighted and focused
  const p1Input = doc.getElementById('qty-P01');
  assert.equal(p1Input.getAttribute('aria-invalid'), 'true');
  const p1Error = doc.getElementById('qty-error-P01');
  assert.equal(p1Error.hidden, false);
  assert.match(p1Error.textContent, /Reduce or remove the apples\./);
  assert.equal(doc.activeElement?.id, 'qty-P01');

  // Slot error is shown and slots refreshed
  assert.match(doc.getElementById('slot-error').textContent, /18:00.*full/i);
  assert.ok(keyCount(calls, `GET ${SLOTS_URL}`) >= 2);

  // Checkout alert summary visible, confirmation hidden
  const checkoutError = doc.getElementById('checkout-error');
  assert.equal(checkoutError.hidden, false);
  assert.match(checkoutError.textContent, /Review the order details and try again\./);
  assert.match(checkoutError.textContent, /try again/i);
  assert.equal(doc.getElementById('checkout-confirmation').hidden, true);

  // Customer corrects quantity to 1, chooses available slot, and retries successfully
  app.setQuantityInput('P01', '1');
  app.selectSlot('S-20261209-19');
  doc.getElementById('place-order-btn').click();
  await new Promise((r) => setTimeout(r, 0));

  assert.equal(postAttempt, 2);
  assert.equal(doc.getElementById('checkout-confirmation').hidden, false);
  assert.match(doc.getElementById('checkout-confirmation').textContent, /60\.50 TRY/);
});

test('stale slot alone (422 SLOT_UNAVAILABLE) keeps cart intact, refreshes slots and supports choosing a new slot', async () => {
  let attempt = 0;
  const { doc, app, calls } = await bootCheckoutApp({
    [`POST ${ORDERS_URL}`]: () => {
      attempt += 1;
      if (attempt === 1) {
        return jsonResponse({
          code: 'SLOT_UNAVAILABLE',
          message: 'Review the order details and try again.',
          details: [
            { code: 'SLOT_UNAVAILABLE', message: 'The selected delivery window is no longer bookable.', slotId: 'S-20261209-18' }
          ]
        }, 422);
      }
      return jsonResponse(placedOrder({ slot: SAMPLE_SLOTS.slots[1] }), 201);
    }
  });

  app.addProduct('P01');
  app.selectSlot('S-20261209-18');
  setContact(doc);

  doc.getElementById('place-order-btn').click();
  await new Promise((r) => setTimeout(r, 0));

  assert.deepEqual(plain(app.getCartPayload()), [{ productId: 'P01', quantity: 1 }]);
  assert.match(doc.getElementById('slot-error').textContent, /no longer bookable/i);
  assert.ok(keyCount(calls, `GET ${SLOTS_URL}`) >= 2);
  assert.ok(
    doc.activeElement?.id === 'reload-slots-btn' || doc.activeElement?.name === 'delivery-slot',
    'focus should move to slot controls when only the slot failed'
  );

  app.selectSlot('S-20261209-19');
  doc.getElementById('place-order-btn').click();
  await new Promise((r) => setTimeout(r, 0));
  assert.equal(doc.getElementById('checkout-confirmation').hidden, false);
});

test('disables repeated submits while a placement request is pending (Q-04)', async () => {
  const deferred = createDeferred();
  const { doc, app, calls } = await bootCheckoutApp({
    [`POST ${ORDERS_URL}`]: () => deferred.promise
  });

  app.addProduct('P01');
  app.selectSlot('S-20261209-18');
  setContact(doc);

  const btn = doc.getElementById('place-order-btn');
  const firstPromise = app.placeOrder();
  assert.equal(btn.disabled, true);
  assert.equal(doc.getElementById('checkout-section').getAttribute('aria-busy'), 'true');

  btn.click();
  await app.placeOrder();
  assert.equal(keyCount(calls, `POST ${ORDERS_URL}`), 1);

  deferred.resolve(jsonResponse(placedOrder(), 201));
  await firstPromise;
  assert.equal(doc.getElementById('checkout-section').getAttribute('aria-busy'), null);
  assert.equal(doc.getElementById('checkout-confirmation').hidden, false);
});

test('lost response or server error (network reject / 500) keeps cart, shows unknown outcome without auto-retry, and refreshes My orders (Q-04)', async () => {
  const { doc, app, calls } = await bootCheckoutApp({
    [`POST ${ORDERS_URL}`]: async () => {
      throw new Error('Network timeout');
    },
    [`GET ${ORDERS_URL}`]: () => jsonResponse({ orders: [] })
  });

  app.addProduct('P01');
  app.selectSlot('S-20261209-18');
  setContact(doc);

  await app.placeOrder();

  assert.equal(keyCount(calls, `POST ${ORDERS_URL}`), 1, 'must never auto-retry placement');
  assert.equal(doc.getElementById('checkout-confirmation').hidden, true);
  const errEl = doc.getElementById('checkout-error');
  assert.equal(errEl.hidden, false);
  assert.equal(errEl.getAttribute('data-checkout-status'), 'unknown');
  assert.match(errEl.textContent, /not confirm|unknown|My orders/i);
  assert.deepEqual(plain(app.getCartPayload()), [{ productId: 'P01', quantity: 1 }]);
  assert.ok(keyCount(calls, `GET ${ORDERS_URL}`) >= 1, 'must refresh My orders after lost response');
});

test('unusable 201 body is treated as unknown outcome rather than confirmed success', async () => {
  const { doc, app, calls } = await bootCheckoutApp({
    [`POST ${ORDERS_URL}`]: () => jsonResponse({}, 201),
    [`GET ${ORDERS_URL}`]: () => jsonResponse({ orders: [] })
  });

  app.addProduct('P01');
  app.selectSlot('S-20261209-18');
  setContact(doc);

  await app.placeOrder();

  assert.equal(doc.getElementById('checkout-confirmation').hidden, true);
  const errEl = doc.getElementById('checkout-error');
  assert.equal(errEl.hidden, false);
  assert.equal(errEl.getAttribute('data-checkout-status'), 'unknown');
  assert.deepEqual(plain(app.getCartPayload()), [{ productId: 'P01', quantity: 1 }]);
  assert.ok(keyCount(calls, `GET ${ORDERS_URL}`) >= 1);
});

test('401 AUTH_REQUIRED keeps cart and contact details and prompts sign-in', async () => {
  const { doc, app } = await bootCheckoutApp({
    [`POST ${ORDERS_URL}`]: () => jsonResponse({ code: 'AUTH_REQUIRED', message: 'Sign in required.' }, 401)
  });

  app.addProduct('P01');
  app.selectSlot('S-20261209-18');
  setContact(doc, 'Demo Sokak 3', '05001234567');

  await app.placeOrder();

  assert.deepEqual(plain(app.getCartPayload()), [{ productId: 'P01', quantity: 1 }]);
  assert.equal(doc.getElementById('delivery-address').value, 'Demo Sokak 3');
  assert.equal(doc.getElementById('checkout-confirmation').hidden, true);
  const errEl = doc.getElementById('checkout-error');
  assert.equal(errEl.hidden, false);
  assert.match(errEl.textContent, /sign in/i);
});

test('blocks submission and marks accessible field errors when slot, local quantity, or delivery contact is missing or rejected (SR-15, NFR-03)', async () => {
  const { doc, app, calls } = await bootCheckoutApp({
    [`POST ${ORDERS_URL}`]: () => jsonResponse({
      code: 'INVALID_DELIVERY_DETAILS',
      message: 'Review the order details and try again.',
      details: [{ code: 'INVALID_DELIVERY_DETAILS', field: 'deliveryPhone', message: 'Enter a valid delivery phone.' }]
    }, 422)
  });

  app.addProduct('P01');

  // Missing slot -> blocked client-side
  setContact(doc);
  await app.placeOrder();
  assert.equal(keyCount(calls, `POST ${ORDERS_URL}`), 0);
  assert.equal(doc.getElementById('checkout-error').hidden, false);
  assert.match(doc.getElementById('checkout-error').textContent, /slot/i);

  // Missing delivery contact -> accessible inline errors, focus on #delivery-address
  app.selectSlot('S-20261209-18');
  setContact(doc, '', '   ');
  await app.placeOrder();
  assert.equal(keyCount(calls, `POST ${ORDERS_URL}`), 0);
  const addrInput = doc.getElementById('delivery-address');
  const phoneInput = doc.getElementById('delivery-phone');
  assert.equal(addrInput.getAttribute('aria-invalid'), 'true');
  assert.equal(phoneInput.getAttribute('aria-invalid'), 'true');
  assert.equal(doc.getElementById(addrInput.getAttribute('aria-describedby')).hidden, false);
  assert.equal(doc.getElementById(phoneInput.getAttribute('aria-describedby')).hidden, false);
  assert.equal(doc.activeElement?.id, 'delivery-address');

  // Typing clears inline field error
  setContact(doc, 'Demo Sokak 8', '05001234567');
  assert.notEqual(addrInput.getAttribute('aria-invalid'), 'true');
  assert.notEqual(phoneInput.getAttribute('aria-invalid'), 'true');

  // Server 422 INVALID_DELIVERY_DETAILS marks deliveryPhone
  await app.placeOrder();
  assert.equal(keyCount(calls, `POST ${ORDERS_URL}`), 1);
  assert.equal(phoneInput.getAttribute('aria-invalid'), 'true');
  assert.match(doc.getElementById('delivery-phone-error').textContent, /valid delivery phone/i);
  assert.equal(doc.activeElement?.id, 'delivery-phone');

  // Local invalid cart quantity blocks submission before POST
  app.setQuantityInput('P01', '9');
  await app.placeOrder();
  assert.equal(keyCount(calls, `POST ${ORDERS_URL}`), 1);
  assert.equal(doc.activeElement?.id, 'qty-P01');
});

test('cart and slot changes cannot unlock placement while a POST request is pending (#54)', async () => {
  const deferred = createDeferred();
  const { doc, app, calls } = await bootCheckoutApp({
    [`POST ${ORDERS_URL}`]: () => deferred.promise
  });

  app.addProduct('P01');
  app.selectSlot('S-20261209-18');
  setContact(doc);

  const btn = doc.getElementById('place-order-btn');
  const checkoutSection = doc.getElementById('checkout-section');
  const pending = app.placeOrder();

  assert.equal(btn.disabled, true);
  assert.equal(checkoutSection.getAttribute('aria-busy'), 'true');

  // Edit cart while POST /api/orders is pending
  app.addProduct('P02');
  app.setQuantityInput('P01', '2');
  assert.equal(btn.disabled, true, 'cart edits must not unlock Place order while pending');
  assert.equal(checkoutSection.getAttribute('aria-busy'), 'true');
  btn.click();
  await app.placeOrder();
  assert.equal(keyCount(calls, `POST ${ORDERS_URL}`), 1);

  // Change delivery slot while POST /api/orders is still pending
  app.selectSlot('S-20261209-19');
  assert.equal(btn.disabled, true, 'slot changes must not unlock Place order while pending');
  assert.equal(checkoutSection.getAttribute('aria-busy'), 'true');
  btn.click();
  await app.placeOrder();
  assert.equal(keyCount(calls, `POST ${ORDERS_URL}`), 1);

  deferred.resolve(jsonResponse(placedOrder(), 201));
  await pending;

  assert.equal(keyCount(calls, `POST ${ORDERS_URL}`), 1);
  assert.equal(doc.getElementById('checkout-confirmation').hidden, false);
});

test('deferred 201 clears only submitted items and preserves products added after submission (#57)', async () => {
  const deferred = createDeferred();
  const { doc, app } = await bootCheckoutApp({
    [`POST ${ORDERS_URL}`]: () => deferred.promise
  });

  app.addProduct('P01');
  app.selectSlot('S-20261209-18');
  setContact(doc);

  const pending = app.placeOrder();

  // Add P02 after placement was submitted
  app.addProduct('P02');

  deferred.resolve(jsonResponse(placedOrder({
    items: [{ productId: 'P01', name: 'Apples', quantity: 1, unitPriceMinor: 4250, lineTotalMinor: 4250 }],
    totalMinor: 4250
  }), 201));
  await pending;

  assert.equal(doc.getElementById('checkout-confirmation').hidden, false);
  assert.match(doc.getElementById('checkout-confirmation').textContent, /ORD-000001/);
  assert.deepEqual(plain(app.getCartPayload()), [{ productId: 'P02', quantity: 1 }]);
});

test('deferred 422 maps itemIndex against submitted cart so removing a line never marks a replacement product (#57)', async () => {
  const deferredFirst = createDeferred();
  const deferredSecond = createDeferred();
  let attempt = 0;
  const { doc, app } = await bootCheckoutApp({
    [`POST ${ORDERS_URL}`]: () => {
      attempt += 1;
      return attempt === 1 ? deferredFirst.promise : deferredSecond.promise;
    }
  });

  // Case A: remove P01 (submitted index 0) while pending; 422 for itemIndex 0 must NOT mark P02
  app.addProduct('P01');
  app.addProduct('P02');
  app.selectSlot('S-20261209-18');
  setContact(doc);

  const firstPending = app.placeOrder();
  app.removeProduct('P01');

  deferredFirst.resolve(jsonResponse({
    code: 'UNKNOWN_PRODUCT',
    message: 'Review the order details and try again.',
    details: [{ code: 'UNKNOWN_PRODUCT', message: 'Product P01 is no longer available.', itemIndex: 0 }]
  }, 422));
  await firstPending;

  assert.deepEqual(plain(app.getCartPayload()), [{ productId: 'P02', quantity: 1 }]);
  assert.notEqual(doc.getElementById('qty-P02').getAttribute('aria-invalid'), 'true');
  assert.equal(doc.getElementById('qty-error-P02').hidden, true);
  assert.equal(doc.getElementById('checkout-error').hidden, false);

  // Case B: add P01 before P02 or remove P01 from [P01, P02]; 422 for submitted index 1 marks P02
  app.removeProduct('P02');
  app.addProduct('P01');
  app.addProduct('P02');
  const secondPending = app.placeOrder();
  app.removeProduct('P01');

  deferredSecond.resolve(jsonResponse({
    code: 'INSUFFICIENT_STOCK',
    message: 'Review the order details and try again.',
    details: [{ code: 'INSUFFICIENT_STOCK', message: 'Reduce milk quantity.', itemIndex: 1 }]
  }, 422));
  await secondPending;

  assert.equal(doc.getElementById('qty-P02').getAttribute('aria-invalid'), 'true');
  assert.equal(doc.getElementById('qty-error-P02').hidden, false);
  assert.match(doc.getElementById('qty-error-P02').textContent, /Reduce milk quantity\./);
});

test('deferred 201 and 422 preserve a line removed and re-added while placement is pending (#57)', async () => {
  const deferredSuccess = createDeferred();
  const deferredReject = createDeferred();
  let attempt = 0;
  const { doc, app } = await bootCheckoutApp({
    [`POST ${ORDERS_URL}`]: () => {
      attempt += 1;
      return attempt === 1 ? deferredSuccess.promise : deferredReject.promise;
    }
  });

  // Case A: deferred 201 must preserve P01 when it was removed and re-added as a fresh line while pending
  app.addProduct('P01');
  app.selectSlot('S-20261209-18');
  setContact(doc);

  const firstPending = app.placeOrder();
  app.removeProduct('P01');
  app.addProduct('P01');

  deferredSuccess.resolve(jsonResponse(placedOrder({
    items: [{ productId: 'P01', name: 'Apples', quantity: 1, unitPriceMinor: 4250, lineTotalMinor: 4250 }],
    totalMinor: 4250
  }), 201));
  await firstPending;

  assert.equal(doc.getElementById('checkout-confirmation').hidden, false);
  assert.deepEqual(plain(app.getCartPayload()), [{ productId: 'P01', quantity: 1 }]);

  // Case B: deferred 422 must not mark the freshly re-added P01 line invalid
  app.selectSlot('S-20261209-18');
  const secondPending = app.placeOrder();
  app.removeProduct('P01');
  app.addProduct('P01');

  deferredReject.resolve(jsonResponse({
    code: 'INSUFFICIENT_STOCK',
    message: 'Review the order details and try again.',
    details: [{ code: 'INSUFFICIENT_STOCK', message: 'Reduce apples.', productId: 'P01' }]
  }, 422));
  await secondPending;

  assert.notEqual(doc.getElementById('qty-P01').getAttribute('aria-invalid'), 'true');
  assert.equal(doc.getElementById('qty-error-P01').hidden, true);
  assert.deepEqual(plain(app.getCartPayload()), [{ productId: 'P01', quantity: 1 }]);
});
