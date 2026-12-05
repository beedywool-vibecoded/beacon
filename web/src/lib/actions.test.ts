import { test } from 'node:test';
import assert from 'node:assert/strict';
import {
    ACTION_KINDS,
    actionProblem,
    actionSummary,
    automationProblem,
    emptyAction,
    needsDndAccess,
    newAutomation,
} from './actions.ts';

test('every action kind has a starting value and a summary', () => {
    for (const k of ACTION_KINDS) assert.ok(actionSummary(emptyAction(k.type)).length > 0, k.type);
});

test('new automations get a fresh id and a 12-byte secret', () => {
    const a = newAutomation();
    const b = newAutomation();
    assert.match(a.id, /^[0-9a-f]{12}$/);
    assert.match(a.key, /^[0-9a-f]{24}$/);
    assert.notEqual(a.id, b.id);
});

test('an automation needs a name and valid actions', () => {
    const a = newAutomation();
    assert.equal(automationProblem(a), 'Give it a name.');
    a.name = 'Bedtime';
    assert.equal(automationProblem(a), 'Add an action.');
    a.actions.push({ type: 'open_url', url: 'nope' });
    assert.ok(automationProblem(a));
    a.actions[0] = { type: 'flashlight', mode: 'off' };
    assert.equal(automationProblem(a), null);
});

test('links and intents need a scheme', () => {
    assert.equal(actionProblem({ type: 'intent', uri: 'spotify:playlist:1', package: '' }), null);
    assert.ok(actionProblem({ type: 'intent', uri: 'playlist', package: '' }));
});

test('Do Not Disturb access is asked only when needed', () => {
    const a = { ...newAutomation(), name: 'x', actions: [{ type: 'flashlight' as const, mode: 'on' as const }] };
    assert.equal(needsDndAccess(a), false);
    a.actions.push({ type: 'ringer', mode: 'silent' } as never);
    assert.equal(needsDndAccess(a), true);
});
