#!/usr/bin/env node
// NFR-01 load test (GDS-17, SRS V-07).
//
// For 100 seeded products and 10 concurrent clients, after warm-up, catalogue and cart-validation
// requests shall each have p95 response time <= 500 ms and zero server errors across 1,000 requests
// per operation on a documented local Docker environment. Business rejections are counted separately.
//
// Usage: node scripts/nfr01-load-test.mjs [--base-url URL] [--requests 1000] [--concurrency 10]
//          [--warmup 50] [--p95-limit-ms 500] [--out target/nfr01] [--container NAME]
//          [--expected-products 100]
// The assessed run needs the 100-product seed in scripts/fixtures/nfr01-products-100.csv (#38).
// Exit code: 0 when both operations pass, 1 when a threshold fails, 2 on a setup error.
// Uses only Node.js built-ins (Node 22+).

import { execFileSync } from 'node:child_process';
import { mkdirSync, writeFileSync } from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { performance } from 'node:perf_hooks';
import { fileURLToPath } from 'node:url';

export const DEFAULTS = Object.freeze({
  baseUrl: 'http://127.0.0.1:8080',
  requests: 1000,
  concurrency: 10,
  warmup: 50,
  p95LimitMs: 500,
  timeoutMs: 10_000,
  out: path.join('target', 'nfr01'),
  container: null,
  expectedProducts: 100,
});

/** NFR-01 catalogue size for the assessed run (SRS v0.4, #32; client interview #20). */
export const EXPECTED_PRODUCTS = DEFAULTS.expectedProducts;

/** Per-product quantity limit agreed in CR-01 (#35). Valid carts stay at or under it. */
export const MAX_QUANTITY = 5;

/**
 * Cart bodies cycled by request index. Each states the outcome it must produce: 'ok' for a valid cart,
 * or the business error code of a documented rejection. A response that does not match counts as
 * unexpected, so a valid cart that is wrongly rejected cannot hide among the business rejections.
 * Valid carts also use products P21-P100, so they only pass against the 100-product seed.
 */
export const CART_MIX = Object.freeze([
  { expect: 'ok', items: [{ productId: 'P01', quantity: 2 }] },
  { expect: 'ok', items: [{ productId: 'P03', quantity: 1 }, { productId: 'P13', quantity: 4 }] },
  { expect: 'ok', items: [{ productId: 'P05', quantity: 3 }, { productId: 'P05', quantity: 2 }] },
  { expect: 'ok', items: [{ productId: 'P19', quantity: 1 }, { productId: 'P20', quantity: 5 }] },
  { expect: 'ok', items: [{ productId: 'P11', quantity: 2 }, { productId: 'P12', quantity: 2 }, { productId: 'P16', quantity: 1 }] },
  { expect: 'ok', items: [{ productId: 'P27', quantity: 1 }, { productId: 'P64', quantity: 3 }] },
  { expect: 'ok', items: [{ productId: 'P45', quantity: 5 }] },
  { expect: 'ok', items: [{ productId: 'P100', quantity: 2 }, { productId: 'P08', quantity: 2 }] },
  { expect: 'INSUFFICIENT_STOCK', items: [{ productId: 'P10', quantity: 1 }] }, // out of stock (422)
  { expect: 'INVALID_QUANTITY', items: [{ productId: 'P01', quantity: MAX_QUANTITY + 1 }] }, // above the cap (422)
]);

export function parseArgs(argv) {
  const options = { ...DEFAULTS };
  const numeric = { '--requests': 'requests', '--concurrency': 'concurrency', '--warmup': 'warmup',
    '--p95-limit-ms': 'p95LimitMs', '--timeout-ms': 'timeoutMs', '--expected-products': 'expectedProducts' };
  for (let i = 0; i < argv.length; i++) {
    const flag = argv[i];
    const value = argv[i + 1];
    if (flag === '--help' || flag === '-h') {
      options.help = true;
      continue;
    }
    if (value === undefined) throw new Error(`Missing value for ${flag}`);
    if (flag in numeric) {
      const number = Number(value);
      if (!Number.isInteger(number) || number < 0) throw new Error(`${flag} must be a non-negative integer`);
      options[numeric[flag]] = number;
    } else if (flag === '--base-url') {
      options.baseUrl = value.replace(/\/+$/, '');
    } else if (flag === '--out') {
      options.out = value;
    } else if (flag === '--container') {
      options.container = value;
    } else {
      throw new Error(`Unknown option ${flag}`);
    }
    i++;
  }
  if (options.requests < 1 || options.concurrency < 1) throw new Error('--requests and --concurrency must be at least 1');
  return options;
}

/** Nearest-rank percentile (p in 0..100) of numeric samples. */
export function percentile(samples, p) {
  if (samples.length === 0) return null;
  const sorted = [...samples].sort((a, b) => a - b);
  const rank = Math.ceil((p / 100) * sorted.length);
  return sorted[Math.min(sorted.length, Math.max(1, rank)) - 1];
}

/**
 * Classifies one response. Server errors are 5xx statuses, network failures and timeouts.
 * Business rejections are 422 cart outcomes whose code matches the cart's expected code.
 * Anything else, including a valid cart that is rejected or a rejection with the wrong code,
 * is unexpected and fails the run.
 */
export function classify(operation, status, body, expect = undefined) {
  if (status === null || status >= 500) return 'server_error';
  if (operation === 'catalogue') {
    return status === 200 && Array.isArray(body?.products) ? 'ok' : 'unexpected';
  }
  if (status === 200 && body?.valid === true) {
    return expect === undefined || expect === 'ok' ? 'ok' : 'unexpected';
  }
  if (status === 422 && body?.valid === false && typeof body?.error?.code === 'string') {
    return expect === undefined || expect === body.error.code ? 'business_rejection' : 'unexpected';
  }
  return 'unexpected';
}

export function summarize(operation, samples, p95LimitMs) {
  const latencies = samples.map((s) => s.latencyMs);
  const count = (outcome) => samples.filter((s) => s.outcome === outcome).length;
  const codes = {};
  for (const s of samples) {
    if (s.errorCode) codes[s.errorCode] = (codes[s.errorCode] ?? 0) + 1;
  }
  const p95 = percentile(latencies, 95);
  const serverErrors = count('server_error');
  return {
    operation,
    requests: samples.length,
    ok: count('ok'),
    businessRejections: count('business_rejection'),
    businessRejectionCodes: codes,
    serverErrors,
    unexpected: count('unexpected'),
    latencyMs: {
      min: round(Math.min(...latencies)),
      p50: round(percentile(latencies, 50)),
      p95: round(p95),
      p99: round(percentile(latencies, 99)),
      max: round(Math.max(...latencies)),
      mean: round(latencies.reduce((a, b) => a + b, 0) / latencies.length),
    },
    p95LimitMs,
    pass: p95 <= p95LimitMs && serverErrors === 0 && count('unexpected') === 0,
  };
}

function round(value) {
  return value === null ? null : Math.round(value * 100) / 100;
}

function requestFor(operation, index, baseUrl) {
  if (operation === 'catalogue') {
    return { url: `${baseUrl}/api/products`, init: { method: 'GET' } };
  }
  const cart = CART_MIX[index % CART_MIX.length];
  return {
    url: `${baseUrl}/api/cart/validate`,
    expect: cart.expect,
    init: {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ items: cart.items }),
    },
  };
}

async function timedRequest(operation, index, options) {
  const { url, init, expect } = requestFor(operation, index, options.baseUrl);
  const started = performance.now();
  let status = null;
  let body = null;
  let error = null;
  try {
    const response = await fetch(url, { ...init, signal: AbortSignal.timeout(options.timeoutMs) });
    status = response.status;
    const text = await response.text();
    try {
      body = JSON.parse(text);
    } catch {
      body = null;
    }
  } catch (e) {
    error = e.name === 'TimeoutError' ? 'timeout' : (e.cause?.code ?? e.message);
  }
  const latencyMs = performance.now() - started;
  return { operation, index, status, latencyMs, outcome: classify(operation, status, body, expect),
    errorCode: body?.error?.code ?? null, error };
}

/** Runs {@code total} requests with {@code concurrency} clients pulling from a shared counter. */
export async function runOperation(operation, total, options, record = true) {
  let next = 0;
  const samples = [];
  async function client(clientId) {
    while (true) {
      const index = next++;
      if (index >= total) return;
      const sample = await timedRequest(operation, index, options);
      if (record) samples.push({ ...sample, client: clientId });
    }
  }
  await Promise.all(Array.from({ length: options.concurrency }, (_, i) => client(i + 1)));
  return samples.sort((a, b) => a.index - b.index);
}

function tryRun(command, args) {
  try {
    return execFileSync(command, args, { encoding: 'utf8', stdio: ['ignore', 'pipe', 'ignore'], timeout: 10_000 }).trim();
  } catch {
    return null;
  }
}

export function describeEnvironment(options) {
  const environment = {
    startedAt: new Date().toISOString(),
    node: process.version,
    platform: `${os.type()} ${os.release()} (${os.arch()})`,
    cpu: `${os.cpus()[0]?.model ?? 'unknown'} x${os.cpus().length}`,
    memoryGb: Math.round((os.totalmem() / 1024 ** 3) * 10) / 10,
    gitCommit: tryRun('git', ['rev-parse', 'HEAD']),
    dockerServer: tryRun('docker', ['version', '--format', '{{.Server.Version}}']),
    container: options.container,
    image: null,
    imageRevision: null,
  };
  if (options.container) {
    environment.image = tryRun('docker', ['inspect', '--format', '{{.Config.Image}}', options.container]);
    environment.imageRevision = tryRun('docker', ['inspect', '--format',
      '{{index .Config.Labels "org.opencontainers.image.revision"}}', options.container]) || null;
  }
  return environment;
}

function toCsv(samples) {
  const header = 'operation,index,client,status,outcome,error_code,latency_ms,error';
  const rows = samples.map((s) => [s.operation, s.index, s.client, s.status ?? '', s.outcome, s.errorCode ?? '',
    s.latencyMs.toFixed(3), (s.error ?? '').replaceAll(',', ';')].join(','));
  return [header, ...rows].join('\n') + '\n';
}

export function formatReport(result) {
  const lines = [
    `NFR-01 load test against ${result.config.baseUrl}`,
    `${result.config.concurrency} clients, ${result.config.requests} requests per operation after ${result.config.warmup} warm-up requests`,
    `Products in catalogue: ${result.catalogueProducts} (expected ${result.config.expectedProducts})`,
    '',
    '| Operation | Requests | OK | Business rejections | Server errors | Unexpected | p50 ms | p95 ms | p99 ms | Max ms | Result |',
    '| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |',
  ];
  for (const s of result.operations) {
    lines.push(`| ${s.operation} | ${s.requests} | ${s.ok} | ${s.businessRejections} | ${s.serverErrors} | ${s.unexpected} | `
      + `${s.latencyMs.p50} | ${s.latencyMs.p95} | ${s.latencyMs.p99} | ${s.latencyMs.max} | ${s.pass ? 'PASS' : 'FAIL'} |`);
  }
  lines.push('', `Overall: ${result.pass ? 'PASS' : 'FAIL'} (p95 limit ${result.config.p95LimitMs} ms, zero server errors)`);
  return lines.join('\n');
}

export async function main(argv = process.argv.slice(2)) {
  const options = parseArgs(argv);
  if (options.help) {
    console.log('Usage: node scripts/nfr01-load-test.mjs [--base-url URL] [--requests N] [--concurrency N] '
      + '[--warmup N] [--p95-limit-ms MS] [--out DIR] [--container NAME] [--expected-products N]');
    return 0;
  }
  const environment = describeEnvironment(options);

  const probe = await timedRequest('catalogue', 0, options);
  if (probe.outcome !== 'ok') {
    console.error(`Cannot read ${options.baseUrl}/api/products (status ${probe.status ?? probe.error}). Is the service running?`);
    return 2;
  }
  const catalogue = await (await fetch(`${options.baseUrl}/api/products`)).json();
  const catalogueProducts = catalogue.products.length;
  if (catalogueProducts !== options.expectedProducts) {
    console.warn(`Warning: the catalogue has ${catalogueProducts} products, expected ${options.expectedProducts}. `
      + 'Start the service with CATALOGUE_SEED_FILE pointing at scripts/fixtures/nfr01-products-100.csv.');
  }

  const operations = [];
  const samples = [];
  for (const operation of ['catalogue', 'cart_validation']) {
    await runOperation(operation, options.warmup, options, false);
    const measured = await runOperation(operation, options.requests, options);
    samples.push(...measured);
    operations.push(summarize(operation, measured, options.p95LimitMs));
  }

  const result = {
    requirement: 'NFR-01',
    config: { ...options, help: undefined },
    environment: { ...environment, finishedAt: new Date().toISOString() },
    catalogueProducts,
    operations,
    pass: operations.every((o) => o.pass) && catalogueProducts === options.expectedProducts,
  };
  mkdirSync(options.out, { recursive: true });
  writeFileSync(path.join(options.out, 'samples.csv'), toCsv(samples));
  writeFileSync(path.join(options.out, 'summary.json'), JSON.stringify(result, null, 2) + '\n');
  const report = formatReport(result);
  writeFileSync(path.join(options.out, 'summary.md'), report + '\n');
  console.log(report);
  console.log(`\nRaw samples and summary written to ${options.out}`);
  return result.pass ? 0 : 1;
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  main().then((code) => { process.exitCode = code; }, (error) => {
    console.error(error.message);
    process.exitCode = 2;
  });
}
