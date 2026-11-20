import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import test from 'node:test';

test('the starter page declares its language and exposes a main heading', async () => {
  const page = await readFile(new URL('../index.html', import.meta.url), 'utf8');
  assert.match(page, /<html lang="en">/);
  assert.match(page, /<main>\s*<h1>Grocery Delivery Site<\/h1>/);
});
