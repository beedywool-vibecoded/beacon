import { test } from 'node:test';
import assert from 'node:assert/strict';
import { automationNeeds, automationProblem, migrateAutomation, newAutomation, stepFromAction } from './actions.ts';
import { newStep } from './steps.ts';
import { TEMPLATES, fromTemplate } from './gallery.ts';

test('new automations get a fresh id and a 12-byte secret', () => {
    const a = newAutomation();
    const b = newAutomation();
    assert.match(a.id, /^[0-9a-f]{12}$/);
    assert.match(a.key, /^[0-9a-f]{24}$/);
    assert.notEqual(a.id, b.id);
    assert.deepEqual(a.turns, [[]]);
});

test('an automation needs a name and valid steps; every turn needs one', () => {
    const a = newAutomation();
    assert.equal(automationProblem(a), 'Give it a name.');
    a.name = 'Bedtime';
    assert.equal(automationProblem(a), 'Add a step.');
    a.turns[0]!.push({ ...newStep('open_url'), url: 'nope' });
    assert.ok(automationProblem(a));
    a.turns[0]![0] = { ...newStep('flashlight'), mode: 'off' };
    assert.equal(automationProblem(a), null);
    a.turns.push([]);
    assert.equal(automationProblem(a), 'Every tap needs a step.');
});

test('0.1 automations become steps', () => {
    const m = migrateAutomation({
        id: 'x',
        key: 'k',
        name: 'Old',
        actions: [
            { type: 'flashlight', mode: 'on' },
            { type: 'intent', uri: 'spotify:x', package: 'com.spotify.music' },
            { type: 'bluetooth' },
            { type: 'nope' },
        ],
    })!;
    assert.equal(m.v, 2);
    assert.deepEqual(
        m.turns[0]!.map((s) => s.type),
        ['flashlight', 'open_url', 'panel']
    );
    assert.equal(m.turns[0]![1]!.package, 'com.spotify.music');
    assert.equal(m.turns[0]![2]!.panel, 'bluetooth');
    assert.equal(migrateAutomation({ name: 'no id' }), null);
    assert.equal(stepFromAction({ type: 'shield', mode: 'off' })!.mode, 'off');
});

test('needs are gathered across turns, nested steps and conditions', () => {
    const a = newAutomation();
    const iff = { ...newStep('if'), conds: [{ type: 'wifi' as const, ssid: 'Home' }], then: [newStep('notify')] };
    a.turns = [[iff], [{ ...newStep('lights'), mode: 'off' }]];
    const n = automationNeeds(a);
    for (const x of ['location', 'notifications', 'bluetooth', 'light']) assert.ok(n.includes(x as never), x);
});

test('every template is a valid automation', () => {
    for (const t of TEMPLATES) assert.equal(automationProblem(fromTemplate(t)), null, t.id);
    assert.equal(fromTemplate(null).name, '');
});
