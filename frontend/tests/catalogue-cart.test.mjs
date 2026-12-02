import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import test from 'node:test';
import vm from 'node:vm';

const INDEX_HTML_URL = new URL('../index.html', import.meta.url);
const VOID_TAGS = new Set(['area', 'base', 'br', 'col', 'embed', 'hr', 'img', 'input', 'link', 'meta', 'param', 'source', 'track', 'wbr']);

function toCamelCase(str) {
  return str.replace(/-([a-z])/g, (_, ch) => ch.toUpperCase());
}

function toKebabCase(str) {
  return str.replace(/[A-Z]/g, (m) => `-${m.toLowerCase()}`);
}

class MockNode {
  constructor(nodeType, ownerDocument) {
    this.nodeType = nodeType;
    this.ownerDocument = ownerDocument;
    this.parentNode = null;
    this.childNodes = [];
  }
}

class MockTextNode extends MockNode {
  constructor(text, ownerDocument) {
    super(3, ownerDocument);
    this._data = String(text);
  }

  get textContent() {
    return this._data;
  }

  set textContent(val) {
    this._data = String(val ?? '');
  }
}

class MockElement extends MockNode {
  constructor(tagName, ownerDocument) {
    super(1, ownerDocument);
    this.tagName = String(tagName).toUpperCase();
    this._attrs = new Map();
    this._listeners = new Map();
    this.style = {};
    this._value = '';
    this._disabled = false;
    this.hidden = false;
    this.tabIndex = 0;
    this.dataset = new Proxy(
      {},
      {
        get: (_, prop) => {
          if (typeof prop !== 'string') return undefined;
          return this._attrs.get(`data-${toKebabCase(prop)}`);
        },
        set: (_, prop, val) => {
          if (typeof prop === 'string') {
            this.setAttribute(`data-${toKebabCase(prop)}`, String(val));
          }
          return true;
        },
        deleteProperty: (_, prop) => {
          if (typeof prop === 'string') {
            this.removeAttribute(`data-${toKebabCase(prop)}`);
          }
          return true;
        }
      }
    );
  }

  get id() {
    return this._attrs.get('id') || '';
  }

  set id(val) {
    this.setAttribute('id', String(val));
  }

  get className() {
    return this._attrs.get('class') || '';
  }

  set className(val) {
    this.setAttribute('class', String(val));
  }

  get htmlFor() {
    return this._attrs.get('for') || '';
  }

  set htmlFor(val) {
    this.setAttribute('for', String(val));
  }

  get type() {
    return this._attrs.get('type') || '';
  }

  set type(val) {
    this.setAttribute('type', String(val));
  }

  get disabled() {
    return this._disabled;
  }

  set disabled(val) {
    this._disabled = Boolean(val);
    if (this._disabled) {
      this._attrs.set('disabled', '');
    } else {
      this._attrs.delete('disabled');
    }
  }

  get value() {
    return this._value;
  }

  set value(val) {
    this._value = String(val ?? '');
  }

  get children() {
    return this.childNodes.filter((n) => n.nodeType === 1);
  }

  get textContent() {
    if (this.childNodes.length === 0) return '';
    return this.childNodes.map((n) => n.textContent).join('');
  }

  set textContent(val) {
    this.childNodes = [];
    const text = String(val ?? '');
    if (text.length > 0) {
      this.appendChild(this.ownerDocument.createTextNode(text));
    }
  }

  setAttribute(name, value) {
    const key = String(name).toLowerCase();
    const strVal = String(value ?? '');
    this._attrs.set(key, strVal);
    if (key === 'disabled') {
      this._disabled = true;
    } else if (key === 'hidden') {
      this.hidden = true;
    } else if (key === 'value') {
      this._value = strVal;
    } else if (key === 'tabindex') {
      this.tabIndex = Number(strVal);
    }
  }

  getAttribute(name) {
    const key = String(name).toLowerCase();
    if (!this._attrs.has(key)) return null;
    return this._attrs.get(key);
  }

  hasAttribute(name) {
    return this._attrs.has(String(name).toLowerCase());
  }

  removeAttribute(name) {
    const key = String(name).toLowerCase();
    this._attrs.delete(key);
    if (key === 'disabled') {
      this._disabled = false;
    } else if (key === 'hidden') {
      this.hidden = false;
    }
  }

  appendChild(node) {
    if (node.parentNode) {
      node.parentNode.removeChild(node);
    }
    node.parentNode = this;
    this.childNodes.push(node);
    return node;
  }

  removeChild(node) {
    const idx = this.childNodes.indexOf(node);
    if (idx !== -1) {
      this.childNodes.splice(idx, 1);
      node.parentNode = null;
    }
    return node;
  }

  append(...nodes) {
    for (const item of nodes) {
      if (typeof item === 'string') {
        this.appendChild(this.ownerDocument.createTextNode(item));
      } else if (item) {
        this.appendChild(item);
      }
    }
  }

  replaceChildren(...nodes) {
    for (const child of [...this.childNodes]) {
      child.parentNode = null;
    }
    this.childNodes = [];
    this.append(...nodes);
  }

  addEventListener(type, fn) {
    if (!this._listeners.has(type)) {
      this._listeners.set(type, []);
    }
    this._listeners.get(type).push(fn);
  }

  removeEventListener(type, fn) {
    const list = this._listeners.get(type);
    if (!list) return;
    const idx = list.indexOf(fn);
    if (idx !== -1) list.splice(idx, 1);
  }

  dispatchEvent(event) {
    event.target = event.target ?? this;
    event.defaultPrevented = false;
    event.preventDefault = () => {
      event.defaultPrevented = true;
    };
    let current = this;
    while (current) {
      event.currentTarget = current;
      const listeners = current._listeners?.get(event.type) ?? [];
      for (const fn of [...listeners]) {
        fn.call(current, event);
      }
      if (event.bubbles === false) break;
      current = current.parentNode;
    }
    return !event.defaultPrevented;
  }

  click() {
    if (this.disabled) return;
    this.dispatchEvent({ type: 'click', bubbles: true });
  }

  focus() {
    this.ownerDocument.activeElement = this;
  }

  querySelectorAll(selector) {
    const rawTokens = selector.trim().replace(/\s*>\s*/g, ' > ').split(/\s+/);
    const results = [];
    const visit = (node) => {
      for (const child of node.children) {
        if (matchesCompoundChain(child, rawTokens)) {
          results.push(child);
        }
        visit(child);
      }
    };
    visit(this);
    return results;
  }

  querySelector(selector) {
    return this.querySelectorAll(selector)[0] ?? null;
  }
}

function matchesSimpleSelector(el, token) {
  let rest = token;
  const tagMatch = rest.match(/^[a-zA-Z0-9-]+/);
  if (tagMatch) {
    if (el.tagName !== tagMatch[0].toUpperCase()) return false;
    rest = rest.slice(tagMatch[0].length);
  }
  while (rest.length > 0) {
    if (rest.startsWith('#')) {
      const m = rest.match(/^#([a-zA-Z0-9_-]+)/);
      if (!m || el.id !== m[1]) return false;
      rest = rest.slice(m[0].length);
    } else if (rest.startsWith('.')) {
      const m = rest.match(/^\.([a-zA-Z0-9_-]+)/);
      if (!m) return false;
      const classes = el.className.split(/\s+/).filter(Boolean);
      if (!classes.includes(m[1])) return false;
      rest = rest.slice(m[0].length);
    } else if (rest.startsWith('[')) {
      const m = rest.match(/^\[([a-zA-Z0-9_-]+)(?:="([^"]*)")?\]/);
      if (!m) return false;
      const attrVal = el.getAttribute(m[1]);
      if (attrVal === null) return false;
      if (m[2] !== undefined && attrVal !== m[2]) return false;
      rest = rest.slice(m[0].length);
    } else {
      return false;
    }
  }
  return true;
}

function matchesCompoundChain(el, tokens) {
  if (!matchesSimpleSelector(el, tokens[tokens.length - 1])) return false;
  let current = el.parentNode;
  for (let i = tokens.length - 2; i >= 0; i -= 1) {
    if (tokens[i] === '>') {
      i -= 1;
      if (!current || current.nodeType !== 1 || !matchesSimpleSelector(current, tokens[i])) return false;
      current = current.parentNode;
    } else {
      while (current && current.nodeType === 1 && !matchesSimpleSelector(current, tokens[i])) {
        current = current.parentNode;
      }
      if (!current || current.nodeType !== 1) return false;
      current = current.parentNode;
    }
  }
  return true;
}

class MockDocument {
  constructor(bodyHtml) {
    this.readyState = 'complete';
    this.activeElement = null;
    this._listeners = new Map();
    this.body = new MockElement('body', this);
    this.documentElement = new MockElement('html', this);
    this.documentElement.appendChild(this.body);
    populateFromHtml(this, this.body, bodyHtml);
  }

  createElement(tag) {
    return new MockElement(tag, this);
  }

  createTextNode(text) {
    return new MockTextNode(text, this);
  }

  getElementById(id) {
    return this.body.querySelector(`#${id}`);
  }

  querySelector(selector) {
    return this.body.querySelector(selector);
  }

  querySelectorAll(selector) {
    return this.body.querySelectorAll(selector);
  }

  addEventListener(type, fn) {
    if (!this._listeners.has(type)) this._listeners.set(type, []);
    this._listeners.get(type).push(fn);
  }

  dispatchEvent(event) {
    const list = this._listeners.get(event.type) ?? [];
    for (const fn of [...list]) fn(event);
  }
}

function parseAttributes(attrString, el) {
  const attrRegex = /([a-zA-Z0-9_-]+)(?:\s*=\s*"([^"]*)"|\s*=\s*'([^']*)')?/g;
  let match;
  while ((match = attrRegex.exec(attrString)) !== null) {
    const [, name, dbl, sgl] = match;
    el.setAttribute(name, dbl ?? sgl ?? '');
  }
}

function populateFromHtml(doc, root, html) {
  const cleaned = html.replace(/<script\b[^>]*>[\s\S]*?<\/script>/gi, '');
  const tokenRegex = /<!--[\s\S]*?-->|<\/?([a-zA-Z0-9-]+)([^>]*)>|([^<]+)/g;
  const stack = [root];
  let match;
  while ((match = tokenRegex.exec(cleaned)) !== null) {
    if (match[0].startsWith('<!--')) continue;
    if (match[3] !== undefined) {
      const text = match[3].replace(/\s+/g, ' ');
      if (text.trim().length > 0) {
        stack[stack.length - 1].appendChild(doc.createTextNode(text));
      }
      continue;
    }
    const isClosing = match[0].startsWith('</');
    const tag = match[1].toLowerCase();
    if (isClosing) {
      while (stack.length > 1 && stack[stack.length - 1].tagName.toLowerCase() !== tag) {
        stack.pop();
      }
      if (stack.length > 1) stack.pop();
      continue;
    }
    const el = doc.createElement(tag);
    parseAttributes(match[2] || '', el);
    stack[stack.length - 1].appendChild(el);
    if (!VOID_TAGS.has(tag) && !match[2].trim().endsWith('/')) {
      stack.push(el);
    }
  }
}

function createDeferred() {
  let resolve;
  let reject;
  const promise = new Promise((res, rej) => {
    resolve = res;
    reject = rej;
  });
  return { promise, resolve, reject };
}

function jsonResponse(data, status = 200) {
  return {
    ok: status >= 200 && status < 300,
    status,
    async json() {
      return data;
    }
  };
}

function plain(value) {
  return JSON.parse(JSON.stringify(value));
}

async function loadFrontendHarness() {
  const html = await readFile(INDEX_HTML_URL, 'utf8');
  const scriptMatch = html.match(/<script\s+id="grocery-app-script">([\s\S]*?)<\/script>/);
  assert.ok(scriptMatch, 'index.html must include <script id="grocery-app-script">');
  const bodyMatch = html.match(/<body[^>]*>([\s\S]*?)<\/body>/i);
  assert.ok(bodyMatch, 'index.html must include a <body> element');

  const doc = new MockDocument(bodyMatch[1]);
  const context = vm.createContext({
    console,
    Intl,
    Number,
    String,
    Array,
    Object,
    Map,
    Set,
    Promise,
    Error,
    CustomEvent: class CustomEvent {
      constructor(type, init = {}) {
        this.type = type;
        this.detail = init.detail;
        this.bubbles = Boolean(init.bubbles);
      }
    },
    __GROCERY_TEST_MODE__: true
  });
  vm.runInContext(scriptMatch[1], context, { filename: 'frontend/index.html#grocery-app-script' });
  assert.ok(context.GroceryApp, 'script must expose globalThis.GroceryApp');
  return { html, doc, GroceryApp: context.GroceryApp };
}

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

test('cart aggregates repeated adds, respects 1..5 limits, and removes lines cleanly', async () => {
  const { doc, GroceryApp } = await loadFrontendHarness();
  const app = GroceryApp.createGroceryApp({
    document: doc,
    fetchImpl: async () => jsonResponse(SAMPLE_PRODUCTS)
  });
  await app.loadCatalogue();

  // Non-reservation notice (SRS A5) and dynamic CR-01 limit notice (1..5)
  assert.match(doc.body.textContent, /does not reserve stock/i);
  assert.match(doc.getElementById('cart-limit-note').textContent, /1 to 5/);

  // Add P1 twice -> aggregated single line with qty 2
  doc.querySelector('[data-action="add-to-cart"][data-product-id="P1"]').click();
  doc.querySelector('[data-action="add-to-cart"][data-product-id="P1"]').click();

  assert.equal(doc.querySelectorAll('#cart-list > li').length, 1);
  assert.deepEqual(plain(app.getCartPayload()), [{ productId: 'P1', quantity: 2 }]);
  assert.match(doc.getElementById('cart-region').textContent, /5\.00\s*TRY/);

  // Out-of-stock P2 cannot be added and reports INSUFFICIENT_STOCK without internal prefix
  app.addProduct('P2');
  assert.equal(doc.querySelectorAll('#cart-list > li').length, 1);
  const summary = doc.getElementById('cart-error-summary');
  assert.equal(summary.hidden, false);
  assert.equal(summary.getAttribute('data-error-code'), 'INSUFFICIENT_STOCK');
  assert.doesNotMatch(summary.textContent, /^OUT_OF_STOCK:/);

  // Unknown product triggers UNKNOWN_PRODUCT error code without mutating cart
  app.addProduct('UNKNOWN_ID');
  assert.equal(summary.hidden, false);
  assert.equal(summary.getAttribute('data-error-code'), 'UNKNOWN_PRODUCT');
  assert.doesNotMatch(summary.textContent, /^UNKNOWN_PRODUCT:/);
  assert.deepEqual(plain(app.getCartPayload()), [{ productId: 'P1', quantity: 2 }]);

  // Increment to 5 -> + button disables at 5 (CR-01)
  for (let i = 0; i < 3; i += 1) {
    doc.querySelector('#cart-list [data-action="increment"][data-product-id="P1"]').click();
  }
  assert.deepEqual(plain(app.getCartPayload()), [{ productId: 'P1', quantity: 5 }]);
  assert.equal(doc.querySelector('#cart-list [data-action="increment"][data-product-id="P1"]').disabled, true);

  // Decrement back to 1 -> - button disables at 1
  for (let i = 0; i < 4; i += 1) {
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

  for (const badValue of ['0', '-1', '1.5', '6', '', 'abc']) {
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
    assert.equal(inlineErr.getAttribute('data-error-code'), 'INVALID_QUANTITY');
    assert.match(inlineErr.textContent, /1.*5/);
    assert.doesNotMatch(inlineErr.textContent, /^INVALID_QUANTITY:/);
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
  assert.equal(app.getCartPayload().find((i) => i.productId === 'P1').quantity, 5);

  doc.querySelector('#cart-list [data-action="quantity-input"][data-product-id="P1"]').dispatchEvent({
    type: 'keydown',
    key: 'ArrowDown',
    bubbles: true
  });
  assert.equal(app.getCartPayload().find((i) => i.productId === 'P1').quantity, 4);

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

test('pressing product-card Add at quantity limit 5 preserves valid line, totals, and multi-product payload', async () => {
  const { doc, GroceryApp } = await loadFrontendHarness();
  const app = GroceryApp.createGroceryApp({
    document: doc,
    fetchImpl: async () => jsonResponse(SAMPLE_PRODUCTS)
  });
  await app.loadCatalogue();

  const addP1Btn = doc.querySelector('[data-action="add-to-cart"][data-product-id="P1"]');
  const addP3Btn = doc.querySelector('[data-action="add-to-cart"][data-product-id="P3"]');

  addP1Btn.click();
  app.setQuantityInput('P1', '5');
  addP3Btn.click();
  addP3Btn.click();

  // 6th add via product-card Add button at the CR-01 boundary
  addP1Btn.click();

  assert.deepEqual(plain(app.getCartPayload()), [
    { productId: 'P1', quantity: 5 },
    { productId: 'P3', quantity: 2 }
  ]);

  const p1Input = doc.querySelector('#cart-list [data-action="quantity-input"][data-product-id="P1"]');
  assert.equal(p1Input.value, '5');
  assert.notEqual(p1Input.getAttribute('aria-invalid'), 'true');
  assert.match(doc.querySelector('[data-line-total="P1"]').textContent, /12\.50\s*TRY/);
  assert.match(doc.querySelector('[data-cart-total-value]').textContent, /16\.10\s*TRY/);

  const summary = doc.getElementById('cart-error-summary');
  assert.equal(summary.hidden, false);
  assert.equal(summary.getAttribute('data-error-code'), 'INVALID_QUANTITY');
  assert.match(summary.textContent, /5/);
  assert.doesNotMatch(summary.textContent, /^INVALID_QUANTITY:/);
  assert.match(doc.getElementById('live-status').textContent, /5/);
});

test('catalogue and cart format prices using the configured currency minor-unit scale (JPY, KWD, TRY)', async () => {
  const { doc, GroceryApp } = await loadFrontendHarness();
  const app = GroceryApp.createGroceryApp({
    document: doc,
    fetchImpl: async () => jsonResponse({
      currency: 'JPY',
      products: [
        { productId: 'P01', name: 'Whole milk 1 L', unitPriceMinor: 4250, currency: 'JPY', inStock: true }
      ]
    })
  });
  await app.loadCatalogue();

  const card = doc.querySelector('[data-product-card="P01"]');
  assert.equal(card.querySelector('.product-price').textContent, '4250 JPY');
  assert.doesNotMatch(card.textContent, /42\.50\s*JPY/);

  const addBtn = doc.querySelector('[data-action="add-to-cart"][data-product-id="P01"]');
  addBtn.click();
  addBtn.click();

  const cartLine = doc.querySelector('#cart-list > li[data-product-id="P01"]');
  assert.match(cartLine.textContent, /4250\s*JPY each/);
  assert.match(doc.querySelector('[data-line-total="P01"]').textContent, /^8500\s*JPY$/);
  assert.match(doc.querySelector('[data-cart-total-value]').textContent, /^8500\s*JPY$/);

  assert.equal(GroceryApp.formatMoney(1250, 'KWD'), '1.250 KWD');
  assert.equal(GroceryApp.formatMoney(4250, 'TRY'), '42.50 TRY');
  assert.equal(GroceryApp.formatMoney(0, 'JPY'), '0 JPY');
});
