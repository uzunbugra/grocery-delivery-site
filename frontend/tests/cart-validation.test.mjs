// GDS-07: show server cart validation results in the cart.
// Requirements: UR-03, SR-05 and DT-01 in docs/SRS.md; API contract in docs/CART_VALIDATION.md.
// Client expectations: interview of 2026-12-01, questions 7 and 16 (docs/STAKEHOLDERS.md, section 7.3).
import assert from 'node:assert/strict';
import test from 'node:test';
import { createDeferred, jsonResponse, loadFrontendHarness, plain } from './support/dom-harness.mjs';

const PRODUCTS = [
  { productId: 'P1', name: 'Whole milk 1 L', unitPriceMinor: 4250, currency: 'TRY', inStock: true },
  { productId: 'P2', name: 'Sourdough bread', unitPriceMinor: 3000, currency: 'TRY', inStock: true }
];

const VALIDATE_URL = '/api/cart/validate';

function validResponse(items) {
  const lines = items.map((item) => {
    const product = PRODUCTS.find((p) => p.productId === item.productId);
    return { ...item, lineTotalMinor: product.unitPriceMinor * item.quantity };
  });
  const totalMinor = lines.reduce((sum, line) => sum + line.lineTotalMinor, 0);
  return jsonResponse({ valid: true, currency: 'TRY', totalMinor, items: lines });
}

function rejection(code, message, productId, status = 422) {
  const error = { code, message };
  if (productId) error.productId = productId;
  return jsonResponse({ valid: false, currency: 'TRY', totalMinor: 0, items: [], error }, status);
}

// Boots the app with a catalogue and a programmable validation endpoint.
// `respond(body, init)` returns the validation response (or a promise of one).
async function bootApp(respond) {
  const { doc, GroceryApp } = await loadFrontendHarness();
  const calls = [];
  const app = GroceryApp.createGroceryApp({
    document: doc,
    fetchImpl: async (url, init = {}) => {
      if (url === VALIDATE_URL) {
        calls.push({ url, init, body: JSON.parse(init.body) });
        return respond(JSON.parse(init.body), init);
      }
      return jsonResponse({ currency: 'TRY', products: PRODUCTS });
    }
  });
  await app.loadCatalogue();
  return { doc, app, calls };
}

const checkButton = (doc) => doc.getElementById('validate-cart-btn');
const resultRegion = (doc) => doc.getElementById('cart-validation-result');
const errorSummary = (doc) => doc.getElementById('cart-error-summary');
const qtyInput = (doc, pid) => doc.getElementById(`qty-${pid}`);
const settle = () => new Promise((resolve) => setTimeout(resolve, 0));

test('markup offers a check-cart button and a polite live region for the result', async () => {
  const { doc } = await bootApp(() => validResponse([]));
  const button = checkButton(doc);
  assert.ok(button, 'cart must expose #validate-cart-btn');
  assert.equal(button.getAttribute('type'), 'button');
  assert.match(button.textContent, /check cart/i);
  assert.equal(button.disabled, true, 'checking an empty cart is not offered');

  const region = resultRegion(doc);
  assert.ok(region, 'cart must expose #cart-validation-result');
  assert.equal(region.getAttribute('role'), 'status');
  assert.equal(region.getAttribute('aria-live'), 'polite');
});

test('a valid cart posts the payload, shows a busy state, then confirms with the server total', async () => {
  const pending = createDeferred();
  const { doc, app, calls } = await bootApp(() => pending.promise);
  app.addProduct('P1');
  app.incrementQuantity('P1');
  app.addProduct('P2');
  assert.equal(checkButton(doc).disabled, false);

  const run = app.validateCart();
  assert.equal(calls.length, 1);
  assert.equal(calls[0].init.method, 'POST');
  assert.equal(calls[0].init.headers['Content-Type'], 'application/json');
  assert.deepEqual(calls[0].body, {
    items: [
      { productId: 'P1', quantity: 2 },
      { productId: 'P2', quantity: 1 }
    ]
  });
  assert.equal(checkButton(doc).disabled, true, 'no double submission while checking');
  assert.equal(doc.getElementById('cart-section').getAttribute('aria-busy'), 'true');
  assert.match(resultRegion(doc).textContent, /checking/i);

  pending.resolve(validResponse(calls[0].body.items));
  await run;

  assert.notEqual(doc.getElementById('cart-section').getAttribute('aria-busy'), 'true');
  assert.equal(checkButton(doc).disabled, false);
  const text = resultRegion(doc).textContent;
  assert.match(text, /cart is valid/i);
  assert.match(text, /115\.00\s*TRY/, 'total comes from the server response');
  assert.match(text, /not reserved/i, 'validation must not promise a reservation (A5)');
  assert.equal(resultRegion(doc).getAttribute('data-result'), 'valid');
  assert.equal(errorSummary(doc).hidden, true);
});

test('insufficient stock marks the affected line, keeps every quantity editable and moves focus there', async () => {
  const { doc, app } = await bootApp(() =>
    rejection('INSUFFICIENT_STOCK', 'Requested quantity exceeds available stock', 'P1'));
  app.addProduct('P1');
  app.setQuantityInput('P1', '4');
  app.addProduct('P2');

  await app.validateCart();

  const input = qtyInput(doc, 'P1');
  assert.equal(input.getAttribute('aria-invalid'), 'true');
  const errorId = input.getAttribute('aria-describedby');
  assert.ok(errorId, 'the input must reference its error message');
  const inline = doc.getElementById(errorId);
  assert.equal(inline.hidden, false);
  assert.match(inline.textContent, /not available/i);
  assert.match(inline.textContent, /reduce the quantity or remove/i);
  assert.equal(inline.getAttribute('data-error-code'), 'INSUFFICIENT_STOCK');
  assert.doesNotMatch(inline.textContent, /INSUFFICIENT_STOCK/, 'codes stay out of customer text');

  const summary = errorSummary(doc);
  assert.equal(summary.hidden, false);
  assert.equal(summary.getAttribute('role'), 'alert');
  assert.match(summary.textContent, /Whole milk 1 L/, 'the summary names the affected product');
  assert.equal(summary.getAttribute('data-error-code'), 'INSUFFICIENT_STOCK');

  assert.equal(input.value, '4', 'requested quantity is preserved');
  assert.equal(input.disabled, false, 'quantity stays editable');
  assert.equal(qtyInput(doc, 'P2').getAttribute('aria-invalid'), null, 'other lines are not marked');
  assert.deepEqual(plain(app.getCartPayload()), [
    { productId: 'P1', quantity: 4 },
    { productId: 'P2', quantity: 1 }
  ]);
  assert.equal(doc.activeElement, input, 'focus moves to the quantity that needs correcting');
  assert.doesNotMatch(resultRegion(doc).textContent, /cart is valid/i);
  assert.equal(resultRegion(doc).getAttribute('data-result'), 'invalid');
});

test('correcting the flagged line clears its server error so the customer can check again', async () => {
  let answer = rejection('INSUFFICIENT_STOCK', 'Requested quantity exceeds available stock', 'P1');
  const { doc, app, calls } = await bootApp(() => answer);
  app.addProduct('P1');
  app.setQuantityInput('P1', '4');
  await app.validateCart();
  assert.equal(qtyInput(doc, 'P1').getAttribute('aria-invalid'), 'true');

  app.decrementQuantity('P1');
  assert.equal(qtyInput(doc, 'P1').getAttribute('aria-invalid'), null);
  assert.equal(errorSummary(doc).hidden, true);
  assert.equal(resultRegion(doc).textContent.trim(), '', 'an outdated result is not shown');

  answer = validResponse([{ productId: 'P1', quantity: 3 }]);
  await app.validateCart();
  assert.equal(calls.at(-1).body.items[0].quantity, 3);
  assert.match(resultRegion(doc).textContent, /cart is valid/i);
});

test('any cart change after a successful check removes the outdated confirmation', async () => {
  const { doc, app } = await bootApp((body) => validResponse(body.items));
  app.addProduct('P1');
  await app.validateCart();
  assert.match(resultRegion(doc).textContent, /cart is valid/i);

  app.incrementQuantity('P1');
  assert.equal(resultRegion(doc).textContent.trim(), '');
  assert.equal(resultRegion(doc).getAttribute('data-result'), null);

  await app.validateCart();
  app.removeProduct('P1');
  assert.equal(resultRegion(doc).textContent.trim(), '');
  assert.equal(checkButton(doc).disabled, true, 'empty cart cannot be checked');
});

test('each documented rejection code gets an actionable message (DT-01)', async () => {
  const cases = [
    {
      response: rejection('INVALID_QUANTITY', 'Quantity must be an integer from 1 to 5', 'P2'),
      line: 'P2',
      expected: /whole number from 1 to 5/i
    },
    {
      response: rejection('UNKNOWN_PRODUCT', 'Unknown product', 'P2'),
      line: 'P2',
      expected: /no longer in the catalogue.*remove/i
    },
    {
      response: rejection('INVALID_CART', 'Cart must contain at least one item'),
      line: null,
      expected: /could not be checked/i
    },
    {
      response: rejection('SOMETHING_NEW', 'Server explanation for a new rule', null),
      line: null,
      expected: /Server explanation for a new rule/
    }
  ];

  for (const { response, line, expected } of cases) {
    const { doc, app } = await bootApp(() => response);
    app.addProduct('P1');
    app.addProduct('P2');
    await app.validateCart();

    assert.match(errorSummary(doc).textContent, expected);
    if (line) {
      const input = qtyInput(doc, line);
      assert.equal(input.getAttribute('aria-invalid'), 'true');
      assert.match(doc.getElementById(input.getAttribute('aria-describedby')).textContent, expected);
    } else {
      assert.equal(qtyInput(doc, 'P1').getAttribute('aria-invalid'), null);
      assert.equal(qtyInput(doc, 'P2').getAttribute('aria-invalid'), null);
    }
    assert.equal(doc.querySelectorAll('#cart-list > li').length, 2, 'the cart is never emptied by a rejection');
  }
});

test('transport failures show a retry message and keep the cart unchanged', async () => {
  const failures = [
    () => { throw new Error('network down'); },
    () => jsonResponse({ error: { code: 'INTERNAL' } }, 500),
    () => ({ ok: false, status: 502, async json() { throw new SyntaxError('not JSON'); } }),
    () => ({ ok: true, status: 200, async json() { throw new SyntaxError('not JSON'); } })
  ];

  for (const fail of failures) {
    const { doc, app } = await bootApp(fail);
    app.addProduct('P1');
    await app.validateCart();

    assert.match(errorSummary(doc).textContent, /could not check your cart.*try again/i);
    assert.equal(qtyInput(doc, 'P1').getAttribute('aria-invalid'), null, 'no line is blamed for a transport error');
    assert.deepEqual(plain(app.getCartPayload()), [{ productId: 'P1', quantity: 1 }]);
    assert.equal(checkButton(doc).disabled, false, 'the customer can retry');
    assert.notEqual(doc.getElementById('cart-section').getAttribute('aria-busy'), 'true');
  }
});

test('lines with an invalid local quantity are fixed first and nothing is sent', async () => {
  const { doc, app, calls } = await bootApp((body) => validResponse(body.items));
  app.addProduct('P1');
  app.addProduct('P2');
  app.setQuantityInput('P2', 'abc');

  await app.validateCart();

  assert.equal(calls.length, 0, 'an incomplete cart is not sent to the server');
  assert.match(errorSummary(doc).textContent, /fix the highlighted quantities/i);
  assert.equal(doc.activeElement, qtyInput(doc, 'P2'));
  assert.doesNotMatch(resultRegion(doc).textContent, /cart is valid/i);
});

test('a response for an older cart is ignored after the cart changes', async () => {
  const pending = createDeferred();
  const { doc, app } = await bootApp(() => pending.promise);
  app.addProduct('P1');

  const run = app.validateCart();
  app.incrementQuantity('P1');
  pending.resolve(validResponse([{ productId: 'P1', quantity: 1 }]));
  await run;
  await settle();

  assert.doesNotMatch(resultRegion(doc).textContent, /cart is valid/i);
  assert.equal(checkButton(doc).disabled, false);
  assert.notEqual(doc.getElementById('cart-section').getAttribute('aria-busy'), 'true');
});

test('clicking the check-cart button runs the validation', async () => {
  const { doc, app, calls } = await bootApp((body) => validResponse(body.items));
  app.addProduct('P1');
  checkButton(doc).click();
  await settle();
  assert.equal(calls.length, 1);
  assert.match(resultRegion(doc).textContent, /cart is valid/i);
});
