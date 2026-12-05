// Tag automations: a tag written with an automation's record (records.ts `beacon`) runs its actions
// when it touches the phone, even with Beacon closed. The list is kept in Preferences under
// AUTOMATIONS_KEY, where the native side reads it (android/…/automation/Automations.kt): the field
// names below are a contract with that file. No Vue here: node tests import it.
import type { IconName } from '@beedywool/kit/components/Icon.vue';

export type Toggle = 'on' | 'off' | 'toggle';
export type Ringer = 'normal' | 'vibrate' | 'silent';
export type Stream = 'ring' | 'media' | 'alarm';

export type Action =
    | { type: 'open_app'; package: string; label?: string }
    | { type: 'open_url'; url: string }
    | { type: 'wifi' }
    | { type: 'bluetooth' }
    | { type: 'dnd'; mode: Toggle }
    | { type: 'flashlight'; mode: Toggle }
    | { type: 'ringer'; mode: Ringer }
    | { type: 'volume'; stream: Stream; level: number }
    | { type: 'intent'; uri: string; package: string }
    | { type: 'shield'; mode: 'on' | 'off' };

export type ActionType = Action['type'];

export interface Automation {
    id: string;
    /** A secret written on the tag with the id: an app faking a tag can't guess it */
    key: string;
    name: string;
    actions: Action[];
}

export const AUTOMATIONS_KEY = 'beacon.automations';

export interface ActionKind {
    type: ActionType;
    label: string;
    icon: IconName;
    /** What Android allows, said once under the action (one short line) */
    note?: string;
    /** Needs Do Not Disturb access (notification policy) */
    needsDnd?: boolean;
}

export const ACTION_KINDS: ActionKind[] = [
    { type: 'open_app', label: 'Open an app', icon: 'apps' },
    { type: 'open_url', label: 'Open a link', icon: 'link' },
    { type: 'flashlight', label: 'Flashlight', icon: 'flashlight' },
    { type: 'dnd', label: 'Do Not Disturb', icon: 'dnd', needsDnd: true },
    { type: 'ringer', label: 'Ring mode', icon: 'ringer', needsDnd: true },
    { type: 'volume', label: 'Volume', icon: 'volume' },
    { type: 'wifi', label: 'Wi-Fi', icon: 'wifi', note: 'Opens the Wi-Fi panel: Android only lets you switch it.' },
    {
        type: 'bluetooth',
        label: 'Bluetooth',
        icon: 'bluetooth',
        note: 'Opens Bluetooth settings: Android only lets you switch it.',
    },
    { type: 'intent', label: 'Send to another app', icon: 'deepLink', note: 'A link like spotify: or intent://' },
    { type: 'shield', label: 'Shield', icon: 'shield', note: 'Needs the Shield app.' },
];

export function actionKind(type: ActionType): ActionKind {
    return ACTION_KINDS.find((k) => k.type === type) ?? ACTION_KINDS[0]!;
}

export function emptyAction(type: ActionType): Action {
    switch (type) {
        case 'open_app':
            return { type, package: '' };
        case 'open_url':
            return { type, url: '' };
        case 'wifi':
        case 'bluetooth':
            return { type };
        case 'dnd':
            return { type, mode: 'on' };
        case 'flashlight':
            return { type, mode: 'toggle' };
        case 'ringer':
            return { type, mode: 'vibrate' };
        case 'volume':
            return { type, stream: 'media', level: 50 };
        case 'intent':
            return { type, uri: '', package: '' };
        case 'shield':
            return { type, mode: 'on' };
    }
}

const TOGGLE: Record<Toggle, string> = { on: 'on', off: 'off', toggle: 'on or off' };
const RINGER: Record<Ringer, string> = { normal: 'Ring', vibrate: 'Vibrate', silent: 'Silent' };
const STREAM: Record<Stream, string> = { ring: 'Ring', media: 'Media', alarm: 'Alarm' };

export const TOGGLE_CHOICES: { value: Toggle; label: string }[] = [
    { value: 'on', label: 'On' },
    { value: 'off', label: 'Off' },
    { value: 'toggle', label: 'Switch' },
];
export const RINGER_CHOICES = (Object.keys(RINGER) as Ringer[]).map((value) => ({ value, label: RINGER[value] }));
export const STREAM_CHOICES = (Object.keys(STREAM) as Stream[]).map((value) => ({ value, label: STREAM[value] }));

/** One line for an action in a list ("Flashlight on or off", "Volume: media 50 %"). */
export function actionSummary(a: Action): string {
    switch (a.type) {
        case 'open_app':
            return `Open ${a.label || a.package || 'an app'}`;
        case 'open_url':
            return `Open ${a.url || 'a link'}`;
        case 'wifi':
            return 'Wi-Fi panel';
        case 'bluetooth':
            return 'Bluetooth settings';
        case 'dnd':
            return `Do Not Disturb ${TOGGLE[a.mode]}`;
        case 'flashlight':
            return `Flashlight ${TOGGLE[a.mode]}`;
        case 'ringer':
            return `Ring mode: ${RINGER[a.mode].toLowerCase()}`;
        case 'volume':
            return `Volume: ${STREAM[a.stream].toLowerCase()} ${a.level} %`;
        case 'intent':
            return a.uri || 'Send to another app';
        case 'shield':
            return `Shield ${a.mode}`;
    }
}

export function actionProblem(a: Action): string | null {
    switch (a.type) {
        case 'open_app':
            return a.package ? null : 'Choose an app.';
        case 'open_url':
            try {
                new URL(a.url.trim());
                return null;
            } catch {
                return 'Type a full link (https://…).';
            }
        case 'volume':
            return a.level >= 0 && a.level <= 100 ? null : 'Volume goes from 0 to 100.';
        case 'intent':
            return /^[a-z][a-z0-9+.-]*:/i.test(a.uri.trim()) ? null : 'Type a link with a scheme (app:…).';
        default:
            return null;
    }
}

export function automationProblem(a: Automation): string | null {
    if (!a.name.trim()) return 'Give it a name.';
    if (!a.actions.length) return 'Add an action.';
    for (const act of a.actions) {
        const p = actionProblem(act);
        if (p) return p;
    }
    return null;
}

/** Hex of `bytes` random bytes: automation ids and their tag secrets. */
export function randomHex(bytes: number): string {
    const b = new Uint8Array(bytes);
    crypto.getRandomValues(b);
    return Array.from(b, (x) => x.toString(16).padStart(2, '0')).join('');
}

export function newAutomation(): Automation {
    return { id: randomHex(6), key: randomHex(12), name: '', actions: [] };
}

/** Whether any action needs Do Not Disturb access. */
export const needsDndAccess = (a: Automation) => a.actions.some((x) => actionKind(x.type).needsDnd);
