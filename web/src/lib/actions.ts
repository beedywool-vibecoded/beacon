// Tag automations: a tag written with an automation's record (records.ts `beacon`) runs its steps
// when it touches the phone, even with Beacon closed. The list is kept in Preferences under
// AUTOMATIONS_KEY, where the native side reads it (android/…/automation/Steps.kt): the field names
// below and in steps.ts are a contract with that file. No Vue here: node tests import it.
import type { IconName } from '@beedywool/kit/components/Icon.vue';
import { listProblem, newStep, randomHex, stepNeeds, type Need, type OnError, type Step } from './steps.ts';

export { randomHex };

export interface Automation {
    id: string;
    /** A secret written on the tag with the id: an app faking a tag can't guess it */
    key: string;
    name: string;
    icon: string;
    /**
     * What each tap does. One list: the same every time. Several: they take turns (tap 1 runs the
     * first, tap 2 the second…, then the first again), counted on the phone per automation.
     */
    turns: Step[][];
    /** Ask before running: nothing, a notification with Run, or a popup with Run */
    confirm: 'none' | 'notification' | 'popup';
    /** What a failed step does unless the step says otherwise */
    onError: OnError;
    /** 2 since Beacon 0.2.0 (steps); 0.1 kept `actions` */
    v: 2;
}

export const AUTOMATIONS_KEY = 'beacon.automations';

export function newAutomation(): Automation {
    return {
        id: randomHex(6),
        key: randomHex(12),
        name: '',
        icon: 'bolt',
        turns: [[]],
        confirm: 'none',
        onError: 'continue',
        v: 2,
    };
}

// --- 0.1 automations ("actions") ---------------------------------------------------------------

interface OldAction {
    type: string;
    [k: string]: unknown;
}

/** A 0.1 action as a step (the native side reads both, this keeps the editor on steps only). */
export function stepFromAction(a: OldAction): Step | null {
    const str = (k: string) => (typeof a[k] === 'string' ? (a[k] as string) : '');
    switch (a.type) {
        case 'open_app':
            return { ...newStep('open_app'), package: str('package'), label: str('label') };
        case 'open_url':
            return { ...newStep('open_url'), url: str('url') };
        case 'wifi':
        case 'bluetooth':
            return { ...newStep('panel'), panel: a.type };
        case 'dnd':
        case 'flashlight':
        case 'ringer':
        case 'shield':
            return { ...newStep(a.type), mode: str('mode') || undefined } as Step;
        case 'volume':
            return { ...newStep('volume'), stream: str('stream') || 'media', level: Number(a.level ?? 50) };
        case 'intent': {
            const s: Step = { ...newStep('open_url'), url: str('uri') };
            if (str('package')) s.package = str('package');
            return s;
        }
        default:
            return null;
    }
}

const isObj = (v: unknown): v is Record<string, unknown> => typeof v === 'object' && v !== null && !Array.isArray(v);

/** Any stored automation (0.1 or 0.2) as a 0.2 one; null when it has no id or key. */
export function migrateAutomation(raw: unknown): Automation | null {
    if (!isObj(raw)) return null;
    const id = typeof raw.id === 'string' ? raw.id : '';
    const key = typeof raw.key === 'string' ? raw.key : '';
    if (!id || !key) return null;
    let turns: Step[][];
    if (Array.isArray(raw.turns) && raw.turns.length) {
        turns = raw.turns.map((t) => (Array.isArray(t) ? (t.filter(isObj) as unknown as Step[]) : []));
    } else {
        const old = Array.isArray(raw.actions) ? raw.actions.filter(isObj) : [];
        turns = [old.map((a) => stepFromAction(a as OldAction)).filter((s): s is Step => !!s)];
    }
    return {
        id,
        key,
        name: typeof raw.name === 'string' ? raw.name : '',
        icon: typeof raw.icon === 'string' && raw.icon ? raw.icon : 'bolt',
        turns,
        confirm: raw.confirm === 'notification' || raw.confirm === 'popup' ? raw.confirm : 'none',
        onError: raw.onError === 'stop' ? 'stop' : 'continue',
        v: 2,
    };
}

// --- Checks and summaries ----------------------------------------------------------------------

export function automationProblem(a: Automation): string | null {
    if (!a.name.trim()) return 'Give it a name.';
    if (!a.turns.some((t) => t.length)) return 'Add a step.';
    if (a.turns.length > 1 && a.turns.some((t) => !t.length)) return 'Every tap needs a step.';
    for (const t of a.turns) {
        const p = listProblem(t);
        if (p) return p;
    }
    return null;
}

/** Everything Android must allow for this automation. */
export const automationNeeds = (a: Automation): Need[] => stepNeeds(a.turns.flat());

/** Whether any step needs Do Not Disturb access (0.1's notice, kept for Settings). */
export const needsDndAccess = (a: Automation) => automationNeeds(a).includes('dnd');

export const automationIcon = (a: Automation) => (a.icon || 'bolt') as IconName;

export const stepCount = (a: Automation) => a.turns.reduce((n, t) => n + t.length, 0);
