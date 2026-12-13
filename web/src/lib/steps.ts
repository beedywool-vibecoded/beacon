// What an automation does: an ordered list of steps that read like sentences ("Turn on Do Not
// Disturb", "Wait 5 seconds"). The same JSON is read by the native engine (android/…/automation/
// Steps.kt, Engine.kt) when a tag touches the phone, with Beacon's UI never started: every field
// name below is a contract with that side. No Vue here: node tests import it.
//
// One flat Step shape (every field optional except id and type) instead of a union of ~50 kinds:
// the editors bind fields directly and the native side reads a plain JSON object.
import type { IconName } from '@beedywool/kit/components/Icon.vue';

export type StepType =
    // Phone
    | 'dnd'
    | 'ringer'
    | 'volume'
    | 'flashlight'
    | 'brightness'
    | 'screen_timeout'
    | 'rotate'
    | 'vibrate'
    | 'clipboard'
    | 'call'
    | 'sms'
    | 'alarm'
    | 'timer'
    | 'camera'
    | 'panel'
    | 'settings'
    // Media
    | 'media'
    | 'speak'
    | 'navigate'
    // Lights
    | 'lights'
    // Apps
    | 'open_app'
    | 'shortcut'
    | 'pwa'
    | 'tasker'
    | 'macrodroid'
    | 'shield'
    // Web
    | 'open_url'
    | 'http'
    | 'intent'
    // Show
    | 'notify'
    | 'popup'
    | 'toast'
    | 'read_tag'
    // Logic
    | 'wait'
    | 'if'
    | 'repeat'
    | 'set_var'
    | 'chore_done'
    | 'stop'
    // Your apps (server presets, later): a preset becomes one of the steps above, see presets.ts
    | 'preset';

export type Toggle = 'on' | 'off' | 'toggle';
export type OnError = 'stop' | 'continue';

export interface KeyValue {
    key: string;
    value: string;
}

/** A typed extra of a custom intent */
export interface Extra {
    key: string;
    type: 'string' | 'int' | 'long' | 'bool' | 'float' | 'uri';
    value: string;
}

/** A button under a notification: it runs another automation */
export interface NotifyButton {
    label: string;
    automation: string;
}

export type ConditionType = 'time' | 'days' | 'wifi' | 'battery' | 'charging' | 'headphones' | 'dnd' | 'var';

export interface Condition {
    type: ConditionType;
    /** time: "22:00" to "06:30" (may cross midnight) */
    from?: string;
    to?: string;
    /** days: 1 = Monday … 7 = Sunday */
    days?: number[];
    /** wifi: the network's name */
    ssid?: string;
    /** battery: 'below' | 'above'; var: '=' | '!=' | '<' | '>' | 'contains' */
    op?: string;
    level?: number;
    /** charging, headphones, dnd, wifi: true = is, false = is not (default true) */
    is?: boolean;
    /** var: the variable's name and the value it is compared with (may use {variables}) */
    name?: string;
    value?: string;
}

export interface Step {
    /** Stable id: list keys in the editor, the run log */
    id: string;
    type: StepType;
    // --- Common choices
    mode?: string;
    /** Shield mode step: the mode's id (its name is kept in `label`) and on / off / switch */
    modeId?: string;
    state?: Toggle;
    level?: number;
    stream?: string;
    seconds?: number;
    hour?: number;
    minute?: number;
    text?: string;
    title?: string;
    // --- Apps, links, intents
    package?: string;
    label?: string;
    url?: string;
    app?: string;
    path?: string;
    shortcut?: string;
    action?: string;
    data?: string;
    mime?: string;
    component?: string;
    categories?: string[];
    extras?: Extra[];
    target?: 'activity' | 'broadcast' | 'service';
    // --- Phone
    number?: string;
    direct?: boolean;
    pattern?: string;
    address?: string;
    panel?: string;
    page?: string;
    // --- HTTP
    method?: string;
    headers?: KeyValue[];
    body?: string;
    auth?: 'none' | 'basic' | 'bearer';
    user?: string;
    password?: string;
    token?: string;
    timeout?: number;
    // --- Show
    buttons?: NotifyButton[];
    copy?: boolean;
    // --- Logic
    times?: number;
    steps?: Step[];
    then?: Step[];
    else?: Step[];
    conds?: Condition[];
    any?: boolean;
    name?: string;
    value?: string;
    op?: string;
    chore?: string;
    minutes?: number;
    // --- Lights
    color?: string;
    effect?: number;
    speed?: number;
    white?: number;
    // --- Your apps
    preset?: string;
    /** The app a step came from ("Your apps", lib/appLinks.ts): its requests follow the connection */
    src?: string;
    /** How a step from an app reads and looks ("Parcel: show my parcels"); the native side ignores it */
    from?: { app: string; label: string; icon: IconName };
    // --- "More options" on every step
    /** Run this step only when these hold (all of them, or any with `whenAny`) */
    when?: Condition[];
    whenAny?: boolean;
    /** What a failure does; unset: the automation's choice */
    onError?: OnError;
}

export type Category = 'phone' | 'media' | 'lights' | 'apps' | 'web' | 'show' | 'logic' | 'yourApps';

export const CATEGORIES: { id: Category; label: string; icon: IconName }[] = [
    { id: 'phone', label: 'Phone', icon: 'phone' },
    { id: 'media', label: 'Media', icon: 'media' },
    { id: 'lights', label: 'Lights', icon: 'lightbulb' },
    { id: 'apps', label: 'Apps', icon: 'apps' },
    { id: 'web', label: 'Web', icon: 'web' },
    { id: 'show', label: 'Show', icon: 'show' },
    { id: 'logic', label: 'Logic', icon: 'logic' },
    { id: 'yourApps', label: 'Your apps', icon: 'yourApps' },
];

/** What a step needs from Android, asked once in the editor (Allow) */
export type Need =
    | 'dnd'
    | 'writeSettings'
    | 'notifications'
    | 'location'
    | 'bluetooth'
    | 'localNetwork'
    | 'callPhone'
    | 'sendSms'
    | 'light'
    | 'exactAlarm'
    | 'fullScreen'
    | 'overlay';

/** One tile of "Add a step": a kind of step, maybe with some fields set already. */
export interface StepEntry {
    /** Unique among entries */
    key: string;
    type: StepType;
    cat: Category;
    label: string;
    icon: IconName;
    /** Fields set on the new step (on top of the type's defaults) */
    preset?: Partial<Step>;
    /** Extra words the search matches */
    words?: string;
}

export const STEP_ENTRIES: StepEntry[] = [
    // Phone
    { key: 'dnd', type: 'dnd', cat: 'phone', label: 'Do Not Disturb', icon: 'dnd', words: 'silence quiet' },
    { key: 'ringer', type: 'ringer', cat: 'phone', label: 'Ring mode', icon: 'ringer', words: 'silent vibrate' },
    { key: 'volume', type: 'volume', cat: 'phone', label: 'Volume', icon: 'volume', words: 'sound loud' },
    { key: 'flashlight', type: 'flashlight', cat: 'phone', label: 'Flashlight', icon: 'flashlight', words: 'torch' },
    { key: 'brightness', type: 'brightness', cat: 'phone', label: 'Brightness', icon: 'brightness', words: 'screen' },
    {
        key: 'screen_timeout',
        type: 'screen_timeout',
        cat: 'phone',
        label: 'Screen timeout',
        icon: 'screenTimeout',
        words: 'sleep',
    },
    { key: 'rotate', type: 'rotate', cat: 'phone', label: 'Auto-rotate', icon: 'rotate', words: 'rotation' },
    { key: 'vibrate', type: 'vibrate', cat: 'phone', label: 'Vibrate', icon: 'vibrate', words: 'buzz' },
    { key: 'clipboard', type: 'clipboard', cat: 'phone', label: 'Copy text', icon: 'copy', words: 'clipboard' },
    { key: 'alarm', type: 'alarm', cat: 'phone', label: 'Set an alarm', icon: 'alarmAdd', words: 'wake clock' },
    { key: 'timer', type: 'timer', cat: 'phone', label: 'Start a timer', icon: 'timer', words: 'countdown' },
    { key: 'call', type: 'call', cat: 'phone', label: 'Call', icon: 'call', words: 'phone dial' },
    { key: 'sms', type: 'sms', cat: 'phone', label: 'Text message', icon: 'sms', words: 'sms message' },
    { key: 'camera', type: 'camera', cat: 'phone', label: 'Camera', icon: 'camera', words: 'photo picture' },
    { key: 'wifi', type: 'panel', cat: 'phone', label: 'Wi-Fi', icon: 'wifi', preset: { panel: 'wifi' } },
    {
        key: 'bluetooth',
        type: 'panel',
        cat: 'phone',
        label: 'Bluetooth',
        icon: 'bluetooth',
        preset: { panel: 'bluetooth' },
    },
    { key: 'nfc', type: 'panel', cat: 'phone', label: 'NFC', icon: 'nfcPanel', preset: { panel: 'nfc' } },
    {
        key: 'location',
        type: 'panel',
        cat: 'phone',
        label: 'Location',
        icon: 'location',
        preset: { panel: 'location' },
        words: 'gps',
    },
    {
        key: 'hotspot',
        type: 'panel',
        cat: 'phone',
        label: 'Hotspot',
        icon: 'hotspot',
        preset: { panel: 'hotspot' },
        words: 'tethering',
    },
    {
        key: 'internet',
        type: 'panel',
        cat: 'phone',
        label: 'Internet',
        icon: 'internet',
        preset: { panel: 'internet' },
        words: 'mobile data',
    },
    { key: 'settings', type: 'settings', cat: 'phone', label: 'Settings page', icon: 'settings' },
    // Media
    { key: 'play_pause', type: 'media', cat: 'media', label: 'Play or pause', icon: 'playPause', preset: { mode: 'play_pause' }, words: 'music' }, // prettier-ignore
    { key: 'play', type: 'media', cat: 'media', label: 'Play', icon: 'play', preset: { mode: 'play' }, words: 'music' },
    { key: 'pause', type: 'media', cat: 'media', label: 'Pause', icon: 'pause', preset: { mode: 'pause' }, words: 'music' }, // prettier-ignore
    { key: 'next', type: 'media', cat: 'media', label: 'Next track', icon: 'next', preset: { mode: 'next' }, words: 'skip song' }, // prettier-ignore
    { key: 'previous', type: 'media', cat: 'media', label: 'Previous track', icon: 'previous', preset: { mode: 'previous' } }, // prettier-ignore
    { key: 'media_volume', type: 'volume', cat: 'media', label: 'Media volume', icon: 'volume', preset: { stream: 'media' } }, // prettier-ignore
    { key: 'speak', type: 'speak', cat: 'media', label: 'Say something', icon: 'speak', words: 'speak voice tts' },
    { key: 'navigate', type: 'navigate', cat: 'media', label: 'Directions', icon: 'navigate', words: 'maps navigation drive' }, // prettier-ignore
    // Lights (the LED strip, over Bluetooth, without opening anything)
    { key: 'lights_on', type: 'lights', cat: 'lights', label: 'Lights on', icon: 'power', preset: { mode: 'on' } },
    { key: 'lights_off', type: 'lights', cat: 'lights', label: 'Lights off', icon: 'power', preset: { mode: 'off' } },
    { key: 'lights_color', type: 'lights', cat: 'lights', label: 'Lights color', icon: 'palette', preset: { mode: 'color' } }, // prettier-ignore
    { key: 'lights_white', type: 'lights', cat: 'lights', label: 'Lights white', icon: 'white', preset: { mode: 'white' }, words: 'warm cool' }, // prettier-ignore
    { key: 'lights_brightness', type: 'lights', cat: 'lights', label: 'Lights brightness', icon: 'brightness', preset: { mode: 'brightness' } }, // prettier-ignore
    { key: 'lights_effect', type: 'lights', cat: 'lights', label: 'Lights effect', icon: 'effect', preset: { mode: 'effect' }, words: 'animation strobe fade' }, // prettier-ignore
    // Apps
    { key: 'open_app', type: 'open_app', cat: 'apps', label: 'Open an app', icon: 'apps' },
    { key: 'shortcut', type: 'shortcut', cat: 'apps', label: 'App shortcut', icon: 'shortcut' },
    {
        key: 'pwa',
        type: 'pwa',
        cat: 'apps',
        label: 'Your web apps',
        icon: 'pwa',
        words: 'website web app page link pwa',
    },
    { key: 'tasker', type: 'tasker', cat: 'apps', label: 'Tasker task', icon: 'tasker' },
    { key: 'macrodroid', type: 'macrodroid', cat: 'apps', label: 'MacroDroid macro', icon: 'macro' },
    { key: 'shield_on', type: 'shield', cat: 'apps', label: 'Shield on', icon: 'shieldOn', preset: { mode: 'on' } },
    { key: 'shield_off', type: 'shield', cat: 'apps', label: 'Shield off', icon: 'shieldOn', preset: { mode: 'off' } },
    { key: 'shield_pause', type: 'shield', cat: 'apps', label: 'Pause Shield', icon: 'shieldPause', preset: { mode: 'pause', minutes: 5 } }, // prettier-ignore
    { key: 'shield_mode', type: 'shield', cat: 'apps', label: 'Shield mode', icon: 'shieldMode', preset: { mode: 'mode' } }, // prettier-ignore
    // Web
    { key: 'open_url', type: 'open_url', cat: 'web', label: 'Open a link', icon: 'link', words: 'deep link url' },
    { key: 'http', type: 'http', cat: 'web', label: 'Web request', icon: 'http', words: 'http api webhook' },
    { key: 'intent', type: 'intent', cat: 'web', label: 'Custom intent', icon: 'intentBuild', words: 'broadcast activity service' }, // prettier-ignore
    // Show
    { key: 'notify', type: 'notify', cat: 'show', label: 'Notification', icon: 'bell' },
    { key: 'popup', type: 'popup', cat: 'show', label: 'Popup', icon: 'popup', words: 'card message' },
    { key: 'toast', type: 'toast', cat: 'show', label: 'Short message', icon: 'toast', words: 'toast' },
    { key: 'read_tag', type: 'read_tag', cat: 'show', label: 'Show the tag', icon: 'readTag', words: 'read contents password' }, // prettier-ignore
    // Logic
    { key: 'wait', type: 'wait', cat: 'logic', label: 'Wait', icon: 'wait', words: 'delay pause' },
    { key: 'if', type: 'if', cat: 'logic', label: 'Only if…', icon: 'branch', words: 'condition if else' },
    { key: 'repeat', type: 'repeat', cat: 'logic', label: 'Repeat', icon: 'repeat', words: 'loop times' },
    { key: 'set_var', type: 'set_var', cat: 'logic', label: 'Remember a value', icon: 'variable', words: 'variable counter' }, // prettier-ignore
    { key: 'chore_done', type: 'chore_done', cat: 'logic', label: 'Chore done', icon: 'choreDone' },
    { key: 'stop', type: 'stop', cat: 'logic', label: 'Stop here', icon: 'stop', words: 'end' },
];

/** The fields a new step of a type starts with. */
export function stepDefaults(type: StepType): Partial<Step> {
    switch (type) {
        case 'dnd':
            return { mode: 'on' };
        case 'flashlight':
        case 'rotate':
            return { mode: 'toggle' };
        case 'ringer':
            return { mode: 'vibrate' };
        case 'volume':
            return { stream: 'media', level: 50 };
        case 'brightness':
            return { level: 50, mode: 'level' };
        case 'screen_timeout':
            return { seconds: 60 };
        case 'vibrate':
            return { pattern: '200, 100, 200' };
        case 'clipboard':
        case 'toast':
        case 'speak':
            return { text: '' };
        case 'call':
        case 'sms':
            return { number: '', text: '', direct: false };
        case 'alarm':
            return { hour: 7, minute: 0, text: '' };
        case 'timer':
            return { seconds: 300, text: '' };
        case 'camera':
            return { mode: 'photo' };
        case 'panel':
            return { panel: 'wifi' };
        case 'settings':
            return { page: 'display' };
        case 'media':
            return { mode: 'play_pause' };
        case 'navigate':
            return { address: '', mode: 'drive' };
        case 'lights':
            return { mode: 'on', color: '#ff8a3d', level: 60, effect: 8, speed: 50, white: 30 };
        case 'open_app':
            return { package: '' };
        case 'shortcut':
            return { shortcut: '', label: '' };
        case 'pwa':
            return { app: '', path: '' };
        case 'tasker':
            return { name: '' };
        case 'macrodroid':
            return { action: 'casa.mignon.beacon.MACRO', name: '' };
        case 'shield':
            return { mode: 'on' };
        case 'open_url':
            return { url: '' };
        case 'http':
            return { method: 'GET', url: '', headers: [], body: '', auth: 'none', timeout: 10 };
        case 'intent':
            return { target: 'activity', action: 'android.intent.action.VIEW', data: '', extras: [], categories: [] };
        case 'notify':
            return { title: '', text: '', buttons: [] };
        case 'popup':
            return { title: '', text: '', seconds: 0, copy: true };
        case 'read_tag':
            return { copy: true };
        case 'wait':
            return { seconds: 5 };
        case 'if':
            return { conds: [{ type: 'time', from: '22:00', to: '07:00' }], then: [], else: [] };
        case 'repeat':
            return { times: 3, steps: [] };
        case 'set_var':
            return { name: 'count', op: 'add', value: '1' };
        case 'chore_done':
            return { chore: '' };
        case 'stop':
            return {};
        case 'preset':
            return { preset: '' };
    }
}

/** Hex of `bytes` random bytes: automation ids, their tag secrets, step ids. */
export function randomHex(bytes: number): string {
    const b = new Uint8Array(bytes);
    crypto.getRandomValues(b);
    return Array.from(b, (x) => x.toString(16).padStart(2, '0')).join('');
}

export function newStep(entry: StepEntry | StepType): Step {
    const e = typeof entry === 'string' ? STEP_ENTRIES.find((x) => x.type === entry)! : entry;
    const s = { id: randomHex(4), type: e.type, ...stepDefaults(e.type), ...(e.preset ?? {}) } as Step;
    for (const k of Object.keys(s) as (keyof Step)[]) if (s[k] === undefined) delete s[k];
    return s;
}

/** A plain copy (reactive proxies are refused by structuredClone); nested steps get new ids. */
export function cloneStep(s: Step, freshIds = false): Step {
    const c = JSON.parse(JSON.stringify(s)) as Step;
    if (freshIds) {
        const walk = (x: Step) => {
            x.id = randomHex(4);
            for (const list of [x.steps, x.then, x.else]) list?.forEach(walk);
        };
        walk(c);
    }
    return c;
}

/** A step type this version doesn't have: printing (0.2.0 only), or one from a newer Beacon. The
 * editor shows it as "This step isn't available anymore" with Remove; the engine skips it. */
export const isGone = (s: Step) => !STEP_ENTRIES.some((e) => e.type === s.type) && s.type !== 'preset';
export const GONE_TEXT = 'This step isn’t available anymore';
const GONE_ENTRY: StepEntry = { key: 'gone', type: 'stop', cat: 'logic', label: 'Not available', icon: 'failed' };

/** The entry a step came from (for its icon and label). */
export function entryOf(s: Step): StepEntry {
    if (isGone(s)) return GONE_ENTRY;
    const byPreset = STEP_ENTRIES.filter((e) => e.type === s.type);
    return (
        byPreset.find((e) => e.preset && Object.entries(e.preset).every(([k, v]) => s[k as keyof Step] === v)) ??
        byPreset.find((e) => !e.preset) ??
        byPreset[0] ??
        STEP_ENTRIES[0]!
    );
}

export function stepIcon(s: Step): IconName {
    return s.from?.icon ?? entryOf(s).icon;
}

// --- Choices shown in the editors ------------------------------------------------------------

export const TOGGLE_CHOICES: { value: Toggle; label: string }[] = [
    { value: 'on', label: 'On' },
    { value: 'off', label: 'Off' },
    { value: 'toggle', label: 'Switch' },
];
export const RINGER_CHOICES = [
    { value: 'normal', label: 'Ring' },
    { value: 'vibrate', label: 'Vibrate' },
    { value: 'silent', label: 'Silent' },
];
export const STREAM_CHOICES = [
    { value: 'media', label: 'Media' },
    { value: 'ring', label: 'Ring' },
    { value: 'notification', label: 'Notifications' },
    { value: 'alarm', label: 'Alarm' },
    { value: 'call', label: 'Calls' },
];
export const MEDIA_CHOICES = [
    { value: 'play_pause', label: 'Play or pause' },
    { value: 'play', label: 'Play' },
    { value: 'pause', label: 'Pause' },
    { value: 'next', label: 'Next track' },
    { value: 'previous', label: 'Previous track' },
    { value: 'stop', label: 'Stop' },
];
export const PANEL_CHOICES = [
    { value: 'wifi', label: 'Wi-Fi' },
    { value: 'bluetooth', label: 'Bluetooth' },
    { value: 'nfc', label: 'NFC' },
    { value: 'location', label: 'Location' },
    { value: 'hotspot', label: 'Hotspot' },
    { value: 'internet', label: 'Internet' },
    { value: 'volume', label: 'Volume' },
];
/** Android settings pages a step can open (Settings.ACTION_* on the native side) */
export const SETTINGS_PAGES = [
    { value: 'main', label: 'Settings' },
    { value: 'display', label: 'Display' },
    { value: 'sound', label: 'Sound' },
    { value: 'battery', label: 'Battery' },
    { value: 'apps', label: 'Apps' },
    { value: 'notifications', label: 'Notifications' },
    { value: 'wifi', label: 'Wi-Fi' },
    { value: 'bluetooth', label: 'Bluetooth' },
    { value: 'location', label: 'Location' },
    { value: 'security', label: 'Security' },
    { value: 'accessibility', label: 'Accessibility' },
    { value: 'date', label: 'Date and time' },
    { value: 'language', label: 'Languages' },
    { value: 'storage', label: 'Storage' },
    { value: 'developer', label: 'Developer options' },
    { value: 'beacon', label: 'Beacon in Apps' },
];
export const TIMEOUT_CHOICES = [
    { value: 15, label: '15 s' },
    { value: 30, label: '30 s' },
    { value: 60, label: '1 min' },
    { value: 120, label: '2 min' },
    { value: 300, label: '5 min' },
    { value: 600, label: '10 min' },
    { value: 1800, label: '30 min' },
];
export const HTTP_METHODS = ['GET', 'POST', 'PUT', 'PATCH', 'DELETE'];
export const VAR_OPS = [
    { value: 'set', label: 'Set to' },
    { value: 'add', label: 'Add' },
    { value: 'subtract', label: 'Subtract' },
    { value: 'toggle', label: 'Flip yes and no' },
    { value: 'clear', label: 'Forget it' },
];

/** The variables every text field can use, besides the ones "Remember a value" sets */
export const BUILTIN_VARS = [
    { name: 'time', hint: 'Now, 21:30' },
    { name: 'date', hint: 'Today, 2026-12-05' },
    { name: 'day', hint: 'Monday' },
    { name: 'battery', hint: 'Battery %' },
    { name: 'runs', hint: 'Times this automation ran' },
    { name: 'turn', hint: 'This tap’s turn, 1, 2…' },
    { name: 'tag.uid', hint: 'The tag’s ID' },
    { name: 'tag.text', hint: 'Text written on the tag' },
    { name: 'http.status', hint: 'Last web request’s code' },
    { name: 'http.body', hint: 'Last web request’s answer' },
    { name: 'http.json.path', hint: 'A value in it: http.json.main.temp' },
];

const DAY_NAMES = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];
export const DAY_CHOICES = DAY_NAMES.map((label, i) => ({ value: i + 1, label }));

// --- Sentences --------------------------------------------------------------------------------

const quote = (t: string | undefined, max = 32) => {
    const s = (t ?? '').trim().replace(/\s+/g, ' ');
    return s.length > max ? `‘${s.slice(0, max - 1)}…’` : `‘${s}’`;
};
const pad = (n: number | undefined) => String(n ?? 0).padStart(2, '0');
const label = (list: { value: string | number; label: string }[], v: unknown) =>
    list.find((x) => x.value === v)?.label ?? String(v ?? '');

export function duration(seconds: number | undefined): string {
    const s = Math.max(0, Math.round(seconds ?? 0));
    if (s < 60) return s === 1 ? '1 second' : `${s} seconds`;
    if (s < 3600) {
        const m = Math.floor(s / 60);
        const r = s % 60;
        return r ? `${m} min ${r} s` : m === 1 ? '1 minute' : `${m} minutes`;
    }
    const h = Math.floor(s / 3600);
    const m = Math.round((s % 3600) / 60);
    return m ? `${h} h ${m} min` : h === 1 ? '1 hour' : `${h} hours`;
}

const TOGGLE_VERB: Record<string, string> = { on: 'Turn on', off: 'Turn off', toggle: 'Switch' };

/** Context a sentence may need: names of other automations, chores, the owner's web apps. */
export interface SentenceContext {
    automationName?: (id: string) => string | undefined;
    choreName?: (id: string) => string | undefined;
    pwaName?: (id: string) => string | undefined;
    presetName?: (id: string) => string | undefined;
}

/** The step as one sentence ("Turn on Do Not Disturb", "Lights: warm, 20 %", "Wait 5 seconds"). */
export function stepSentence(s: Step, ctx: SentenceContext = {}): string {
    if (isGone(s)) return GONE_TEXT;
    if (s.from?.label) return s.from.label;
    switch (s.type) {
        case 'dnd':
            return `${TOGGLE_VERB[s.mode ?? 'on']} Do Not Disturb`;
        case 'flashlight':
            return `${TOGGLE_VERB[s.mode ?? 'toggle']} the flashlight`;
        case 'rotate':
            return `${TOGGLE_VERB[s.mode ?? 'toggle']} auto-rotate`;
        case 'ringer':
            return `Ring mode: ${label(RINGER_CHOICES, s.mode).toLowerCase()}`;
        case 'volume':
            return `${label(STREAM_CHOICES, s.stream)} volume ${s.level ?? 0}\u00a0%`;
        case 'brightness':
            return s.mode === 'auto' ? 'Brightness: automatic' : `Brightness ${s.level ?? 0}\u00a0%`;
        case 'screen_timeout':
            return `Screen turns off after ${duration(s.seconds)}`;
        case 'vibrate':
            return 'Vibrate';
        case 'clipboard':
            return s.text ? `Copy ${quote(s.text)}` : 'Copy some text';
        case 'call':
            return s.number ? `${s.direct ? 'Call' : 'Dial'} ${s.number}` : 'Call someone';
        case 'sms':
            return s.number ? `${s.direct ? 'Text' : 'Write to'} ${s.number}` : 'Send a text';
        case 'alarm':
            return `Set an alarm for ${pad(s.hour)}:${pad(s.minute)}`;
        case 'timer':
            return `Start a ${duration(s.seconds)} timer`;
        case 'camera':
            return s.mode === 'video' ? 'Open the camera for a video' : 'Open the camera';
        case 'panel':
            return `Show ${label(PANEL_CHOICES, s.panel)} settings`;
        case 'settings':
            return `Open ${label(SETTINGS_PAGES, s.page)} settings`;
        case 'media':
            return label(MEDIA_CHOICES, s.mode);
        case 'speak':
            return s.text ? `Say ${quote(s.text)}` : 'Say something';
        case 'navigate':
            return s.address ? `Directions to ${s.address}` : 'Directions';
        case 'lights':
            return lightsSentence(s);
        case 'open_app':
            return `Open ${s.label || s.package || 'an app'}`;
        case 'shortcut':
            return s.label ? `Open ${s.label}` : 'Open an app shortcut';
        case 'pwa': {
            // The web app's name now, else the one it had when chosen, else the address's host
            const host = (s.url ?? '').replace(/^https?:\/\//, '').split(/[/?#]/)[0];
            const name = ctx.pwaName?.(s.app ?? '') || s.label || host || 'a web app';
            return `Open ${name}${s.path ? ` at ${s.path}` : ''}`;
        }
        case 'tasker':
            return s.name ? `Run the Tasker task ${quote(s.name)}` : 'Run a Tasker task';
        case 'macrodroid':
            return s.name ? `Run the MacroDroid macro ${quote(s.name)}` : 'Run a MacroDroid macro';
        case 'shield': {
            if (s.mode === 'pause') return `Pause Shield for ${duration((s.minutes ?? 5) * 60)}`;
            if (s.mode !== 'mode') return `Turn Shield ${s.mode === 'off' ? 'off' : 'on'}`;
            const m = s.label ? `the Shield mode ${quote(s.label)}` : 'a Shield mode';
            return s.state === 'toggle' ? `Switch ${m} on or off` : `Turn ${m} ${s.state === 'off' ? 'off' : 'on'}`;
        }
        case 'open_url':
            return s.url ? `Open ${shortUrl(s.url)}` : 'Open a link';
        case 'http':
            return s.url ? `${s.method ?? 'GET'} ${shortUrl(s.url)}` : 'Send a web request';
        case 'intent':
            return `Send ${s.action ? lastPart(s.action) : 'an intent'}${s.package ? ` to ${s.package}` : ''}`;
        case 'notify':
            return `Notify ${quote(s.title || s.text || 'Beacon')}`;
        case 'popup':
            return `Show ${quote(s.title || s.text || '…')}`;
        case 'toast':
            return `Show ${quote(s.text || '…')} briefly`;
        case 'read_tag':
            return 'Show what the tag holds';
        case 'wait':
            return `Wait ${duration(s.seconds)}`;
        case 'if': {
            const n = s.conds?.length ?? 0;
            const first = s.conds?.[0];
            const what = first ? conditionSentence(first).replace(/^./, (c) => c.toLowerCase()) : 'something holds';
            return `If ${what}${n > 1 ? (s.any ? ' or more' : ' and more') : ''}`;
        }
        case 'repeat':
            return `Repeat ${s.times ?? 1} times`;
        case 'set_var':
            return varSentence(s);
        case 'chore_done': {
            const name = ctx.choreName?.(s.chore ?? '');
            return name ? `Mark ${quote(name)} done` : 'Mark a chore done';
        }
        case 'stop':
            return 'Stop here';
        case 'preset':
            return ctx.presetName?.(s.preset ?? '') ?? 'Run a preset';
    }
}

function lightsSentence(s: Step): string {
    switch (s.mode) {
        case 'off':
            return 'Lights off';
        case 'color':
            return `Lights: ${colorName(s.color ?? '#ffffff')}, ${s.level ?? 100}\u00a0%`;
        case 'white':
            return `Lights: ${(s.white ?? 50) < 40 ? 'warm' : (s.white ?? 50) > 60 ? 'cool' : 'neutral'} white, ${s.level ?? 100}\u00a0%`; // prettier-ignore
        case 'brightness':
            return `Lights brightness ${s.level ?? 100}\u00a0%`;
        case 'effect':
            return `Lights effect: ${(EFFECTS[s.effect ?? 0] ?? 'effect').toLowerCase()}`;
        default:
            return 'Lights on';
    }
}

function varSentence(s: Step): string {
    const n = s.name || 'a value';
    switch (s.op) {
        case 'add':
            return `Add ${s.value || '1'} to ${n}`;
        case 'subtract':
            return `Take ${s.value || '1'} from ${n}`;
        case 'toggle':
            return `Flip ${n}`;
        case 'clear':
            return `Forget ${n}`;
        default:
            return `Set ${n} to ${quote(s.value ?? '', 20)}`;
    }
}

export function conditionSentence(c: Condition): string {
    const not = c.is === false;
    switch (c.type) {
        case 'time':
            return `It is between ${c.from ?? '00:00'} and ${c.to ?? '23:59'}`;
        case 'days': {
            const d = [...(c.days ?? [])].sort();
            if (d.length === 7) return 'It is any day';
            if (d.join() === '1,2,3,4,5') return 'It is a weekday';
            if (d.join() === '6,7') return 'It is the weekend';
            return `It is ${d.map((x) => DAY_NAMES[x - 1]).join(', ') || 'no day'}`;
        }
        case 'wifi':
            return `${not ? 'Not on' : 'On'} Wi-Fi ${c.ssid ? `‘${c.ssid}’` : ''}`.trim();
        case 'battery':
            return `Battery ${c.op === 'above' ? 'above' : 'below'} ${c.level ?? 20}\u00a0%`;
        case 'charging':
            return not ? 'Not charging' : 'Charging';
        case 'headphones':
            return not ? 'No headphones' : 'Headphones connected';
        case 'dnd':
            return `Do Not Disturb is ${not ? 'off' : 'on'}`;
        case 'var':
            return `${c.name || 'A value'} ${VAR_COMPARE.find((o) => o.value === c.op)?.label ?? 'is'} ${c.value ?? ''}`.trim(); // prettier-ignore
    }
}

export const VAR_COMPARE = [
    { value: '=', label: 'is' },
    { value: '!=', label: 'is not' },
    { value: '<', label: 'is below' },
    { value: '>', label: 'is above' },
    { value: 'contains', label: 'contains' },
];

export const CONDITION_KINDS: { type: ConditionType; label: string; icon: IconName; hint: string }[] = [
    { type: 'time', label: 'Time of day', icon: 'clock', hint: 'Between two times' },
    { type: 'days', label: 'Days of the week', icon: 'days', hint: 'Weekdays, weekend…' },
    { type: 'wifi', label: 'Wi-Fi network', icon: 'wifi', hint: 'Connected to a network' },
    { type: 'battery', label: 'Battery level', icon: 'battery', hint: 'Above or below a level' },
    { type: 'charging', label: 'Charging', icon: 'charging', hint: 'Plugged in or not' },
    { type: 'headphones', label: 'Headphones', icon: 'headphones', hint: 'Wired or Bluetooth' },
    { type: 'dnd', label: 'Do Not Disturb', icon: 'dnd', hint: 'On or off' },
    { type: 'var', label: 'A remembered value', icon: 'variable', hint: 'Compare a value' },
];

export function newCondition(type: ConditionType): Condition {
    switch (type) {
        case 'time':
            return { type, from: '22:00', to: '07:00' };
        case 'days':
            return { type, days: [1, 2, 3, 4, 5] };
        case 'wifi':
            return { type, ssid: '', is: true };
        case 'battery':
            return { type, op: 'below', level: 20 };
        case 'var':
            return { type, name: 'count', op: '=', value: '1' };
        default:
            return { type, is: true };
    }
}

const shortUrl = (u: string) => u.replace(/^https?:\/\//, '').replace(/\/$/, '');
const lastPart = (a: string) => a.split('.').pop() ?? a;

/** The 29 built-in effects of the LED strip, firmware order (Lights' protocol.ts). */
export const EFFECTS = [
    'Static red',
    'Static blue',
    'Static green',
    'Static cyan',
    'Static yellow',
    'Static purple',
    'Static white',
    'Three colors jump',
    'Seven colors jump',
    'Three colors fade',
    'Seven colors fade',
    'Red pulse',
    'Green pulse',
    'Blue pulse',
    'Yellow pulse',
    'Cyan pulse',
    'Purple pulse',
    'White pulse',
    'Red and green fade',
    'Red and blue fade',
    'Green and blue fade',
    'Seven colors strobe',
    'Red strobe',
    'Green strobe',
    'Blue strobe',
    'Yellow strobe',
    'Cyan strobe',
    'Purple strobe',
    'White strobe',
];

/** Swatches offered for a lights color (the picker also takes any color) */
export const LIGHT_COLORS = [
    { value: '#ff8a3d', label: 'Warm orange' },
    { value: '#ff2020', label: 'Red' },
    { value: '#ff1f6a', label: 'Pink' },
    { value: '#c040ff', label: 'Purple' },
    { value: '#2a3cff', label: 'Blue' },
    { value: '#20e0ff', label: 'Cyan' },
    { value: '#20ff40', label: 'Green' },
    { value: '#ffe020', label: 'Yellow' },
    { value: '#ffffff', label: 'White' },
];

/** A color's plain name for a sentence: the nearest swatch. */
export function colorName(hex: string): string {
    const rgb = (h: string) => {
        const n = parseInt(h.replace('#', ''), 16) || 0;
        return [(n >> 16) & 255, (n >> 8) & 255, n & 255];
    };
    const [r, g, b] = rgb(hex);
    let best = LIGHT_COLORS[0]!;
    let dist = Infinity;
    for (const c of LIGHT_COLORS) {
        const [r2, g2, b2] = rgb(c.value);
        const d = (r! - r2!) ** 2 + (g! - g2!) ** 2 + (b! - b2!) ** 2;
        if (d < dist) [best, dist] = [c, d];
    }
    return best.label.toLowerCase();
}

// --- Checks -----------------------------------------------------------------------------------

const isTime = (t: string | undefined) => /^([01]\d|2[0-3]):[0-5]\d$/.test(t ?? '');
const hasScheme = (u: string | undefined) => /^[a-z][a-z0-9+.-]*:/i.test((u ?? '').trim());

/** What is missing in a step, in a few words for people, or null. Nested steps are checked too. */
export function stepProblem(s: Step): string | null {
    for (const c of s.when ?? []) {
        const p = conditionProblem(c);
        if (p) return p;
    }
    switch (s.type) {
        case 'open_app':
            return s.package ? null : 'Choose an app.';
        case 'shortcut':
            return s.shortcut ? null : 'Choose a shortcut.';
        case 'open_url':
            return hasScheme(s.url) ? null : 'Type a full link (https://…).';
        case 'http':
            return /^https?:\/\/./i.test((s.url ?? '').trim()) ? null : 'Type the address (https://…).';
        case 'intent':
            return s.action?.trim() || s.component?.trim() || s.data?.trim() ? null : 'Give an action or a component.';
        case 'call':
        case 'sms':
            return s.number?.trim() ? null : 'Type a number.';
        case 'clipboard':
        case 'speak':
        case 'toast':
            return s.text?.trim() ? null : 'Type the text.';
        case 'notify':
        case 'popup':
            return s.title?.trim() || s.text?.trim() ? null : 'Type a title or a text.';
        case 'navigate':
            return s.address?.trim() ? null : 'Type an address.';
        case 'tasker':
            return s.name?.trim() ? null : 'Type the task’s name.';
        case 'shield':
            return s.mode !== 'mode' || s.modeId || s.label ? null : 'Choose a Shield mode.';
        case 'macrodroid':
            return s.action?.trim() ? null : 'Type the action MacroDroid waits for.';
        case 'volume':
        case 'brightness':
            return (s.level ?? -1) >= 0 && (s.level ?? 101) <= 100 ? null : 'Choose a level from 0 to 100.';
        case 'wait':
            return (s.seconds ?? 0) > 0 && (s.seconds ?? 0) <= 7 * 86400 ? null : 'Wait at least 1 second.';
        case 'repeat':
            if (!((s.times ?? 0) >= 1 && (s.times ?? 0) <= 100)) return 'Repeat 1 to 100 times.';
            return listProblem(s.steps ?? []);
        case 'if':
            if (!s.conds?.length) return 'Add a condition.';
            for (const c of s.conds) {
                const p = conditionProblem(c);
                if (p) return p;
            }
            return listProblem(s.then ?? []) ?? listProblem(s.else ?? []);
        case 'set_var':
            return /^[a-z_][a-z0-9_]*$/i.test(s.name ?? '') ? null : 'Name it with letters, digits or _.';
        case 'chore_done':
            return s.chore ? null : 'Choose a chore.';
        case 'pwa':
            return /^https?:\/\/\S+$/i.test(s.url ?? '') ? null : 'Choose a web app or type its address.';
        case 'preset':
            return s.preset ? null : 'Choose a preset.';
        default:
            return null;
    }
}

export function conditionProblem(c: Condition): string | null {
    switch (c.type) {
        case 'time':
            return isTime(c.from) && isTime(c.to) ? null : 'Times look like 22:30.';
        case 'days':
            return c.days?.length ? null : 'Choose at least one day.';
        case 'wifi':
            return c.ssid?.trim() ? null : 'Type the network’s name.';
        case 'var':
            return c.name?.trim() ? null : 'Name the value.';
        default:
            return null;
    }
}

export function listProblem(list: Step[]): string | null {
    for (const s of list) {
        const p = stepProblem(s);
        if (p) return p;
    }
    return null;
}

/** Every step, nested ones included (in order). */
export function allSteps(list: Step[]): Step[] {
    const out: Step[] = [];
    const walk = (l: Step[]) => {
        for (const s of l) {
            out.push(s);
            for (const sub of [s.steps, s.then, s.else]) if (sub) walk(sub);
        }
    };
    walk(list);
    return out;
}

/** Every condition used (in "Only if…" steps and in steps' More options). */
export function allConditions(list: Step[]): Condition[] {
    return allSteps(list).flatMap((s) => [...(s.conds ?? []), ...(s.when ?? [])]);
}

/** A link to a device on the home network (Android 17 asks for local network access): 192.168.x.x,
 * 10.x.x.x, 172.16–31.x.x, *.local… Template values ({…}) can't be known: not counted. */
export function isLocalUrl(url: string): boolean {
    const m = /^https?:\/\/(\[[^\]]+\]|[^/:?#]+)/i.exec(url.trim());
    if (!m) return false;
    const h = m[1]!.toLowerCase().replace(/^\[|\]$/g, '');
    if (/\.(local|lan|home\.arpa)$/.test(h)) return true;
    const p = h.split('.').map(Number);
    if (p.length === 4 && p.every((n) => Number.isInteger(n) && n >= 0 && n <= 255))
        return p[0] === 10 || (p[0] === 192 && p[1] === 168) || (p[0] === 172 && p[1]! >= 16 && p[1]! <= 31) || (p[0] === 169 && p[1] === 254); // prettier-ignore
    return h.includes(':') && /^(fe80:|fd|fc)/.test(h);
}

/**
 * Steps a stranger could want to run: anyone who reads a tag once can copy it to another (its key
 * included: NFC keeps nothing secret), so without "Ask before running" the copy runs them too.
 */
export function riskyOnCopiedTag(list: Step[]): boolean {
    return allSteps(list).some(
        (s) =>
            ((s.type === 'call' || s.type === 'sms') && s.direct) ||
            s.type === 'tasker' ||
            s.type === 'http' ||
            s.type === 'intent' ||
            s.type === 'preset' ||
            (s.type === 'shield' && (s.mode === 'off' || s.mode === 'pause'))
    );
}

/** What Android must allow for these steps to work. */
export function stepNeeds(list: Step[]): Need[] {
    const needs = new Set<Need>();
    for (const s of allSteps(list)) {
        if (s.type === 'dnd' || (s.type === 'ringer' && s.mode === 'silent')) needs.add('dnd');
        if (s.type === 'brightness' || s.type === 'screen_timeout' || s.type === 'rotate') needs.add('writeSettings');
        if (s.type === 'notify') needs.add('notifications');
        if (s.type === 'lights') {
            needs.add('bluetooth');
            needs.add('light');
        }
        if (s.type === 'http' && isLocalUrl(s.url ?? '')) needs.add('localNetwork');
        if (s.type === 'call' && s.direct) needs.add('callPhone');
        if (s.type === 'sms' && s.direct) needs.add('sendSms');
    }
    for (const c of allConditions(list)) {
        if (c.type === 'wifi') needs.add('location');
        if (c.type === 'dnd') needs.add('dnd');
    }
    return [...needs];
}

/** One line per need: what it is for (shown next to Allow). */
export const NEED_TEXT: Record<Need, { label: string; hint: string; icon: IconName }> = {
    dnd: { label: 'Do Not Disturb access', hint: 'To change Do Not Disturb and silent mode.', icon: 'dnd' },
    writeSettings: { label: 'Change system settings', hint: 'For brightness, screen timeout and rotation.', icon: 'settings' }, // prettier-ignore
    notifications: { label: 'Notifications', hint: 'To show notifications and chores.', icon: 'bell' },
    location: { label: 'Location', hint: 'Android only shares the Wi-Fi name with it.', icon: 'location' },
    bluetooth: { label: 'Nearby devices', hint: 'To reach the light strip over Bluetooth.', icon: 'bluetooth' },
    light: { label: 'Your light strip', hint: 'Pick it once in Settings.', icon: 'lightbulb' },
    localNetwork: { label: 'Devices on your network', hint: 'For web requests to devices at home.', icon: 'devices' },
    callPhone: { label: 'Phone calls', hint: 'To call without asking.', icon: 'call' },
    sendSms: { label: 'Text messages', hint: 'To send without asking.', icon: 'sms' },
    exactAlarm: { label: 'Alarms on time', hint: 'Alarms, long waits and chores to the minute.', icon: 'alarm' },
    fullScreen: { label: 'Alarm screen', hint: 'Shows a ringing alarm over the lock screen.', icon: 'alarm' },
    overlay: { label: 'Show over other apps', hint: 'To fill the screen while you use the phone.', icon: 'alarm' },
};

/** Variable names a list of steps sets (for the hints under text fields). */
export function varNames(list: Step[]): string[] {
    return [...new Set(allSteps(list).flatMap((s) => (s.type === 'set_var' && s.name ? [s.name] : [])))];
}
