import { test } from 'node:test';
import assert from 'node:assert/strict';
import {
    alarmProblem,
    clock24,
    dayClock,
    isOn,
    newAlarm,
    nextOf,
    nextRing,
    readAlarm,
    repeatText,
    ringsIn,
    volumeText,
    type Alarm,
} from './alarms.ts';

// The same next-ring cases as the JVM's AlarmPlanTest (android/app/src/test): both sides agree.
// 2026-12-05 is a Saturday; Paris springs forward on 2026-03-29 and falls back on 2026-10-25.
process.env.TZ = 'Europe/Paris';
const at = (s: string) => new Date(s).getTime();
const alarm = (o: Partial<Alarm> = {}): Alarm => ({
    ...newAlarm(at('2026-12-05T12:00:00')),
    id: 'a',
    tagUid: '04:A2',
    ...o,
});

test('a once alarm rings at the first time after it was armed', () => {
    assert.equal(nextRing(alarm(), undefined, at('2026-12-05T12:00:00')), at('2026-12-06T07:00:00'));
    const early = alarm({ armed: at('2026-12-05T06:00:00') });
    assert.equal(nextRing(early, undefined, at('2026-12-05T06:00:00')), at('2026-12-05T07:00:00'));
});

test('a once alarm is spent once it rang', () => {
    const slot = at('2026-12-06T07:00:00');
    assert.equal(nextRing(alarm(), slot, at('2026-12-06T07:05:00')), null);
    assert.equal(isOn(alarm(), { rang: { a: slot } }, at('2026-12-06T07:05:00')), false);
});

test('a missed time rings within the grace only', () => {
    assert.equal(nextRing(alarm(), undefined, at('2026-12-06T07:05:00')), at('2026-12-06T07:00:00'));
    assert.equal(nextRing(alarm(), undefined, at('2026-12-06T09:00:00')), null);
    const weekdays = alarm({ days: [1, 2, 3, 4, 5] });
    assert.equal(nextRing(weekdays, undefined, at('2026-12-07T09:00:00')), at('2026-12-08T07:00:00'));
});

test('repeat days skip the other days', () => {
    const a = alarm({ days: [1, 2, 3, 4, 5] });
    assert.equal(nextRing(a, undefined, at('2026-12-05T12:00:00')), at('2026-12-07T07:00:00'));
    assert.equal(nextRing(a, at('2026-12-07T07:00:00'), at('2026-12-07T07:01:00')), at('2026-12-08T07:00:00'));
    assert.equal(nextRing(a, at('2026-12-11T07:00:00'), at('2026-12-11T07:30:00')), at('2026-12-14T07:00:00'));
});

test('saved just after its time, it waits for the next day', () => {
    const a = alarm({ days: [1, 2, 3, 4, 5, 6, 7], armed: at('2026-12-05T07:05:00') });
    assert.equal(nextRing(a, undefined, at('2026-12-05T07:05:00')), at('2026-12-06T07:00:00'));
    assert.equal(nextRing(alarm({ enabled: false }), undefined, at('2026-12-05T12:00:00')), null);
});

test('DST: the gap moves forward, local time is kept', () => {
    const gap = alarm({ time: '02:30', days: [7], armed: at('2026-03-28T12:00:00') });
    assert.equal(nextRing(gap, undefined, at('2026-03-28T12:00:00')), at('2026-03-29T03:30:00'));
    const daily = alarm({ days: [1, 2, 3, 4, 5, 6, 7], armed: at('2026-03-28T12:00:00') });
    assert.equal(nextRing(daily, at('2026-03-29T07:00:00'), at('2026-03-29T08:00:00')), at('2026-03-30T07:00:00'));
    assert.equal(nextRing(daily, at('2026-10-25T07:00:00'), at('2026-10-25T08:00:00')), at('2026-10-26T07:00:00'));
    const night = alarm({ time: '02:30', days: [7], armed: at('2026-10-24T12:00:00') });
    // The first of the two 02:30s (still summer time, +02:00)
    assert.equal(nextRing(night, undefined, at('2026-10-24T12:00:00')), at('2026-10-25T02:30:00+02:00'));
});

test('the soonest alarm, or the snooze when sooner', () => {
    const a = alarm({ id: 'a', days: [1, 2, 3, 4, 5, 6, 7] });
    const b = alarm({ id: 'b', time: '06:30', days: [1] });
    const now = at('2026-12-05T12:00:00');
    assert.equal(nextOf([a, b], { rang: {} }, now)?.alarm.id, 'a');
    const snooze = { id: 'b', slot: 0, until: at('2026-12-05T12:05:00'), ringMs: 0 };
    assert.equal(nextOf([a, b], { rang: {}, snooze }, now)?.at, snooze.until);
    assert.equal(nextOf([], { rang: {} }, now), null);
});

test('words', () => {
    assert.equal(repeatText([]), 'Once');
    assert.equal(repeatText([1, 2, 3, 4, 5, 6, 7]), 'Every day');
    assert.equal(repeatText([5, 4, 3, 2, 1]), 'Weekdays');
    assert.equal(repeatText([6, 7]), 'Weekends');
    assert.equal(repeatText([1, 3, 5]), 'Mon, Wed, Fri');
    assert.equal(ringsIn(at('2026-12-05T12:05:00'), at('2026-12-05T12:00:00')), 'Rings in 5 min');
    assert.equal(ringsIn(at('2026-12-05T19:12:00'), at('2026-12-05T12:00:00')), 'Rings in 7 h 12 min');
    assert.equal(ringsIn(at('2026-12-05T19:00:00'), at('2026-12-05T12:00:00')), 'Rings in 7 h');
    assert.equal(ringsIn(at('2026-12-07T12:00:00'), at('2026-12-05T12:00:00')), 'Rings in 2 days');
});

test('an alarm needs a time and its tag', () => {
    assert.equal(alarmProblem(alarm()), null);
    assert.equal(alarmProblem(alarm({ tagUid: '' })), 'Choose the tag that stops it.');
    assert.equal(alarmProblem(alarm({ time: '7h' })), 'Times look like 07:00.');
});

test('a stored alarm is read with defaults', () => {
    assert.equal(readAlarm({ name: 'no id' }), null);
    const a = readAlarm({ id: 'x', time: 'bad', days: [5, 1, 1, 9], sunriseMin: 99, vibrate: false })!;
    assert.equal(a.time, '07:00');
    assert.deepEqual(a.days, [1, 5]);
    assert.equal(a.sunriseMin, 60);
    assert.equal(a.vibrate, false);
    assert.equal(a.enabled, true);
    assert.deepEqual([a.volStart, a.volEnd, a.rampSec], [5, 100, 60]);
    const v = readAlarm({ id: 'y', volStart: 90, volEnd: 60, rampSec: 5000 })!;
    assert.deepEqual([v.volStart, v.volEnd, v.rampSec], [60, 60, 600]);
});

test('the volume line says where it starts and ends', () => {
    assert.equal(volumeText({ volStart: 5, volEnd: 100, rampSec: 60 }), 'Starts at 5 %, 100 % after 1 min.');
    assert.equal(volumeText({ volStart: 20, volEnd: 70, rampSec: 30 }), 'Starts at 20 %, 70 % after 30 s.');
    assert.equal(volumeText({ volStart: 20, volEnd: 70, rampSec: 0 }), 'Rings at 70 %.');
});

test('times read in English on the 24-hour clock, whatever the phone', () => {
    assert.equal(clock24(at('2026-12-05T22:23:40')), '22:23');
    assert.equal(clock24(at('2026-12-06T07:05:00')), '07:05');
    assert.equal(dayClock(at('2026-12-05T22:23:00')), 'Sat 22:23');
    assert.equal(dayClock(at('2026-12-07T06:45:00')), 'Mon 06:45');
});
