// Shared test harness for frontend/index.html: a minimal DOM mock and helpers
// that load the inline application script into an isolated VM context.
// Extracted unchanged from catalogue-cart.test.mjs (GDS-05) so GDS-07 tests can reuse it.
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import vm from 'node:vm';

export const INDEX_HTML_URL = new URL('../../index.html', import.meta.url);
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

  get checked() {
    return Boolean(this._checked);
  }

  set checked(val) {
    this._checked = Boolean(val);
  }

  get name() {
    return this._attrs.get('name') || '';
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
    } else if (key === 'checked') {
      this._checked = true;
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
    // Like a browser: clicking a radio checks it, unchecks its group and fires change.
    const isRadio = this.tagName === 'INPUT' && this.type === 'radio';
    const changed = isRadio && !this.checked;
    if (isRadio) {
      for (const other of this.ownerDocument.querySelectorAll('input')) {
        if (other !== this && other.type === 'radio' && other.name === this.name) {
          other.checked = false;
        }
      }
      this.checked = true;
    }
    this.dispatchEvent({ type: 'click', bubbles: true });
    if (changed) {
      this.dispatchEvent({ type: 'change', bubbles: true });
    }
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

export function createDeferred() {
  let resolve;
  let reject;
  const promise = new Promise((res, rej) => {
    resolve = res;
    reject = rej;
  });
  return { promise, resolve, reject };
}

export function jsonResponse(data, status = 200) {
  return {
    ok: status >= 200 && status < 300,
    status,
    async json() {
      return data;
    }
  };
}

export function plain(value) {
  return JSON.parse(JSON.stringify(value));
}

export async function loadFrontendHarness() {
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
