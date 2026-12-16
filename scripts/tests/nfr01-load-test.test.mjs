import assert from 'node:assert/strict';
import { mkdtempSync, readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { createServer } from 'node:http';
import os from 'node:os';
import path from 'node:path';
import { after, before, describe, test } from 'node:test';

import {
  CART_MIX, EXPECTED_PRODUCTS, MAX_QUANTITY, classify, main, parseArgs, percentile, summarize,
} from '../nfr01-load-test.mjs';

const fixture = fileURLToPath(new URL('../fixtures/nfr01-products-100.csv', import.meta.url));
const seedRows = (file) => readFileSync(file, 'utf8').split(/\r?\n/).filter((line) => /^P\d/.test(line));

describe('percentile', () => {
  test('uses the nearest-rank method', () => {
    const samples = Array.from({ length: 100 }, (_, i) => i + 1);
    assert.equal(percentile(samples, 95), 95);
    assert.equal(percentile(samples, 50), 50);
    assert.equal(percentile(samples, 100), 100);
    assert.equal(percentile([7, 3, 5], 95), 7);
    assert.equal(percentile([], 95), null);
  });
});

describe('classify', () => {
  test('separates business rejections from server errors', () => {
    assert.equal(classify('catalogue', 200, { products: [] }), 'ok');
    assert.equal(classify('catalogue', 404, null), 'unexpected');
    assert.equal(classify('cart_validation', 200, { valid: true }), 'ok');
    assert.equal(classify('cart_validation', 422, { valid: false, error: { code: 'INSUFFICIENT_STOCK' } }),
      'business_rejection');
    assert.equal(classify('cart_validation', 400, { valid: false, error: { code: 'INVALID_CART' } }), 'unexpected');
    assert.equal(classify('cart_validation', 503, null), 'server_error');
    assert.equal(classify('catalogue', null, null), 'server_error');
  });

  test('counts a response that does not match the cart\'s expected outcome as unexpected', () => {
    const invalidQuantity = { valid: false, error: { code: 'INVALID_QUANTITY' } };
    assert.equal(classify('cart_validation', 422, invalidQuantity, 'INVALID_QUANTITY'), 'business_rejection');
    assert.equal(classify('cart_validation', 422, invalidQuantity, 'ok'), 'unexpected');
    assert.equal(classify('cart_validation', 422, invalidQuantity, 'INSUFFICIENT_STOCK'), 'unexpected');
    assert.equal(classify('cart_validation', 200, { valid: true }, 'INVALID_QUANTITY'), 'unexpected');
    assert.equal(classify('cart_validation', 500, null, 'ok'), 'server_error');
  });
});

describe('workload (#38)', () => {
  test('the assessed run expects 100 products', () => {
    assert.equal(EXPECTED_PRODUCTS, 100);
    assert.equal(parseArgs([]).expectedProducts, 100);
    assert.equal(parseArgs(['--expected-products', '20']).expectedProducts, 20);
  });

  test('valid carts respect the five-unit cap per product, also across duplicate lines', () => {
    assert.equal(MAX_QUANTITY, 5);
    for (const cart of CART_MIX.filter((c) => c.expect === 'ok')) {
      const totals = {};
      for (const item of cart.items) totals[item.productId] = (totals[item.productId] ?? 0) + item.quantity;
      for (const [id, total] of Object.entries(totals)) {
        assert.ok(total >= 1 && total <= MAX_QUANTITY, `${id} totals ${total} in a valid cart`);
      }
    }
    assert.equal(CART_MIX.filter((c) => c.expect === 'ok').length, 8);
    assert.deepEqual(CART_MIX.filter((c) => c.expect !== 'ok').map((c) => c.expect),
      ['INSUFFICIENT_STOCK', 'INVALID_QUANTITY']);
  });

  test('the fixture has 100 unique products, keeps the original twenty products and covers every valid cart', () => {
    const rows = seedRows(fixture);
    const products = new Map(rows.map((row) => {
      const [id, , price, stock] = row.split(',');
      return [id, { price: Number(price), stock: Number(stock) }];
    }));
    assert.equal(rows.length, 100);
    assert.equal(products.size, 100);
    const packaged = fileURLToPath(new URL('../../src/main/resources/seed/products.csv', import.meta.url));
    assert.deepEqual(rows.slice(0, 20), seedRows(packaged).slice(0, 20));
    for (const cart of CART_MIX.filter((c) => c.expect === 'ok')) {
      for (const item of cart.items) {
        assert.ok(products.has(item.productId), `${item.productId} missing from the fixture`);
        assert.ok(products.get(item.productId).stock >= MAX_QUANTITY, `${item.productId} stock too low`);
      }
    }
    assert.equal(products.get('P10').stock, 0);
  });
});

describe('parseArgs', () => {
  test('defaults to the NFR-01 workload', () => {
    const options = parseArgs([]);
    assert.equal(options.requests, 1000);
    assert.equal(options.concurrency, 10);
    assert.equal(options.p95LimitMs, 500);
  });

  test('rejects unknown and invalid options', () => {
    assert.throws(() => parseArgs(['--nope', '1']), /Unknown option/);
    assert.throws(() => parseArgs(['--requests', '-1']), /non-negative integer/);
    assert.throws(() => parseArgs(['--concurrency', '0']), /at least 1/);
  });
});

describe('summarize', () => {
  test('fails when p95 exceeds the limit or a server error occurs', () => {
    const fast = Array.from({ length: 20 }, (_, i) => ({ latencyMs: 10, outcome: 'ok', errorCode: null, index: i }));
    assert.equal(summarize('catalogue', fast, 500).pass, true);
    const slow = fast.map((s) => ({ ...s, latencyMs: 600 }));
    assert.equal(summarize('catalogue', slow, 500).pass, false);
    const broken = [...fast.slice(1), { latencyMs: 10, outcome: 'server_error', errorCode: null, index: 99 }];
    assert.equal(summarize('catalogue', broken, 500).serverErrors, 1);
    assert.equal(summarize('catalogue', broken, 500).pass, false);
  });
});

describe('end to end against a stub service', () => {
  let server;
  let baseUrl;
  let failValidation = false;
  let productCount = 100;
  let wrongCode = false;
  const products = () => Array.from({ length: productCount },
    (_, i) => ({ productId: `P${String(i + 1).padStart(2, '0')}` }));

  before(async () => {
    server = createServer((req, res) => {
      let body = '';
      req.on('data', (chunk) => { body += chunk; });
      req.on('end', () => {
        res.setHeader('Content-Type', 'application/json');
        if (req.url === '/api/products') {
          res.end(JSON.stringify({ currency: 'TRY', products: products() }));
        } else if (req.url === '/api/cart/validate') {
          if (failValidation) {
            res.statusCode = 500;
            res.end('{}');
            return;
          }
          const items = JSON.parse(body).items;
          const code = items.some((item) => item.quantity > (wrongCode ? 4 : 5)) ? 'INVALID_QUANTITY'
            : items.some((item) => item.productId === 'P10') ? 'INSUFFICIENT_STOCK' : null;
          res.statusCode = code ? 422 : 200;
          res.end(JSON.stringify(code ? { valid: false, error: { code } } : { valid: true }));
        } else {
          res.statusCode = 404;
          res.end();
        }
      });
    });
    await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
    baseUrl = `http://127.0.0.1:${server.address().port}`;
  });

  after(() => new Promise((resolve) => server.close(resolve)));

  test('passes, counts business rejections apart and writes raw samples', async () => {
    const out = mkdtempSync(path.join(os.tmpdir(), 'nfr01-'));
    const code = await main(['--base-url', baseUrl, '--requests', '100', '--warmup', '10', '--out', out]);

    assert.equal(code, 0);
    const summary = JSON.parse(readFileSync(path.join(out, 'summary.json'), 'utf8'));
    const validation = summary.operations.find((o) => o.operation === 'cart_validation');
    assert.equal(validation.requests, 100);
    assert.equal(validation.businessRejections, 100 * 2 / CART_MIX.length);
    assert.deepEqual(validation.businessRejectionCodes, { INSUFFICIENT_STOCK: 10, INVALID_QUANTITY: 10 });
    assert.equal(validation.serverErrors, 0);
    assert.equal(validation.unexpected, 0);
    assert.equal(summary.catalogueProducts, 100);
    const csv = readFileSync(path.join(out, 'samples.csv'), 'utf8').trim().split('\n');
    assert.equal(csv.length, 1 + 200);
  });

  test('fails when the service returns server errors', async () => {
    failValidation = true;
    try {
      const out = mkdtempSync(path.join(os.tmpdir(), 'nfr01-'));
      const code = await main(['--base-url', baseUrl, '--requests', '20', '--warmup', '0', '--out', out]);
      assert.equal(code, 1);
      const summary = JSON.parse(readFileSync(path.join(out, 'summary.json'), 'utf8'));
      assert.equal(summary.operations.find((o) => o.operation === 'cart_validation').serverErrors, 20);
    } finally {
      failValidation = false;
    }
  });

  test('fails when a valid cart is rejected, without counting it as a business rejection', async () => {
    wrongCode = true;
    try {
      const out = mkdtempSync(path.join(os.tmpdir(), 'nfr01-'));
      const code = await main(['--base-url', baseUrl, '--requests', '10', '--warmup', '0', '--out', out]);
      assert.equal(code, 1);
      const summary = JSON.parse(readFileSync(path.join(out, 'summary.json'), 'utf8'));
      const validation = summary.operations.find((o) => o.operation === 'cart_validation');
      assert.equal(validation.businessRejections, 2);
      assert.equal(validation.unexpected, 2);
      assert.equal(validation.serverErrors, 0);
    } finally {
      wrongCode = false;
    }
  });

  test('fails against the 20-product seed unless the preliminary size is requested', async () => {
    productCount = 20;
    try {
      const strict = await main(['--base-url', baseUrl, '--requests', '10', '--warmup', '0',
        '--out', mkdtempSync(path.join(os.tmpdir(), 'nfr01-'))]);
      assert.equal(strict, 1);
    } finally {
      productCount = 100;
    }
  });

  test('returns a setup error when the service is not reachable', async () => {
    const code = await main(['--base-url', 'http://127.0.0.1:9', '--requests', '1', '--timeout-ms', '2000',
      '--out', mkdtempSync(path.join(os.tmpdir(), 'nfr01-'))]);
    assert.equal(code, 2);
  });
});
