import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import test from 'node:test';
import {
  INDEX_HTML_URL,
  createDeferred,
  jsonResponse,
  loadFrontendHarness,
  plain
} from './support/dom-harness.mjs';

const SAMPLE_PRODUCTS = [
  { productId: 'P1', name: 'Organic Apples (1 kg)', unitPriceMinor: 250, currency: 'TRY', inStock: true, availableStock: 5 },
  { productId: 'P2', name: 'Sourdough Bread', unitPriceMinor: 425, currency: 'TRY', inStock: false, availableStock: 0 },
  { productId: 'P3', name: 'Whole Milk (1 L)', unitPriceMinor: 180, currency: 'TRY', inStock: true, availableStock: 12 }
];

test('markup exposes skip link, visible focus styles, no positive tabindex, and live regions', async () => {
  const html = await readFile(INDEX_HTML_URL, 'utf8');
  assert.match(html, /href="#catalogue-section"/);
  assert.match(html, /:focus-visible\s*\{[^}]*outline:/);
  assert.doesNotMatch(html, /tabindex\s*=\s*["']?[1-9]\d*/i);
  assert.match(html, /aria-live="polite"/);
  assert.match(html, /role="alert"/);
});

test('catalogue shows loading state while fetch is pending, then renders products without raw stock counts', async () => {
  const { doc, GroceryApp } = await loadFrontendHarness();
  const deferred = createDeferred();
  const app = GroceryApp.createGroceryApp({
    document: doc,
    fetchImpl: () => deferred.promise,
    apiUrl: '/api/products'
  });

  const loadPromise = app.loadCatalogue();
  const catalogueRegion = doc.getElementById('catalogue-region');
  assert.equal(catalogueRegion.getAttribute('aria-busy'), 'true');
  assert.match(catalogueRegion.textContent, /loading/i);

  deferred.resolve(jsonResponse({ products: SAMPLE_PRODUCTS }));
  await loadPromise;

  assert.notEqual(catalogueRegion.getAttribute('aria-busy'), 'true');
  const cards = doc.querySelectorAll('[data-product-card]');
  assert.equal(cards.length, 3);

  const applesCard = cards[0];
  assert.match(applesCard.textContent, /Organic Apples \(1 kg\)/);
  assert.match(applesCard.textContent, /2\.50\s*TRY/);
  assert.match(applesCard.textContent, /In stock/i);
  // SRS A6: catalogue shows in-stock / out-of-stock rather than exact unit counts
  assert.doesNotMatch(applesCard.textContent, /\b5\s*(left|units|in stock)/i);
  assert.equal(applesCard.querySelector('[data-action="add-to-cart"]').disabled, false);

  const breadCard = cards[1];
  assert.match(breadCard.textContent, /Out of stock/i);
  assert.equal(breadCard.querySelector('[data-action="add-to-cart"]').disabled, true);
});

test('catalogue handles empty response and recovers from API error via retry button', async () => {
  const { doc, GroceryApp } = await loadFrontendHarness();
  let attempt = 0;
  const app = GroceryApp.createGroceryApp({
    document: doc,
    fetchImpl: async () => {
      attempt += 1;
      if (attempt === 1) return jsonResponse([]);
      if (attempt === 2) return jsonResponse({ message: 'Server error' }, 500);
      return jsonResponse(SAMPLE_PRODUCTS);
    },
    apiUrl: '/api/products'
  });

  await app.loadCatalogue();
  const catalogueRegion = doc.getElementById('catalogue-region');
  assert.match(catalogueRegion.textContent, /no products|empty/i);
  assert.ok(catalogueRegion.querySelector('[role="status"]'));

  await app.loadCatalogue();
  const alertEl = catalogueRegion.querySelector('[role="alert"]');
  assert.ok(alertEl, 'API error must render role="alert"');
  assert.match(alertEl.textContent, /could not load|failed|error/i);
  const retryBtn = catalogueRegion.querySelector('[data-action="retry-catalogue"]');
  assert.ok(retryBtn, 'error state must expose a retry button');

  retryBtn.click();
  await new Promise((r) => setTimeout(r, 0));
  assert.equal(doc.querySelectorAll('[data-product-card]').length, 3);
});

test('cart aggregates repeated adds, respects 1..10 limits, and removes lines cleanly', async () => {
  const { doc, GroceryApp } = await loadFrontendHarness();
  const app = GroceryApp.createGroceryApp({
    document: doc,
    fetchImpl: async () => jsonResponse(SAMPLE_PRODUCTS)
  });
  await app.loadCatalogue();

  // Non-reservation notice (SRS A5)
  assert.match(doc.body.textContent, /does not reserve stock/i);

  // Add P1 twice -> aggregated single line with qty 2
  doc.querySelector('[data-action="add-to-cart"][data-product-id="P1"]').click();
  doc.querySelector('[data-action="add-to-cart"][data-product-id="P1"]').click();

  assert.equal(doc.querySelectorAll('#cart-list > li').length, 1);
  assert.deepEqual(plain(app.getCartPayload()), [{ productId: 'P1', quantity: 2 }]);
  assert.match(doc.getElementById('cart-region').textContent, /5\.00\s*TRY/);

  // Out-of-stock P2 cannot be added even via direct call
  app.addProduct('P2');
  assert.equal(doc.querySelectorAll('#cart-list > li').length, 1);

  // Unknown product triggers UNKNOWN_PRODUCT error without mutating cart
  app.addProduct('UNKNOWN_ID');
  const summary = doc.getElementById('cart-error-summary');
  assert.equal(summary.hidden, false);
  assert.match(summary.textContent, /UNKNOWN_PRODUCT/);
  assert.deepEqual(plain(app.getCartPayload()), [{ productId: 'P1', quantity: 2 }]);

  // Increment to 10 -> + button disables at 10
  for (let i = 0; i < 8; i += 1) {
    doc.querySelector('#cart-list [data-action="increment"][data-product-id="P1"]').click();
  }
  assert.deepEqual(plain(app.getCartPayload()), [{ productId: 'P1', quantity: 10 }]);
  assert.equal(doc.querySelector('#cart-list [data-action="increment"][data-product-id="P1"]').disabled, true);

  // Decrement back to 1 -> - button disables at 1
  for (let i = 0; i < 9; i += 1) {
    doc.querySelector('#cart-list [data-action="decrement"][data-product-id="P1"]').click();
  }
  assert.deepEqual(plain(app.getCartPayload()), [{ productId: 'P1', quantity: 1 }]);
  assert.equal(doc.querySelector('#cart-list [data-action="decrement"][data-product-id="P1"]').disabled, true);

  // Explicit remove clears the cart
  doc.querySelector('#cart-list [data-action="remove"][data-product-id="P1"]').click();
  assert.deepEqual(plain(app.getCartPayload()), []);
  assert.match(doc.getElementById('cart-region').textContent, /cart is empty/i);
});

test('invalid quantity inputs preserve raw text, associate accessible inline errors, and recover on correction', async () => {
  const { doc, GroceryApp } = await loadFrontendHarness();
  const app = GroceryApp.createGroceryApp({
    document: doc,
    fetchImpl: async () => jsonResponse(SAMPLE_PRODUCTS)
  });
  await app.loadCatalogue();

  app.addProduct('P1');

  for (const badValue of ['0', '-1', '1.5', '11', '', 'abc']) {
    const input = doc.querySelector('#cart-list [data-action="quantity-input"][data-product-id="P1"]');
    input.value = badValue;
    input.dispatchEvent({ type: 'input', bubbles: true });

    const updatedInput = doc.querySelector('#cart-list [data-action="quantity-input"][data-product-id="P1"]');
    assert.equal(updatedInput.value, badValue, `raw value "${badValue}" must be preserved for user correction`);
    assert.equal(updatedInput.getAttribute('aria-invalid'), 'true');
    const describedBy = updatedInput.getAttribute('aria-describedby');
    assert.ok(describedBy, 'invalid quantity input must reference inline error via aria-describedby');
    const inlineErr = doc.getElementById(describedBy);
    assert.ok(inlineErr);
    assert.equal(inlineErr.hidden, false);
    assert.match(inlineErr.textContent, /INVALID_QUANTITY/);
    assert.equal(doc.getElementById('cart-error-summary').hidden, false);
  }

  // Correct back to valid integer 3
  const input = doc.querySelector('#cart-list [data-action="quantity-input"][data-product-id="P1"]');
  input.value = '3';
  input.dispatchEvent({ type: 'input', bubbles: true });

  const cleanInput = doc.querySelector('#cart-list [data-action="quantity-input"][data-product-id="P1"]');
  assert.equal(cleanInput.value, '3');
  assert.notEqual(cleanInput.getAttribute('aria-invalid'), 'true');
  assert.deepEqual(plain(app.getCartPayload()), [{ productId: 'P1', quantity: 3 }]);
  assert.match(doc.getElementById('cart-region').textContent, /7\.50\s*TRY/);
  assert.equal(doc.getElementById('cart-error-summary').hidden, true);
});

test('quantity controls support labels, keyboard ArrowUp/ArrowDown/Home/End, and focus restoration on remove', async () => {
  const { doc, GroceryApp } = await loadFrontendHarness();
  const app = GroceryApp.createGroceryApp({
    document: doc,
    fetchImpl: async () => jsonResponse(SAMPLE_PRODUCTS)
  });
  await app.loadCatalogue();

  app.addProduct('P1');
  app.addProduct('P3');

  const inputP1 = doc.querySelector('#cart-list [data-action="quantity-input"][data-product-id="P1"]');
  const labelP1 = doc.querySelector(`label[for="${inputP1.id}"]`);
  assert.ok(labelP1, 'quantity input must have an associated <label for="...">');
  assert.match(labelP1.textContent, /Organic Apples/);

  const decBtn = doc.querySelector('#cart-list [data-action="decrement"][data-product-id="P1"]');
  const incBtn = doc.querySelector('#cart-list [data-action="increment"][data-product-id="P1"]');
  const remBtn = doc.querySelector('#cart-list [data-action="remove"][data-product-id="P1"]');
  assert.match(decBtn.getAttribute('aria-label') || '', /Organic Apples/);
  assert.match(incBtn.getAttribute('aria-label') || '', /Organic Apples/);
  assert.match(remBtn.getAttribute('aria-label') || '', /Organic Apples/);

  // Keyboard navigation on quantity input
  inputP1.dispatchEvent({ type: 'keydown', key: 'ArrowUp', bubbles: true });
  assert.equal(app.getCartPayload().find((i) => i.productId === 'P1').quantity, 2);

  doc.querySelector('#cart-list [data-action="quantity-input"][data-product-id="P1"]').dispatchEvent({
    type: 'keydown',
    key: 'End',
    bubbles: true
  });
  assert.equal(app.getCartPayload().find((i) => i.productId === 'P1').quantity, 10);

  doc.querySelector('#cart-list [data-action="quantity-input"][data-product-id="P1"]').dispatchEvent({
    type: 'keydown',
    key: 'ArrowDown',
    bubbles: true
  });
  assert.equal(app.getCartPayload().find((i) => i.productId === 'P1').quantity, 9);

  doc.querySelector('#cart-list [data-action="quantity-input"][data-product-id="P1"]').dispatchEvent({
    type: 'keydown',
    key: 'Home',
    bubbles: true
  });
  assert.equal(app.getCartPayload().find((i) => i.productId === 'P1').quantity, 1);

  // Removing P1 restores focus to remaining line P3's quantity input
  doc.querySelector('#cart-list [data-action="remove"][data-product-id="P1"]').click();
  assert.equal(doc.activeElement?.getAttribute('data-product-id'), 'P3');

  // Removing the last item P3 moves focus to #cart-empty or #cart-heading
  doc.querySelector('#cart-list [data-action="remove"][data-product-id="P3"]').click();
  assert.ok(
    doc.activeElement?.id === 'cart-empty' || doc.activeElement?.id === 'cart-heading',
    'removing last item should move focus to empty cart status or heading'
  );
});

test('edge cases: disables refresh while loading, deduplicates products, guards prices, handles network/JSON errors, and emits cart events', async () => {
  const { doc, GroceryApp } = await loadFrontendHarness();
  const deferred = createDeferred();
  let mode = 'deferred';
  const app = GroceryApp.createGroceryApp({
    document: doc,
    fetchImpl: async () => {
      if (mode === 'deferred') return deferred.promise;
      if (mode === 'reject') throw new Error('Network offline');
      return {
        ok: true,
        status: 200,
        async json() {
          throw new SyntaxError('Unexpected token');
        }
      };
    }
  });

  const reloadBtn = doc.getElementById('reload-catalogue-btn');
  const pendingLoad = app.loadCatalogue();
  assert.equal(reloadBtn.disabled, true);

  deferred.resolve(jsonResponse([
    { id: 'P10', name: 'Olive Oil', priceMinor: -100, currency: 'try', availableStock: 3 },
    { id: 'P10', name: 'Duplicate Olive Oil', priceMinor: 999, currency: 'try', availableStock: 1 }
  ]));
  await pendingLoad;

  assert.equal(reloadBtn.disabled, false);
  const cards = doc.querySelectorAll('[data-product-card]');
  assert.equal(cards.length, 1);
  assert.match(cards[0].textContent, /0\.00\s*TRY/);

  const cartEvents = [];
  doc.getElementById('app').addEventListener('grocery:cart-changed', (ev) => {
    cartEvents.push(plain(ev.detail.items));
  });
  app.addProduct('P10');
  assert.deepEqual(cartEvents, [[{ productId: 'P10', quantity: 1 }]]);

  mode = 'reject';
  await app.loadCatalogue();
  assert.ok(doc.getElementById('catalogue-region').querySelector('[role="alert"]'));

  mode = 'bad-json';
  await app.loadCatalogue();
  assert.ok(doc.getElementById('catalogue-region').querySelector('[role="alert"]'));
});

test('pressing product-card Add at quantity limit 10 preserves valid line, totals, and multi-product payload', async () => {
  const { doc, GroceryApp } = await loadFrontendHarness();
  const app = GroceryApp.createGroceryApp({
    document: doc,
    fetchImpl: async () => jsonResponse(SAMPLE_PRODUCTS)
  });
  await app.loadCatalogue();

  const addP1Btn = doc.querySelector('[data-action="add-to-cart"][data-product-id="P1"]');
  const addP3Btn = doc.querySelector('[data-action="add-to-cart"][data-product-id="P3"]');

  addP1Btn.click();
  app.setQuantityInput('P1', '10');
  addP3Btn.click();
  addP3Btn.click();

  // 11th add via product-card Add button at the boundary
  addP1Btn.click();

  assert.deepEqual(plain(app.getCartPayload()), [
    { productId: 'P1', quantity: 10 },
    { productId: 'P3', quantity: 2 }
  ]);

  const p1Input = doc.querySelector('#cart-list [data-action="quantity-input"][data-product-id="P1"]');
  assert.equal(p1Input.value, '10');
  assert.notEqual(p1Input.getAttribute('aria-invalid'), 'true');
  assert.match(doc.querySelector('[data-line-total="P1"]').textContent, /25\.00\s*TRY/);
  assert.match(doc.querySelector('[data-cart-total-value]').textContent, /28\.60\s*TRY/);

  const summary = doc.getElementById('cart-error-summary');
  assert.equal(summary.hidden, false);
  assert.match(summary.textContent, /INVALID_QUANTITY/);
  assert.match(summary.textContent, /10/);
  assert.match(doc.getElementById('live-status').textContent, /10/);
});
