// GDS-24: on a phone the cart follows the whole catalogue, so the catalogue offers a link to it.
// The link's position (sticky, narrow screens only) is CSS and is checked in a browser.
import assert from 'node:assert/strict';
import test from 'node:test';
import { jsonResponse, loadFrontendHarness } from './support/dom-harness.mjs';

async function bootApp() {
  const { doc, GroceryApp } = await loadFrontendHarness();
  const app = GroceryApp.createGroceryApp({
    document: doc,
    fetchImpl: async () => jsonResponse({
      currency: 'TRY',
      products: [
        { productId: 'P01', name: 'Whole milk 1 L', unitPriceMinor: 4250, inStock: true },
        { productId: 'P02', name: 'Sourdough bread', unitPriceMinor: 6500, inStock: true }
      ]
    })
  });
  await app.loadCatalogue();
  return { doc, app };
}

const shortcut = (doc) => doc.getElementById('cart-shortcut');
const click = (doc, selector) => doc.querySelector(selector).click();
const add = (doc, id) => click(doc, `[data-action="add-to-cart"][data-product-id="${id}"]`);

test('the catalogue ends with a link that takes view and focus to the cart', async () => {
  const { doc } = await bootApp();

  const link = shortcut(doc);
  assert.equal(link !== null, true, 'the link exists');
  assert.equal(link.tagName, 'A');
  assert.equal(link.textContent, 'Go to cart');
  // Inside the catalogue: it can stick to the screen there and never covers the cart below.
  assert.equal(link.parentNode.id, 'catalogue-section');

  assert.equal(link.getAttribute('href'), '#cart-heading');
  assert.equal(doc.getElementById('cart-heading').getAttribute('tabindex'), '-1', 'the target can take focus');
});

test('the link shows how many items are in the cart', async () => {
  const { doc } = await bootApp();

  add(doc, 'P01');
  assert.equal(shortcut(doc).textContent, 'Go to cart (1 item)');

  add(doc, 'P01');
  add(doc, 'P02');
  assert.equal(shortcut(doc).textContent, 'Go to cart (3 items)');

  click(doc, '[data-action="decrement"][data-product-id="P01"]');
  assert.equal(shortcut(doc).textContent, 'Go to cart (2 items)');

  click(doc, '[data-action="remove"][data-product-id="P01"]');
  click(doc, '[data-action="remove"][data-product-id="P02"]');
  assert.equal(shortcut(doc).textContent, 'Go to cart', 'no count for an empty cart');
});

test('an invalid quantity is not counted', async () => {
  const { doc } = await bootApp();
  add(doc, 'P01');
  add(doc, 'P02');

  const input = doc.getElementById('qty-P01');
  input.value = '9';
  input.dispatchEvent({ type: 'input', bubbles: true });

  assert.equal(shortcut(doc).textContent, 'Go to cart (1 item)');
});
