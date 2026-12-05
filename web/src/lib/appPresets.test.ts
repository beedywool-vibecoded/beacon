import { test } from 'node:test';
import assert from 'node:assert/strict';
import { APPS, cleanUrl, relinkSteps, type AppLink } from './appLinks.ts';
import { appPresets, appTemplates, type Get } from './appPresets.ts';
import { expandPresets, registerPresetSource, unregisterPresetSource } from './presets.ts';
import { PWAS } from './pwas.ts';
import { stepIcon, stepProblem, stepSentence, type Step } from './steps.ts';

const link: AppLink = { url: 'https://app.test', token: 'tok_1' };

// The lists each app answers (the shapes of their /api/quick routes)
const answers: Record<string, unknown> = {
    '/api/scenes': {
        scenes: [
            {
                id: 's1',
                name: 'Cozy',
                state: { kind: 'white', color: '#fff', brightness: 40, white: 20, effect: 0, speed: 50 },
            },
        ],
    },
    '/api/quick/goals': { goals: [{ id: 1, title: 'Pills' }] },
    '/api/quick/playlists': { playlists: [{ id: 'p1', name: 'Morning' }] },
    '/api/quick/token': { scopes: ['status:read', 'restart'], target: { kind: 'app', id: 'frames' } },
};
const get: Get = async <T>(path: string) => answers[path] as T;

test('every app has an address to start from and a check route', () => {
    for (const a of APPS) {
        assert.ok(
            PWAS.some((p) => p.id === a.id && p.url),
            a.id
        );
        assert.ok(a.check.startsWith('/api/'), a.id);
    }
});

test('addresses are cleaned or refused', () => {
    assert.equal(cleanUrl(' https://lights.example.com/ '), 'https://lights.example.com');
    assert.equal(cleanUrl('http://192.168.1.5:8191'), 'http://192.168.1.5:8191');
    assert.equal(cleanUrl('lights.example.com'), null);
    assert.equal(cleanUrl('https://x.com/path'), null);
});

test('each app gives presets that read like sentences and become valid plain steps', async () => {
    const labels: string[] = [];
    for (const a of APPS) {
        const list = await appPresets(a.id, link, get);
        assert.ok(list.length > 0, a.id);
        for (const p of list) {
            labels.push(p.label);
            const steps = await p.steps();
            assert.ok(steps.length > 0, p.id);
            assert.equal(stepSentence(steps[0]!), p.label, p.id);
            assert.equal(stepIcon(steps[0]!), p.icon, p.id);
            for (const s of steps) assert.equal(stepProblem(s), null, `${p.id} ${s.type}`);
            for (const s of steps.filter((x) => x.type === 'http')) {
                assert.ok(s.url!.startsWith(link.url), p.id);
                assert.equal(s.auth, 'bearer');
                assert.equal(s.token, link.token);
                assert.equal(s.src, a.id);
            }
        }
    }
    for (const l of [
        'Stability: mark ‘Pills’ done',
        'Lights: scene ‘Cozy’',
        'Parcel: show my parcels',
        'Servers: restart frames',
        'Cadence: play ‘Morning’',
        'Lock: time left',
    ])
        assert.ok(labels.includes(l), l);
});

test('a Lights scene is a light step sent by Beacon, a Cadence playlist opens Cadence playing', async () => {
    const [scene] = await appPresets('lights', link, get);
    const [step] = await scene!.steps();
    assert.equal(step!.type, 'lights');
    assert.equal(step!.mode, 'white');
    assert.equal(step!.level, 40);
    const [play] = await appPresets('cadence', link, get);
    const [open] = await play!.steps();
    assert.equal(open!.type, 'pwa');
    assert.equal(open!.url, 'https://app.test/playlist/p1?play=1');
});

test('Lock only reads, with a neutral line', async () => {
    const list = await appPresets('lock', link, get);
    assert.equal(list.length, 1);
    const steps = await list[0]!.steps();
    assert.deepEqual(
        steps.filter((s) => s.type === 'http').map((s) => [s.method, s.url]),
        [['GET', 'https://app.test/api/quick/status']]
    );
});

test('a server token without restart offers no restart', async () => {
    const only = await appPresets('vps-admin', link, async <T>() => ({ scopes: ['status:read'] }) as T);
    assert.deepEqual(
        only.map((p) => p.label),
        ['Servers: show the status']
    );
});

test('presets are replaced by their plain steps on save, nested ones too, with ids', async () => {
    const steps: Step[] = [{ id: 'h', type: 'http', method: 'GET', url: 'https://x.test' }];
    const list: Step[] = [
        { id: 'a', type: 'preset', preset: 'x:one', steps },
        { id: 'b', type: 'if', conds: [], then: [{ id: 'c', type: 'preset', preset: 'x:two' }] },
    ];
    registerPresetSource({
        id: 'x',
        name: 'X',
        list: async () => [
            { id: 'x:two', label: 'Two', icon: 'box', source: 'X', steps: () => [{ id: '', type: 'stop' }] },
        ],
    });
    const out = await expandPresets(list);
    unregisterPresetSource('x');
    assert.equal(out[0]!.type, 'http');
    assert.equal(out[1]!.then![0]!.type, 'stop');
    assert.ok(out[1]!.then![0]!.id);
    assert.ok(!JSON.stringify(out).includes('"preset"'));
});

test('a new token or address reaches the steps made from that app, and only those', () => {
    const turns: Step[][] = [
        [
            { id: '1', type: 'http', url: 'https://app.test/api/reader/parcels', token: 'old', src: 'parcel' },
            { id: '2', type: 'http', url: 'https://other.test/x', token: 'mine' },
            {
                id: '3',
                type: 'repeat',
                steps: [{ id: '4', type: 'http', url: 'https://app.test/y', token: 'old', src: 'parcel' }],
            },
        ],
    ];
    const n = relinkSteps(turns, 'parcel', link, { url: 'https://new.test', token: 'new' });
    assert.equal(n, 2);
    assert.equal(turns[0]![0]!.url, 'https://new.test/api/reader/parcels');
    assert.equal(turns[0]![0]!.token, 'new');
    assert.equal(turns[0]![1]!.token, 'mine');
    assert.equal(turns[0]![2]!.steps![0]!.url, 'https://new.test/y');
});

test('the gallery shows the automations of connected apps only', () => {
    assert.deepEqual(appTemplates({}), []);
    const t = appTemplates({ parcel: link });
    assert.deepEqual(
        t.map((x) => x.id),
        ['app.parcel']
    );
    const [turn] = t[0]!.turns();
    assert.ok(turn!.every((s) => s.id));
});
