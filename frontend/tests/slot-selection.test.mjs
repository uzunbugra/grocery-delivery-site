// GDS-12: choose a delivery slot; a full slot is shown as unavailable.
// Requirements: UR-04, SR-06 and A3 in docs/SRS.md; API contract in docs/DELIVERY_SLOTS.md.
import assert from 'node:assert/strict';
import test from 'node:test';
import { createDeferred, jsonResponse, loadFrontendHarness } from './support/dom-harness.mjs';

const SLOTS_URL = '/api/slots';

function slot(day, hour, available = true) {
  const pad = (n) => String(n).padStart(2, '0');
  return {
    slotId: `S-202612${pad(day)}-${pad(hour)}`,
    start: `2026-12-${pad(day)}T${pad(hour)}:00:00+03:00`,
    end: `2026-12-${pad(day)}T${pad(hour + 1)}:00:00+03:00`,
    available
  };
}

const slotsResponse = (slots) => jsonResponse({ timeZone: 'Europe/Istanbul', slots });

// Boots the app; `respond()` answers each GET /api/slots (or returns a promise of an answer).
// The clock and timer are fake: `clock.now` is the current time, `clock.timers` the scheduled callbacks.
async function bootApp(respond) {
  const { doc, GroceryApp } = await loadFrontendHarness();
  const calls = [];
  const clock = { now: Date.parse('2026-12-03T12:00:00+03:00'), timers: [] };
  const app = GroceryApp.createGroceryApp({
    document: doc,
    now: () => clock.now,
    setTimer: (callback, delay) => {
      const timer = { callback, at: clock.now + delay, cleared: false };
      clock.timers.push(timer);
      return timer;
    },
    clearTimer: (timer) => { if (timer) timer.cleared = true; },
    fetchImpl: async (url, init = {}) => {
      if (url === SLOTS_URL) {
        calls.push({ url, init });
        return respond();
      }
      return jsonResponse({ currency: 'TRY', products: [] });
    }
  });
  return { doc, app, calls, clock };
}

// Moves the fake clock to `iso` and runs the timers that are due.
async function advanceTo(clock, iso) {
  clock.now = Date.parse(iso);
  for (const timer of clock.timers.filter((t) => !t.cleared && t.at <= clock.now)) {
    timer.cleared = true;
    timer.callback();
  }
  await new Promise((resolve) => setTimeout(resolve, 0));
}

const radio = (doc, slotId) => doc.getElementById(`slot-${slotId}`);
const labelFor = (doc, slotId) => doc.querySelector(`label[for="slot-${slotId}"]`);
const slotError = (doc) => doc.getElementById('slot-error');
const slotRegion = (doc) => doc.getElementById('slot-region');

test('slots are grouped by day as one radio group with a legend and labelled times', async () => {
  const { doc, app, calls } = await bootApp(() =>
    slotsResponse([slot(3, 18), slot(3, 19), slot(4, 10)]));

  await app.loadSlots();

  assert.equal(calls.length, 1);
  const section = doc.getElementById('slot-section');
  assert.ok(section, 'the cart must contain #slot-section');
  assert.match(section.textContent, /Delivery slot/);
  assert.match(section.textContent, /Istanbul time/i, 'the time zone is stated');

  const days = slotRegion(doc).querySelectorAll('fieldset');
  assert.equal(days.length, 2);
  assert.match(days[0].querySelector('legend').textContent, /Thursday 3 December/);
  assert.match(days[1].querySelector('legend').textContent, /Friday 4 December/);

  const input = radio(doc, 'S-20261203-18');
  assert.equal(input.getAttribute('type'), 'radio');
  assert.equal(input.getAttribute('name'), 'delivery-slot');
  assert.equal(input.value, 'S-20261203-18');
  assert.equal(input.disabled, false);
  assert.match(labelFor(doc, 'S-20261203-18').textContent, /18:00.19:00/);
  assert.equal(app.getSelectedSlot(), null, 'nothing is pre-selected');
});

test('a full slot is listed but cannot be chosen and says it is full', async () => {
  const { doc, app } = await bootApp(() =>
    slotsResponse([slot(3, 18, true), slot(3, 19, false)]));

  await app.loadSlots();

  const full = radio(doc, 'S-20261203-19');
  assert.equal(full.disabled, true);
  assert.match(labelFor(doc, 'S-20261203-19').textContent, /full/i, 'not by colour alone');
  assert.doesNotMatch(labelFor(doc, 'S-20261203-18').textContent, /full/i);

  full.click();
  assert.equal(full.checked, false);
  assert.equal(app.getSelectedSlot(), null, 'a full slot is never selected');
});

test('choosing an available slot selects it and confirms the choice', async () => {
  const { doc, app } = await bootApp(() => slotsResponse([slot(3, 18), slot(3, 19)]));
  await app.loadSlots();

  radio(doc, 'S-20261203-19').click();

  assert.equal(app.getSelectedSlot(), 'S-20261203-19');
  const confirmation = doc.getElementById('slot-selection');
  assert.equal(confirmation.getAttribute('role'), 'status');
  assert.match(confirmation.textContent, /Thursday 3 December, 19:00.20:00/);
});

test('a refresh keeps a chosen slot that is still free', async () => {
  const { doc, app } = await bootApp(() => slotsResponse([slot(3, 18), slot(3, 19)]));
  await app.loadSlots();
  radio(doc, 'S-20261203-18').click();

  await app.loadSlots();

  assert.equal(app.getSelectedSlot(), 'S-20261203-18');
  assert.equal(radio(doc, 'S-20261203-18').checked, true);
  assert.equal(slotError(doc).hidden, true);
});

test('when the chosen slot fills up, the choice is cleared with a reason', async () => {
  let answer = slotsResponse([slot(3, 18), slot(3, 19)]);
  const { doc, app } = await bootApp(() => answer);
  await app.loadSlots();
  radio(doc, 'S-20261203-18').click();

  answer = slotsResponse([slot(3, 18, false), slot(3, 19)]);
  await app.loadSlots();

  assert.equal(app.getSelectedSlot(), null);
  assert.equal(radio(doc, 'S-20261203-18').checked, false);
  assert.equal(slotError(doc).hidden, false);
  assert.equal(slotError(doc).getAttribute('role'), 'alert');
  assert.match(slotError(doc).textContent, /Thursday 3 December, 18:00.19:00 is now full/);
  assert.match(slotError(doc).textContent, /choose another slot/i);

  radio(doc, 'S-20261203-19').click();
  assert.equal(slotError(doc).hidden, true, 'choosing again clears the message');
});

test('when the chosen slot is no longer offered, the choice is cleared with a reason', async () => {
  let answer = slotsResponse([slot(3, 18), slot(3, 19)]);
  const { doc, app } = await bootApp(() => answer);
  await app.loadSlots();
  radio(doc, 'S-20261203-18').click();

  answer = slotsResponse([slot(3, 19)]);
  await app.loadSlots();

  assert.equal(app.getSelectedSlot(), null);
  assert.match(slotError(doc).textContent, /can no longer be booked/i);
});

test('while loading, refresh is disabled and the region is busy; failures offer a retry', async () => {
  let deferred = createDeferred();
  const { doc, app, calls } = await bootApp(() => deferred.promise);
  const refresh = doc.getElementById('reload-slots-btn');

  const pending = app.loadSlots();
  assert.equal(refresh.disabled, true);
  assert.equal(slotRegion(doc).getAttribute('aria-busy'), 'true');
  assert.match(slotRegion(doc).textContent, /Loading delivery slots/i);

  deferred.reject(new Error('offline'));
  await pending;
  assert.equal(refresh.disabled, false);
  assert.equal(slotRegion(doc).getAttribute('aria-busy'), null);
  assert.match(slotRegion(doc).textContent, /could not load delivery slots/i);

  deferred = createDeferred();
  deferred.resolve(slotsResponse([slot(3, 18)]));
  const retry = slotRegion(doc).querySelector('[data-action="retry-slots"]');
  assert.ok(retry, 'a retry button is offered');
  retry.click();
  await new Promise((resolve) => setTimeout(resolve, 0));
  assert.equal(calls.length, 2);
  assert.ok(radio(doc, 'S-20261203-18'));
});

test('an error status or malformed answer is a load failure, not an empty list', async () => {
  for (const answer of [jsonResponse({ error: 'boom' }, 500), jsonResponse({ slots: 'nope' })]) {
    const { doc, app } = await bootApp(() => answer);
    await app.loadSlots();
    assert.match(slotRegion(doc).textContent, /could not load delivery slots/i);
  }
});

test('no offered slots says so instead of showing an empty group', async () => {
  const { doc, app } = await bootApp(() => slotsResponse([]));
  await app.loadSlots();
  assert.match(slotRegion(doc).textContent, /No delivery slots are available today or in the next 2 days/i);
  assert.equal(slotRegion(doc).querySelectorAll('fieldset').length, 0);
});

test('a failed refresh keeps the chosen slot but says it was not rechecked', async () => {
  let fail = false;
  const { doc, app } = await bootApp(() => (fail ? jsonResponse({ error: 'boom' }, 500) : slotsResponse([slot(3, 18)])));
  await app.loadSlots();
  radio(doc, 'S-20261203-18').click();

  fail = true;
  await app.loadSlots();

  assert.equal(app.getSelectedSlot(), 'S-20261203-18', 'placement rechecks it, so the choice is kept');
  const status = doc.getElementById('slot-selection').textContent;
  assert.match(status, /Thursday 3 December, 18:00.19:00/);
  assert.match(status, /not rechecked/i);

  fail = false;
  await app.loadSlots();
  assert.doesNotMatch(doc.getElementById('slot-selection').textContent, /not rechecked/i,
    'a successful refresh confirms the choice again');
});

test('a chosen slot is cleared once it falls inside the one-hour lead time', async () => {
  let answer = slotsResponse([slot(3, 18), slot(3, 19)]);
  const { doc, app, calls, clock } = await bootApp(() => answer);
  await app.loadSlots();
  radio(doc, 'S-20261203-18').click();

  await advanceTo(clock, '2026-12-03T17:00:00+03:00');
  assert.equal(app.getSelectedSlot(), 'S-20261203-18', 'exactly one hour before is still bookable (SR-06)');

  answer = slotsResponse([slot(3, 19)]);
  await advanceTo(clock, '2026-12-03T17:00:01+03:00');
  assert.equal(app.getSelectedSlot(), null);
  assert.match(slotError(doc).textContent, /Thursday 3 December, 18:00.19:00 can no longer be booked/);
  assert.equal(calls.length, 2, 'the list is refreshed so the expired slot disappears');
  assert.equal(radio(doc, 'S-20261203-18'), null);
});

test('choosing another slot replaces the lead-time timer of the previous one', async () => {
  const { doc, app, clock } = await bootApp(() => slotsResponse([slot(3, 14), slot(3, 18)]));
  await app.loadSlots();
  radio(doc, 'S-20261203-14').click();
  radio(doc, 'S-20261203-18').click();

  await advanceTo(clock, '2026-12-03T13:00:01+03:00');
  assert.equal(app.getSelectedSlot(), 'S-20261203-18');
  assert.equal(slotError(doc).hidden, true);
});

// #48: SR-06 uses the server time. A browser clock that runs ahead must not clear a slot
// the server still offers; the refresh decides, and rechecks are at most once a minute.
test('when the browser clock is ahead, the server answer decides whether the choice stays', async () => {
  let answer = slotsResponse([slot(3, 18), slot(3, 19)]);
  const { doc, app, calls, clock } = await bootApp(() => answer);
  clock.now = Date.parse('2026-12-03T17:00:00+03:00');
  await app.loadSlots();
  radio(doc, 'S-20261203-18').click();

  await advanceTo(clock, '2026-12-03T17:00:01+03:00');
  assert.equal(calls.length, 2, 'the lead time triggers a refresh');
  assert.equal(app.getSelectedSlot(), 'S-20261203-18', 'the server still offers it (server time 16:59)');
  assert.equal(slotError(doc).hidden, true);
  assert.equal(radio(doc, 'S-20261203-18').checked, true);

  await advanceTo(clock, '2026-12-03T17:00:30+03:00');
  assert.equal(calls.length, 2, 'no tight refresh loop while the clocks disagree');

  answer = slotsResponse([slot(3, 19)]);
  await advanceTo(clock, '2026-12-03T17:01:01+03:00');
  assert.equal(calls.length, 3, 'rechecked a minute later');
  assert.equal(app.getSelectedSlot(), null);
  assert.match(slotError(doc).textContent, /Thursday 3 December, 18:00.19:00 can no longer be booked/);
});
