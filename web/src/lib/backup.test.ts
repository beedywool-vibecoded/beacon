import { test } from 'node:test';
import assert from 'node:assert/strict';
import { backupName, makeBackup, parseBackup } from './backup.ts';
import { ago, mergeScans } from './library.ts';

const tag = { uid: '04:A2', name: 'Door', place: 'Hall', icon: 'door', type: 'NTAG215', lastScanned: 5 };
const auto = { id: 'abc', key: 'k', name: 'Night', actions: [{ type: 'flashlight' as const, mode: 'on' as const }] };

test('a backup reads back as it was saved', () => {
    const b = makeBackup([tag], [auto], new Date('2026-12-05T10:00:00Z'));
    const back = parseBackup(JSON.stringify(b));
    assert.deepEqual(back.tags[0], { ...tag, automation: undefined });
    assert.deepEqual(back.automations, [auto]);
    assert.equal(backupName(new Date('2026-12-05T10:00:00Z')), 'beacon-2026-12-05.json');
});

test('other files are refused with a message for people', () => {
    assert.throws(() => parseBackup('not json'), /not a Beacon backup/);
    assert.throws(() => parseBackup('{"app":"other"}'), /not a Beacon backup/);
    assert.throws(() => parseBackup('{"app":"beacon","version":2}'), /newer Beacon/);
    assert.throws(() => parseBackup('{"app":"beacon","version":1,"tags":[{"name":"x"}]}'), /damaged/);
});

test('scans noted by the native side win when newer', () => {
    const [t] = mergeScans([tag], { '04:A2': 99, other: 1 });
    assert.equal(t!.lastScanned, 99);
    assert.equal(mergeScans([tag], { '04:A2': 1 })[0]!.lastScanned, 5);
});

test('ago', () => {
    const now = 10_000_000_000;
    assert.equal(ago(0, now), 'Not scanned yet');
    assert.equal(ago(now - 30_000, now), 'Just now');
    assert.equal(ago(now - 5 * 60_000, now), '5 min ago');
    assert.equal(ago(now - 3 * 3600_000, now), '3 h ago');
    assert.equal(ago(now - 86400_000, now), 'Yesterday');
});
