import { test } from 'node:test';
import assert from 'node:assert/strict';
import { choreProblem, choreStatus, dueAt, dueText, newChore, nextSlot, scheduleText } from './chores.ts';

// These cases are the same as the JVM's ScheduleTest (android/app/src/test): both sides agree.
process.env.TZ = 'Europe/Paris';
const at = (s: string) => new Date(s).getTime();

test('every N hours counts from the last time it was done', () => {
    const c = { ...newChore(0), schedule: { kind: 'every' as const, every: 6, unit: 'hours' as const } };
    assert.equal(dueAt(c, at('2026-03-28T22:00:00')), at('2026-03-29T05:00:00')); // DST night: 6 real hours
});

test('every N days keeps the local time across DST', () => {
    const c = { ...newChore(0), schedule: { kind: 'every' as const, every: 2, unit: 'days' as const } };
    assert.equal(dueAt(c, at('2026-03-28T20:00:00')), at('2026-03-30T20:00:00'));
    assert.equal(dueAt(c, at('2026-10-24T20:00:00')), at('2026-10-26T20:00:00'));
});

test('a chore never done counts from when it was made', () => {
    const c = { ...newChore(at('2026-12-01T10:00:00')), schedule: { kind: 'every' as const, every: 1, unit: 'days' as const } }; // prettier-ignore
    assert.equal(dueAt(c, null), at('2026-12-02T10:00:00'));
});

test('fixed days: the next slot, and done a little early covers it', () => {
    const c = { ...newChore(at('2026-12-01T00:00:00')), schedule: { kind: 'weekly' as const, days: [2], time: '20:00' } }; // prettier-ignore
    // 2026-12-01 is a Tuesday
    assert.equal(dueAt(c, null), at('2026-12-01T20:00:00'));
    assert.equal(dueAt(c, at('2026-12-01T21:00:00')), at('2026-12-08T20:00:00'));
    assert.equal(dueAt(c, at('2026-12-01T15:00:00')), at('2026-12-08T20:00:00')); // 5 h early
    assert.equal(dueAt(c, at('2026-12-01T06:00:00')), at('2026-12-01T20:00:00')); // 14 h early: not yet
    assert.equal(nextSlot(at('2026-03-28T12:00:00'), [7], '02:30'), at('2026-03-29T03:30:00')); // in the DST gap
});

test('status: ok, soon, due', () => {
    const c = { ...newChore(0), schedule: { kind: 'every' as const, every: 4, unit: 'hours' as const } };
    assert.equal(choreStatus(c, 0, 3600_000).state, 'ok');
    assert.equal(choreStatus(c, 0, 3.5 * 3600_000).state, 'soon');
    assert.equal(choreStatus(c, 0, 5 * 3600_000).state, 'due');
    assert.equal(choreStatus(c, 0, 5 * 3600_000).progress, 1);
});

test('words', () => {
    assert.equal(dueText(10_000_000 + 3 * 3600_000, 10_000_000), 'Due in 3 h');
    assert.equal(dueText(10_000_000 - 20 * 60_000, 10_000_000), 'Overdue by 20 min');
    assert.equal(scheduleText({ kind: 'every', every: 1, unit: 'days' }), 'Every day');
    assert.equal(scheduleText({ kind: 'weekly', days: [2, 4], time: '20:00' }), 'Tue, Thu at 20:00');
    assert.equal(choreProblem({ ...newChore(), name: 'x', schedule: { kind: 'weekly', days: [], time: '20:00' } }), 'Choose at least one day.'); // prettier-ignore
});
