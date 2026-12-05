// Alarms: a time, repeat days (or once), the tag that stops it, a sound from the phone's alarm
// sounds, vibration and a light-strip sunrise before it. Definitions are written here (ALARMS_KEY);
// the native side (android/…/alarms/) arms one alarm clock for the next, rings, and alone writes
// ALARM_STATE_KEY (when each rang, the snooze, the ringing now). The next-ring maths below is the
// same as AlarmPlan.kt (both tested on the same cases). No Vue here: node tests import it.
import { randomHex } from './steps.ts';

export interface Alarm {
    id: string;
    /** Optional: shown on the ringing screen */
    name: string;
    /** "07:00", local */
    time: string;
    /** 1 = Monday … 7 = Sunday; empty = once */
    days: number[];
    enabled: boolean;
    /** When it was saved or turned on: it never rings for a time before this */
    armed: number;
    /** The tag that stops it (its ID as the scan reads it) and its name */
    tagUid: string;
    tagName: string;
    /** A content:// address from the phone's alarm sounds; '' = the phone's alarm sound */
    sound: string;
    soundName: string;
    vibrate: boolean;
    /** The light strip fades up for `sunriseMin` minutes before it rings */
    sunrise: boolean;
    sunriseMin: number;
    /** It starts at `volStart` % of the phone's loudest alarm volume and rises to `volEnd` % over `rampSec` */
    volStart: number;
    volEnd: number;
    rampSec: number;
}

/** Native: { rang: { id: slot }, snooze?: { id, slot, until, ringMs }, ringing?: { id, … } } */
export interface AlarmState {
    rang: Record<string, number>;
    snooze?: { id: string; slot: number; until: number; ringMs: number };
    ringing?: { id: string; slot: number; since: number };
}

export const ALARMS_KEY = 'beacon.alarms';
export const ALARM_STATE_KEY = 'beacon.alarmState';
/** A time missed by up to this still rings (AlarmPlan.GRACE_MS) */
export const GRACE_MS = 10 * 60_000;
export const SUNRISE_CHOICES = [5, 10, 15, 20, 30];
/** How long the volume takes to rise, in seconds (0: the end volume at once) */
export const RAMP_CHOICES = [0, 30, 60, 120, 300, 600];

/** "30 s", "1 min", "At once" */
export function rampText(sec: number): string {
    if (sec <= 0) return 'At once';
    return sec < 60 ? `${sec} s` : `${Math.round(sec / 60)} min`;
}

/** The sound row's line: "Starts at 5 %, 100 % after 1 min." */
export function volumeText(a: Pick<Alarm, 'volStart' | 'volEnd' | 'rampSec'>): string {
    if (a.rampSec <= 0 || a.volStart === a.volEnd) return `Rings at ${a.volEnd} %.`;
    return `Starts at ${a.volStart} %, ${a.volEnd} % after ${rampText(a.rampSec)}.`;
}

export function newAlarm(now = Date.now()): Alarm {
    return {
        id: randomHex(6),
        name: '',
        time: '07:00',
        days: [],
        enabled: true,
        armed: now,
        tagUid: '',
        tagName: '',
        sound: '',
        soundName: '',
        vibrate: true,
        sunrise: false,
        sunriseMin: 15,
        volStart: 5,
        volEnd: 100,
        rampSec: 60,
    };
}

/** The first time strictly after `after` on one of the days (every day when empty) at `time`, local. */
export function nextSlot(after: number, days: number[], time: string): number {
    const [hh, mm] = time.split(':').map(Number) as [number, number];
    const on = days.length ? days : [1, 2, 3, 4, 5, 6, 7];
    const base = new Date(after);
    for (let i = 0; i <= 8; i++) {
        // A time in the DST gap: the Date constructor moves it forward, like ZonedDateTime.of
        const d = new Date(base.getFullYear(), base.getMonth(), base.getDate() + i, hh, mm, 0, 0);
        const iso = ((d.getDay() + 6) % 7) + 1;
        if (on.includes(iso) && d.getTime() > after) return d.getTime();
    }
    return after + 7 * 86400_000;
}

/** When it rings next, or null (off, or a once alarm already rung or missed). */
export function nextRing(a: Alarm, rang: number | undefined, now = Date.now()): number | null {
    if (!a.enabled) return null;
    const floor = Math.max(rang ?? -Infinity, a.armed, now - GRACE_MS);
    if (!a.days.length) {
        const slot = nextSlot(a.armed, [], a.time);
        return slot > floor ? slot : null;
    }
    return nextSlot(floor, a.days, a.time);
}

/** On, and it will ring (a once alarm that rang shows off) */
export const isOn = (a: Alarm, st: AlarmState, now = Date.now()) => nextRing(a, st.rang[a.id], now) !== null;

/** The soonest alarm (or the snooze) and when. */
export function nextOf(alarms: Alarm[], st: AlarmState, now = Date.now()): { alarm: Alarm; at: number } | null {
    let best: { alarm: Alarm; at: number } | null = null;
    const sn = st.snooze;
    if (sn) {
        const a = alarms.find((x) => x.id === sn.id && x.enabled);
        if (a && sn.until > now) best = { alarm: a, at: sn.until };
    }
    for (const a of alarms) {
        const at = nextRing(a, st.rang[a.id], now);
        if (at !== null && (!best || at < best.at)) best = { alarm: a, at };
    }
    return best;
}

const DAYS = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];

/** "22:23": the app's 24-hour clock, whatever the phone's language (AlarmPlan.clock) */
export function clock24(ms: number): string {
    const d = new Date(ms);
    return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`;
}

/** "Sat 22:23", in English like the rest of the app */
export function dayClock(ms: number): string {
    return `${DAYS[(new Date(ms).getDay() + 6) % 7]} ${clock24(ms)}`;
}

/** "Once", "Every day", "Weekdays", "Weekends", "Mon, Wed, Fri" */
export function repeatText(days: number[]): string {
    const d = [...days].sort();
    if (!d.length) return 'Once';
    if (d.length === 7) return 'Every day';
    if (d.join() === '1,2,3,4,5') return 'Weekdays';
    if (d.join() === '6,7') return 'Weekends';
    return d.map((x) => DAYS[x - 1]).join(', ');
}

/** "Rings in 7 h 12 min", "Rings in 2 days", "Rings in 5 min" */
export function ringsIn(at: number, now = Date.now()): string {
    const min = Math.max(1, Math.round((at - now) / 60_000));
    if (min < 60) return `Rings in ${min} min`;
    const h = Math.floor(min / 60);
    if (h < 24) return `Rings in ${h} h${min % 60 ? ` ${min % 60} min` : ''}`;
    const days = Math.round(h / 24);
    return `Rings in ${days} ${days === 1 ? 'day' : 'days'}`;
}

/** Turned on (or saved): it counts from now, so a time that just passed waits for its next day. */
export const armedNow = (a: Alarm, now = Date.now()): Alarm => ({ ...a, armed: now });

export function alarmProblem(a: Alarm): string | null {
    if (!/^([01]\d|2[0-3]):[0-5]\d$/.test(a.time)) return 'Times look like 07:00.';
    if (!a.tagUid) return 'Choose the tag that stops it.';
    return null;
}

/** Reads one stored alarm, filling what's missing (a backup, an older version). */
export function readAlarm(v: unknown): Alarm | null {
    if (typeof v !== 'object' || v === null) return null;
    const o = v as Record<string, unknown>;
    const s = (k: string) => (typeof o[k] === 'string' ? (o[k] as string) : '');
    if (!s('id')) return null;
    const base = newAlarm(typeof o.armed === 'number' ? o.armed : 0);
    return {
        ...base,
        id: s('id'),
        name: s('name'),
        time: /^\d\d:\d\d$/.test(s('time')) ? s('time') : base.time,
        days: Array.isArray(o.days) ? [...new Set(o.days.filter((d): d is number => Number.isInteger(d) && d >= 1 && d <= 7))].sort() : [], // prettier-ignore
        enabled: o.enabled !== false,
        tagUid: s('tagUid'),
        tagName: s('tagName'),
        sound: s('sound'),
        soundName: s('soundName'),
        vibrate: o.vibrate !== false,
        sunrise: o.sunrise === true,
        sunriseMin: typeof o.sunriseMin === 'number' ? Math.min(60, Math.max(1, Math.round(o.sunriseMin))) : 15,
        ...readVolume(o),
    };
}

/** Same bounds as AlarmPlan.parse: the end 10–100 %, the start 0 % up to the end, the rise at most 10 min */
function readVolume(o: Record<string, unknown>): Pick<Alarm, 'volStart' | 'volEnd' | 'rampSec'> {
    const n = (k: string, d: number) => (typeof o[k] === 'number' ? Math.round(o[k] as number) : d);
    const volEnd = Math.min(100, Math.max(10, n('volEnd', 100)));
    return {
        volEnd,
        volStart: Math.min(volEnd, Math.max(0, n('volStart', 5))),
        rampSec: Math.min(600, Math.max(0, n('rampSec', 60))),
    };
}
