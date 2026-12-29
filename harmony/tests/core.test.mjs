import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';
import { BarcodeFormat as Format, isBarcodeInputValid } from '../entry/src/main/ets/model/BarcodeInput.ts';
import {
  appendHistory, deleteHistoryEntry, emptyHistory, MAX_HISTORY_BYTES, MAX_HISTORY_ENTRIES, parseHistory, ScanOrigin
} from '../entry/src/main/ets/model/History.ts';
import { PreviewOwner } from '../entry/src/main/ets/model/PreviewOwner.ts';

const row = (index, text = `https://example.invalid/${index}`) => ({
  id: `test-${index}`, text, format: 11, origin: ScanOrigin.PHOTO, timestamp: 1000 + index
});

test('QR accepts Unicode, significant spaces and line breaks without normalisation', () => {
  assert.equal(isBarcodeInputValid(Format.QR, '  开源😀\n文本  '), true);
  assert.equal(isBarcodeInputValid(Format.QR, '😀'.repeat(512)), true);
  assert.equal(isBarcodeInputValid(Format.QR, '😀'.repeat(513)), false);
  for (const invalid of ['', '\n  ', 'a\0b', '\uD800', '\uDC00', 'a\uDC00', '\uD800a', '😀\uDC00']) {
    assert.equal(isBarcodeInputValid(Format.QR, invalid), false);
  }
});

test('Code 128 and Code 39 use their documented or intentionally narrower alphabets', () => {
  assert.equal(isBarcodeInputValid(Format.CODE_128, ' A-z 09.$/+%* '), true);
  assert.equal(isBarcodeInputValid(Format.CODE_39, ' A-Z 09.$/+% '), true);
  assert.equal(isBarcodeInputValid(Format.CODE_39, 'abc'), false);
  assert.equal(isBarcodeInputValid(Format.CODE_39, '*ABC*'), false);
  for (const format of [Format.CODE_128, Format.CODE_39]) {
    assert.equal(isBarcodeInputValid(format, 'A'.repeat(80)), true);
    for (const invalid of ['A'.repeat(81), 'A\n', '中', 'á', '@', 'A\t']) {
      assert.equal(isBarcodeInputValid(format, invalid), false);
    }
  }
  assert.equal(isBarcodeInputValid(1234, 'ABC'), false);
});

test('retail formats require exact digit counts and leave calculation of the check digit to Scan Kit', () => {
  for (const [format, valid] of [
    [Format.EAN_8, '5512345'], [Format.EAN_13, '400638133393'], [Format.UPC_A, '03600029145']
  ]) {
    assert.equal(isBarcodeInputValid(format, valid), true);
    for (const invalid of [`${valid}0`, `${valid}\n`, ` ${valid}`, `a${valid.slice(1)}`, valid.slice(1)]) {
      assert.equal(isBarcodeInputValid(format, invalid), false);
    }
  }
  assert.equal(isBarcodeInputValid(Format.EAN_13, '000638133393'), false);
  assert.equal(isBarcodeInputValid(Format.EAN_8, '０５１２３４５'), false);
});

test('history starts off, appends only with opt-in, and disable discards all retained data', () => {
  const initial = parseHistory('');
  assert.deepEqual(initial, emptyHistory());
  assert.deepEqual(appendHistory(initial, [row(1)]), emptyHistory());
  const enabled = appendHistory(emptyHistory(true), [row(2)]);
  assert.equal(enabled.entries.length, 1);
  const cleared = emptyHistory();
  assert.equal(JSON.stringify(cleared).includes('example.invalid'), false);
  assert.deepEqual(parseHistory(JSON.stringify(cleared)), emptyHistory());
});

test('history preserves exact result text and supports single or all-row deletion', () => {
  const sensitive = row(1, '  https://example.invalid/\n\0😀  ');
  const saved = appendHistory(emptyHistory(true), [sensitive, row(2)]);
  assert.deepEqual(parseHistory(JSON.stringify(saved)), saved);
  const deleted = deleteHistoryEntry(saved, sensitive.id);
  assert.deepEqual(deleted.entries, [row(2)]);
  assert.deepEqual(saved.entries, [sensitive, row(2)]);
  assert.deepEqual(parseHistory(JSON.stringify(emptyHistory(true))), emptyHistory(true));
});

test('history prefers newest batches, deduplicates IDs and caps the number of entries', () => {
  const old = Array.from({ length: MAX_HISTORY_ENTRIES }, (_, i) => row(i));
  const first = appendHistory(emptyHistory(true), old);
  const next = appendHistory(first, [row(31), row(30), row(31)]);
  assert.deepEqual(next.entries.slice(0, 3), [row(31), row(30), row(0)]);
  assert.equal(next.entries.length, MAX_HISTORY_ENTRIES);
  assert.deepEqual(first.entries, old);
});

test('serialized history stays within the byte limit and skips a single oversized scan', () => {
  const existing = row(1, 'previous result');
  const saved = appendHistory(emptyHistory(true), [existing]);
  const oversized = row(2, '😀'.repeat(2000));
  assert.deepEqual(appendHistory(saved, [oversized]).entries, [existing]);
  const batch = Array.from({ length: 9 }, (_, i) => row(i + 10, '中"\\'.repeat(350)));
  const next = appendHistory(saved, batch);
  assert.ok(next.entries.length > 1 && next.entries.length < batch.length + 1);
  const encoded = JSON.stringify(next);
  assert.ok(Buffer.byteLength(encoded, 'utf8') <= MAX_HISTORY_BYTES);
  assert.deepEqual(parseHistory(encoded), next);
});

test('corrupt or unsupported persisted states fail closed rather than displaying history', () => {
  for (const raw of ['null', '{', '[]', '{"version":2,"enabled":true,"entries":[]}',
    JSON.stringify({ version: 1, enabled: 'false', entries: [] }),
    JSON.stringify({ version: 1, enabled: false, entries: [row(1)] }),
    JSON.stringify({ version: 1, enabled: true, entries: [row(1), row(1)] }),
    JSON.stringify({ version: 1, enabled: true, entries: [null] }),
    JSON.stringify({ version: 1, enabled: true, entries: [{ ...row(1), timestamp: -1 }] }),
    JSON.stringify({ version: 1, enabled: true, entries: [{ ...row(1), text: 12 }] })]) {
    assert.equal(parseHistory(raw), undefined);
  }
});

test('manifest ships no broad permissions, external action, or backup extension', () => {
  const manifest = JSON.parse(readFileSync(new URL('../entry/src/main/module.json5', import.meta.url), 'utf8'));
  assert.equal(manifest.module.requestPermissions, undefined);
  assert.equal(manifest.module.extensionAbilities, undefined);
  assert.equal(manifest.module.abilities.length, 1);
  assert.deepEqual(manifest.module.abilities[0].skills, [
    { entities: ['entity.system.home'], actions: ['action.system.home'] }
  ]);
});

test('preview ownership releases replacement and teardown resources once', () => {
  const released = [];
  const owner = new PreviewOwner(async (resource) => { released.push(resource); });
  assert.equal(owner.accept('initial', true), true);
  assert.equal(owner.accept('replacement', true), true);
  assert.deepEqual(released, ['initial']);
  owner.clear();
  owner.clear();
  assert.deepEqual(released, ['initial', 'replacement']);
});

test('late previews are discarded without touching the current preview', () => {
  const released = [];
  const owner = new PreviewOwner(async (resource) => { released.push(resource); });
  owner.clear(); // Teardown while a generation is pending.
  assert.equal(owner.accept('late', false), false);
  assert.equal(owner.accept('current', true), true);
  assert.equal(owner.accept('outdated-input', false), false);
  assert.deepEqual(released, ['late', 'outdated-input']);
  owner.clear();
  assert.deepEqual(released, ['late', 'outdated-input', 'current']);
});

test('a rejected release is caught and not re-attempted on later cleanup', async () => {
  const released = [];
  const owner = new PreviewOwner(async (resource) => {
    released.push(resource);
    throw new Error('release failed');
  });
  assert.equal(owner.accept('live', true), true);
  owner.clear();
  owner.clear();
  assert.equal(owner.accept('late', false), false);
  owner.clear();
  await new Promise((resolve) => setImmediate(resolve));
  assert.deepEqual(released, ['live', 'late']);
});
