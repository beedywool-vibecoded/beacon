// Chores: something to do again and again (water the plants, take the bins out). Tapping the
// chore's tag (or Done in the app) marks it done and restarts its timer; when it is due, an ongoing
// notification stays until it is done. Definitions are written here (CHORES_KEY); the native side
// keeps when each was done (CHORE_DONE_KEY), arms one alarm for the next due chore and posts the
// notifications (android/…/chores/). The schedule maths below is the same as chores/Schedule.kt
// (both tested on the same cases). No Vue here: node tests import it.
import type { IconName } from '@beedywool/kit/components/Icon.vue';
import { randomHex } from './steps.ts';

export type ChoreSchedule =
    /** Every N hours or days from the last time it was done */
    | { kind: 'every'; every: number; unit: 'hours' | 'days' }
    /** On fixed days at a time ("Tuesday 20:00"); days 1 = Monday … 7 = Sunday */
    | { kind: 'weekly'; days: number[]; time: string };

export interface Chore {
    id: string;
    /** Secret written on its tag with the id, like an automation's */
    key: string;
    name: string;
    icon: string;
    schedule: ChoreSchedule;
    /** When it was made: the timer of a chore never done starts here */
    created: number;
}

export const CHORES_KEY = 'beacon.chores';
/** Native: { choreId: [ms, …] } oldest first, the last 30 */
export const CHORE_DONE_KEY = 'beacon.choreDone';

/** Doing a fixed-time chore up to 12 h before its time counts for that time. */
export const EARLY_MS = 12 * 3600_000;

export const CHORE_ICONS: IconName[] = [
    'chores',
    'plant',
    'water',
    'laundry',
    'trash',
    'dishes',
    'vacuum',
    'pets',
    'feed',
    'medication',
    'bed',
    'kitchen',
    'bathtub',
    'car',
    'bike',
    'shopping',
    'gym',
    'coffee',
];

export function newChore(now = Date.now()): Chore {
    return {
        id: randomHex(6),
        key: randomHex(12),
        name: '',
        icon: 'chores',
        schedule: { kind: 'every', every: 3, unit: 'days' },
        created: now,
    };
}

/** The first time after `t` that falls on one of the days at the time (local time). */
export function nextSlot(t: number, days: number[], time: string): number {
    const [hh, mm] = time.split(':').map(Number) as [number, number];
    const base = new Date(t);
    for (let i = 0; i <= 7; i++) {
        const d = new Date(base.getFullYear(), base.getMonth(), base.getDate() + i, hh, mm, 0, 0);
        const iso = ((d.getDay() + 6) % 7) + 1;
        if (days.includes(iso) && d.getTime() > t) return d.getTime();
    }
    return t + 7 * 86400_000;
}

/** When a chore is next due, given when it was last done (or made). */
export function dueAt(c: Chore, lastDone: number | null): number {
    const last = lastDone ?? c.created;
    const s = c.schedule;
    if (s.kind === 'every') {
        const n = Math.max(1, Math.round(s.every));
        if (s.unit === 'hours') return last + n * 3600_000;
        // Calendar days: the same local time N days later, whatever DST does in between
        const d = new Date(last);
        d.setDate(d.getDate() + n);
        return d.getTime();
    }
    if (!s.days.length) return Infinity;
    const next = nextSlot(last, s.days, s.time);
    // Done a little early (never done counts as on time): that slot is already covered
    return lastDone !== null && next - last < EARLY_MS ? nextSlot(next, s.days, s.time) : next;
}

export type ChoreState = 'ok' | 'soon' | 'due';

export interface ChoreStatus {
    due: number;
    state: ChoreState;
    /** 0..1: how much of the time between the last done and due has passed (1 when due) */
    progress: number;
}

export function choreStatus(c: Chore, lastDone: number | null, now = Date.now()): ChoreStatus {
    const due = dueAt(c, lastDone);
    const from = lastDone ?? c.created;
    const span = Math.max(1, due - from);
    const progress = Math.min(1, Math.max(0, (now - from) / span));
    const state: ChoreState = now >= due ? 'due' : progress >= 0.75 ? 'soon' : 'ok';
    return { due, state, progress };
}

/** "Due in 2 days", "Due in 3 h", "Overdue by 20 min", "Due now". */
export function dueText(due: number, now = Date.now()): string {
    const d = due - now;
    const abs = Math.abs(d);
    const unit =
        abs < 60_000
            ? ''
            : abs < 3600_000
              ? `${Math.round(abs / 60_000)} min`
              : abs < 48 * 3600_000
                ? `${Math.round(abs / 3600_000)} h`
                : `${Math.round(abs / 86400_000)} days`;
    if (!unit) return 'Due now';
    return d > 0 ? `Due in ${unit}` : `Overdue by ${unit}`;
}

const DAYS = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];

export function scheduleText(s: ChoreSchedule): string {
    if (s.kind === 'every') {
        const n = Math.max(1, Math.round(s.every));
        const u = s.unit === 'hours' ? (n === 1 ? 'hour' : 'hours') : n === 1 ? 'day' : 'days';
        return n === 1 ? `Every ${u}` : `Every ${n} ${u}`;
    }
    const d = [...s.days].sort();
    const days = d.length === 7 ? 'Every day' : d.join() === '1,2,3,4,5' ? 'Weekdays' : d.map((x) => DAYS[x - 1]).join(', '); // prettier-ignore
    return `${days} at ${s.time}`;
}

export function choreProblem(c: Chore): string | null {
    if (!c.name.trim()) return 'Give it a name.';
    const s = c.schedule;
    if (s.kind === 'every') return s.every >= 1 && s.every <= 365 ? null : 'Choose 1 to 365.';
    if (!s.days.length) return 'Choose at least one day.';
    return /^([01]\d|2[0-3]):[0-5]\d$/.test(s.time) ? null : 'Times look like 20:00.';
}
