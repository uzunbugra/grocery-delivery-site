// #71 (GDS-22): a confirmed cancellation reloads the delivery slots, so the freed place can be chosen.
// Requirements: SR-06, SR-10 and UR-06 in docs/SRS.md.
import assert from 'node:assert/strict';
import test from 'node:test';
import { createDeferred, jsonResponse, loadFrontendHarness } from './support/dom-harness.mjs';

const FREED = 'S-20261209-17';
const OTHER = 'S-20261209-18';

function slot(hour, available) {
  return {
    slotId: `S-20261209-${hour}`,
    start: `2026-12-09T${hour}:00:00+03:00`,
    end: `2026-12-09T${hour + 1}:00:00+03:00`,
    available
  };
}

function order(overrides = {}) {
  return {
    reference: 'ORD-000003',
    status: 'PLACED',
    createdAt: '2026-12-07T10:00:00+03:00',
    items: [{ productId: 'P01', name: 'Apples', quantity: 1, unitPriceMinor: 4250, lineTotalMinor: 4250 }],
    totalMinor: 4250,
    currency: 'TRY',
    slot: { slotId: FREED, start: '2026-12-09T17:00:00+03:00', end: '2026-12-09T18:00:00+03:00' },
    deliveryWindowEnded: false,
    cancellableUntil: '2026-12-09T16:00:00+03:00',
    canCancel: true,
    ...overrides
  };
}

const cancelled = () => order({ status: 'CANCELLED', canCancel: false });
const slotsResponse = (slots) => jsonResponse({ timeZone: 'Europe/Istanbul', slots });
const settle = () => new Promise((resolve) => setTimeout(resolve, 0));
const radio = (doc, slotId) => doc.getElementById(`slot-${slotId}`);
const label = (doc, slotId) => doc.querySelector(`label[for="slot-${slotId}"]`).textContent;
const status = (doc) => doc.getElementById('live-status').textContent;

// A server whose 17:00 window is full until ORD-000003 is cancelled.
// `cancel(server)` answers the cancel request; `slots(server)` can replace the slot answer.
async function bootApp({ cancel, slots } = {}) {
  const { doc, GroceryApp } = await loadFrontendHarness();
  const server = { order: order(), slotRequests: 0 };
  const app = GroceryApp.createGroceryApp({
    document: doc,
    now: () => Date.parse('2026-12-07T12:00:00+03:00'),
    setTimer: () => ({}),
    clearTimer: () => {},
    fetchImpl: async (url, init = {}) => {
      if (url === '/api/slots') {
        server.slotRequests += 1;
        if (slots) return slots(server);
        return slotsResponse([slot(17, server.order.status === 'CANCELLED'), slot(18, true)]);
      }
      if (url === '/api/orders' && (init.method || 'GET') === 'GET') return jsonResponse({ orders: [server.order] });
      if (url === '/api/orders/ORD-000003/cancel') {
        if (cancel) return cancel(server);
        server.order = cancelled();
        return jsonResponse(server.order);
      }
      return jsonResponse({ currency: 'TRY', products: [] });
    }
  });
  await app.loadSlots();
  await app.loadOrders();
  return { doc, app, server };
}

async function cancelOrder(doc) {
  const region = doc.getElementById('orders-region');
  region.querySelector('[data-action="cancel-order"]').click();
  region.querySelector('[data-action="confirm-cancel"]').click();
  await settle();
  await settle();
}

test('after a confirmed cancellation the freed window can be selected without Refresh slots', async () => {
  const { doc, app, server } = await bootApp();
  assert.equal(radio(doc, FREED).disabled, true, 'the window is full before the cancellation');

  await cancelOrder(doc);

  assert.equal(server.slotRequests, 2, 'the slots are reloaded once');
  assert.equal(radio(doc, FREED).disabled, false);
  assert.doesNotMatch(label(doc, FREED), /full/i);
  assert.match(status(doc), /Order ORD-000003 was cancelled/);
  const heading = doc.getElementById('orders-region').querySelector('[data-reference="ORD-000003"] h3');
  assert.equal(doc.activeElement === heading, true, 'focus stays on the order');

  radio(doc, FREED).click();
  assert.equal(app.getSelectedSlot(), FREED);
});

test('a cancellation confirmed only by the refreshed order list also reloads the slots', async () => {
  const { doc, server } = await bootApp({
    cancel: (s) => {
      s.order = cancelled();
      return jsonResponse({});
    }
  });

  await cancelOrder(doc);

  assert.equal(server.slotRequests, 2);
  assert.equal(radio(doc, FREED).disabled, false);
});

test('the chosen slot stays selected when the server still offers it', async () => {
  const { doc, app, server } = await bootApp();
  radio(doc, OTHER).click();

  await cancelOrder(doc);

  assert.equal(server.slotRequests, 2);
  assert.equal(app.getSelectedSlot(), OTHER);
  assert.equal(radio(doc, OTHER).checked, true);
  assert.equal(radio(doc, FREED).checked, false);
  assert.equal(doc.getElementById('slot-error').hidden, true);
});

test('a failed slot reload keeps the choice and the cancellation message', async () => {
  const { doc, app, server } = await bootApp({
    slots: (s) => (s.slotRequests === 1
      ? slotsResponse([slot(17, false), slot(18, true)])
      : jsonResponse({ code: 'UNAVAILABLE' }, 503))
  });
  radio(doc, OTHER).click();

  await cancelOrder(doc);

  assert.equal(server.slotRequests, 2);
  assert.match(status(doc), /Order ORD-000003 was cancelled/, 'the slot failure does not replace the result');
  assert.equal(app.getSelectedSlot(), OTHER);
  assert.match(doc.getElementById('slot-selection').textContent, /not rechecked/);
  const retry = doc.getElementById('slot-region').querySelector('[data-action="retry-slots"]');
  assert.equal(retry !== null, true, 'a retry is offered');
});

test('the slot list stays in place while it reloads after a cancellation', async () => {
  const reload = createDeferred();
  const { doc, app } = await bootApp({
    slots: (s) => (s.slotRequests === 1 ? slotsResponse([slot(17, false), slot(18, true)]) : reload.promise)
  });

  await cancelOrder(doc);

  // Replacing the list with "Loading…" would shrink the page and move the order on screen.
  assert.equal(radio(doc, FREED) !== null, true, 'the previous list is still shown');
  assert.equal(doc.getElementById('slot-region').getAttribute('aria-busy'), 'true');

  // A choice made meanwhile is checked against the new list.
  radio(doc, OTHER).click();
  reload.resolve(slotsResponse([slot(17, true), slot(18, false)]));
  await settle();

  assert.equal(doc.getElementById('slot-region').getAttribute('aria-busy'), null);
  assert.equal(radio(doc, FREED).disabled, false);
  assert.equal(app.getSelectedSlot(), null);
  assert.match(doc.getElementById('slot-error').textContent, /is now full/);
});

test('a cancellation that is not confirmed does not reload the slots', async () => {
  const { doc, server } = await bootApp({
    cancel: () => jsonResponse({ code: 'CANCELLATION_NOT_ALLOWED', message: 'Online cancellation has closed.' }, 409)
  });

  await cancelOrder(doc);

  assert.equal(server.slotRequests, 1);
  assert.equal(radio(doc, FREED).disabled, true);
});
