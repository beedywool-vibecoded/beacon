import { test } from 'node:test';
import assert from 'node:assert/strict';
import { backupName, makeBackup, parseBackup } from './backup.ts';
import { pwaLink } from './pwas.ts';
import { ago, mergeScans } from './library.ts';
import { migrateAutomation } from './actions.ts';
import { newAlarm } from './alarms.ts';

const tag = { uid: '04:A2', name: 'Door', place: 'Hall', icon: 'door', type: 'NTAG215', lastScanned: 5 };
const auto = migrateAutomation({
    id: 'abc',
    key: 'k',
    name: 'Night',
    turns: [[{ id: 's1', type: 'flashlight', mode: 'on' }]],
})!;
const chore = {
    id: 'c1',
    key: 'ck',
    name: 'Plants',
    icon: 'plant',
    schedule: { kind: 'every' as const, every: 3, unit: 'days' as const },
    created: 1,
};

test('a backup reads back as it was saved', () => {
    const b = makeBackup([tag], [auto], [chore], new Date('2026-12-05T10:00:00Z'));
    const back = parseBackup(JSON.stringify(b));
    assert.deepEqual(back.tags[0], { ...tag, automation: undefined });
    assert.deepEqual(back.automations, [auto]);
    assert.deepEqual(back.chores, [chore]);
    assert.equal(backupName(new Date('2026-12-05T10:00:00Z')), 'beacon-2026-12-05.json');
});

test('the app connections travel in the backup; an older backup has none', () => {
    const apps = { parcel: { url: 'https://parcel.test', token: 'parcel_x' } };
    const b = makeBackup([tag], [auto], [chore], new Date(), apps);
    assert.deepEqual(parseBackup(JSON.stringify(b)).apps, apps);
    assert.deepEqual(parseBackup('{"app":"beacon","version":2}').apps, {});
    assert.deepEqual(parseBackup('{"app":"beacon","version":2,"apps":{"x":{"url":"u"}}}').apps, {});
});

test('other files are refused with a message for people', () => {
    assert.throws(() => parseBackup('not json'), /not a Beacon backup/);
    assert.throws(() => parseBackup('{"app":"other"}'), /not a Beacon backup/);
    assert.throws(() => parseBackup('{"app":"beacon","version":3}'), /newer Beacon/);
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

test('a 0.1 backup (version 1, actions) comes back as steps', () => {
    const old = {
        app: 'beacon',
        version: 1,
        tags: [],
        automations: [
            {
                id: 'a',
                key: 'k',
                name: 'N',
                actions: [{ type: 'wifi' }, { type: 'volume', stream: 'ring', level: 30 }],
            },
        ],
    };
    const b = parseBackup(JSON.stringify(old));
    assert.equal(b.automations[0]!.turns[0]!.length, 2);
    assert.equal(b.automations[0]!.turns[0]![0]!.type, 'panel');
    assert.equal(b.automations[0]!.turns[0]![1]!.level, 30);
    assert.deepEqual(b.chores, []);
});

test('web apps go in the backup, broken ones are dropped', () => {
    const webApps = [{ id: 'w1', name: 'Photos', url: 'https://photos.test' }];
    const b = makeBackup([], [], [], new Date(), {}, webApps);
    assert.deepEqual(parseBackup(JSON.stringify(b)).webApps, webApps);
    assert.deepEqual(parseBackup('{"app":"beacon","version":2}').webApps, []);
    assert.deepEqual(
        parseBackup('{"app":"beacon","version":2,"webApps":[{"id":"w","name":"","url":"u"},5]}').webApps,
        []
    );
});

test('a web app link is its address plus the page', () => {
    assert.equal(pwaLink('https://photos.test/', ''), 'https://photos.test');
    assert.equal(pwaLink('https://photos.test', 'album/1'), 'https://photos.test/album/1');
    assert.equal(pwaLink('https://photos.test', '/settings'), 'https://photos.test/settings');
});

test('alarms travel in the backup; an older backup has none', () => {
    const alarm = { ...newAlarm(7), id: 'al', tagUid: '04:A2', tagName: 'Door', days: [1, 5], name: 'Work' };
    const b = makeBackup([tag], [auto], [chore], new Date('2026-12-05T10:00:00Z'), {}, [], [alarm]);
    assert.deepEqual(parseBackup(JSON.stringify(b)).alarms, [alarm]);
    const { alarms: _gone, ...old } = b;
    assert.deepEqual(parseBackup(JSON.stringify(old)).alarms, []);
});
