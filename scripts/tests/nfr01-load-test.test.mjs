import assert from 'node:assert/strict';
import { mkdtempSync, readFileSync } from 'node:fs';
import { createServer } from 'node:http';
import os from 'node:os';
import path from 'node:path';
import { after, before, describe, test } from 'node:test';

import { CART_MIX, classify, main, parseArgs, percentile, summarize } from '../nfr01-load-test.mjs';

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
  const products = Array.from({ length: 20 }, (_, i) => ({ productId: `P${String(i + 1).padStart(2, '0')}` }));

  before(async () => {
    server = createServer((req, res) => {
      let body = '';
      req.on('data', (chunk) => { body += chunk; });
      req.on('end', () => {
        res.setHeader('Content-Type', 'application/json');
        if (req.url === '/api/products') {
          res.end(JSON.stringify({ currency: 'TRY', products }));
        } else if (req.url === '/api/cart/validate') {
          if (failValidation) {
            res.statusCode = 500;
            res.end('{}');
            return;
          }
          const items = JSON.parse(body).items;
          const rejected = items.some((item) => item.productId === 'P10' || item.quantity > 10);
          res.statusCode = rejected ? 422 : 200;
          res.end(JSON.stringify(rejected ? { valid: false, error: { code: 'INSUFFICIENT_STOCK' } } : { valid: true }));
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
    assert.equal(validation.serverErrors, 0);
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

  test('returns a setup error when the service is not reachable', async () => {
    const code = await main(['--base-url', 'http://127.0.0.1:9', '--requests', '1', '--timeout-ms', '2000',
      '--out', mkdtempSync(path.join(os.tmpdir(), 'nfr01-'))]);
    assert.equal(code, 2);
  });
});
